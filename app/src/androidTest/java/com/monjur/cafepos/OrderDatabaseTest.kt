package com.monjur.cafepos

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.monjur.cafepos.data.api.CallBehavior
import com.monjur.cafepos.data.api.FakeCatalogApi
import com.monjur.cafepos.data.api.FakeOrderApi
import com.monjur.cafepos.data.api.OrderPayload
import com.monjur.cafepos.data.api.PostBehavior
import com.monjur.cafepos.data.api.PostOrderResult
import com.monjur.cafepos.data.api.PostOutcome
import com.monjur.cafepos.data.order.OrderDatabase
import com.monjur.cafepos.data.order.RoomOrderLedger
import com.monjur.cafepos.domain.catalog.ItemSelection
import com.monjur.cafepos.domain.order.*
import com.monjur.cafepos.domain.pricing.OrderLine
import com.monjur.cafepos.domain.time.BusinessTime
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class OrderDatabaseTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "test-${UUID.randomUUID()}.db"
    private lateinit var db: OrderDatabase
    private lateinit var ledger: RoomOrderLedger
    private val time = BusinessTime(Instant.parse("2026-11-19T17:59:59Z").toEpochMilli())
    private val api = FakeCatalogApi({ time.epochMillis }) { CallBehavior(0, false) }
    private fun cart(id: String) = Cart(id, listOf(OrderLine(ItemSelection("latte", "regular"), 1)), "")
    private suspend fun begin(id: String) = ledger.begin(cart(id), api.getCatalog().catalog, time)

    @Before fun open() {
        db = Room.databaseBuilder(context, OrderDatabase::class.java, name).build()
        ledger = RoomOrderLedger(db)
    }

    @After fun cleanup() {
        db.close()
        context.deleteDatabase(name)
    }

    private fun reopen() { db.close(); open() }

    @Test fun recoverAndResolveExactlyOnce() = runBlocking {
        ledger.save(cart("a"))
        reopen()
        assertEquals(cart("a"), ledger.load())
        val checkout = begin("a")
        assertNull(ledger.load())
        ledger.reserveCard("a", 10_000, "ref")
        reopen()
        val recovered = ledger.unfinished().single()
        assertEquals(CheckoutState.AWAITING_CARD, recovered.state)
        assertEquals("ref", recovered.unresolved?.id)
        assertTrue(runCatching { ledger.reserveCard("a", 10_000, "other") }.isFailure)
        assertTrue(runCatching { ledger.recordCash("a", "cash", 100, time) }.isFailure)
        val partial = ledger.resolveCard("a", "ref", AttemptState.APPROVED, time, "auth")
        assertEquals(CheckoutState.PARTIAL, partial.state)
        assertEquals(checkout.payablePoisha - 10_000, partial.remainingPoisha)
        val paid = ledger.recordCash("a", "cash", partial.remainingPoisha, time)
        assertEquals(UploadState.PENDING, paid.upload)
        assertEquals(CheckoutState.PAID, paid.state)
        assertEquals(paid, ledger.resolveCard("a", "ref", AttemptState.APPROVED, time))
        assertEquals(paid, ledger.recordCash("a", "cash", partial.remainingPoisha, time))
        reopen()
        assertEquals(paid, ledger.find("a"))
        assertTrue(ledger.unfinished().isEmpty())
        api.switchToVersionTwo()
        assertEquals(24_000L, api.getCatalog().catalog.products.getValue("latte").basePoisha)
        val payload = ledger.payload("a")
        assertEquals(22_000L, payload.lines.single().unitPricePoisha)
        assertEquals(2, payload.payments.size)
        assertEquals(payload, Json.decodeFromString<OrderPayload>(Json.encodeToString(payload)))
    }

    @Test fun duplicateIdsAndDeclinedCard() = runBlocking {
        begin("a")
        assertTrue(runCatching { begin("a") }.isFailure)
        ledger.reserveCard("a", 100, "ref")
        val result = ledger.resolveCard("a", "ref", AttemptState.DECLINED, time)
        assertEquals(CheckoutState.OPEN, result.state)
        assertEquals(result.payablePoisha, result.remainingPoisha)
        begin("b")
        assertTrue(runCatching { ledger.reserveCard("b", 100, "ref") }.isFailure)
        assertTrue(ledger.find("b")!!.attempts.isEmpty())
    }

    @Test fun concurrentReceiptsAndMidnight() = runBlocking {
        val numbers = (1..12).map { n ->
            async(Dispatchers.IO) {
                val order = begin("o$n")
                ledger.recordCash(order.id, "p$n", order.payablePoisha, time).receipt
            }
        }.awaitAll()
        assertEquals((1..12).map { "T1-20261119-${it.toString().padStart(4, '0')}" }.toSet(), numbers.toSet())
        reopen()
        val next = begin("next")
        val midnight = BusinessTime(time.epochMillis + 1_000)
        assertEquals("T1-20261120-0001", ledger.recordCash(next.id, "after", next.payablePoisha, midnight).receipt)
        val earlier = begin("earlier")
        assertEquals("T1-20261119-0013", ledger.recordCash(earlier.id, "before", earlier.payablePoisha, time).receipt)
    }

    @Test fun abortAtReceiptAssignmentRollsBackPaymentAndCounter() = runBlocking {
        val original = begin("abort")
        db.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER stop_sale BEFORE UPDATE OF receipt ON orders BEGIN SELECT RAISE(ABORT, 'test rollback'); END"
        )
        assertTrue(runCatching { ledger.recordCash("abort", "payment", original.payablePoisha, time) }.isFailure)
        reopen()
        assertEquals(original, ledger.find("abort"))
        assertNull(db.receiptCounters().last("20261119"))
        db.openHelper.writableDatabase.execSQL("DROP TRIGGER stop_sale")
        val paid = ledger.recordCash("abort", "payment", original.payablePoisha, time)
        assertEquals("T1-20261119-0001", paid.receipt)
    }

    @Test fun directSaleIsAtomicIncludingDraftRemovalAndLines() = runBlocking {
        val draft = cart("direct")
        val menu = api.getCatalog().catalog
        ledger.save(draft)
        val tender = CashTender.parse("250", 23_100L)!!
        suspend fun confirm() = CashCheckout(ledger) { time }(draft, menu, tender)
        db.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER reject_payment BEFORE INSERT ON payments BEGIN SELECT RAISE(ABORT, 'failure'); END"
        )
        assertTrue(runCatching { confirm() }.isFailure)
        reopen()
        assertEquals(draft, ledger.load())
        assertNull(ledger.find(draft.id))
        assertTrue(db.orderLines().lines(draft.id).isEmpty())
        db.openHelper.writableDatabase.execSQL("DROP TRIGGER reject_payment")
        val result = confirm() as CashResult.Paid
        assertEquals(1_900L, result.tender.changePoisha)
        reopen()
        assertEquals(result, confirm())
        val paid = ledger.find(draft.id)!!
        assertEquals(23_100L, paid.payablePoisha)
        assertEquals(23_100L, paid.attempts.single().amountPoisha)
        assertEquals(0L, paid.remainingPoisha)
        assertEquals(UploadState.PENDING, paid.upload)
        assertEquals("T1-20261119-0001", paid.receipt)
        assertNull(ledger.load())
        assertEquals(1, db.orderLines().lines(draft.id).size)
        assertEquals(1, paid.attempts.size)
    }

    private class TestTerminal : CardTerminal {
        var charges = 0
        var queries = 0
        var result: CardResult = CardResult.Approved("auth")
        override suspend fun charge(amountPoisha: Long, reference: String): CardResult {
            charges++
            return result
        }
        override suspend fun queryStatus(reference: String): CardResult {
            queries++
            return result
        }
    }

    @Test fun interruptedBeforeSubmitBlocksAllTendersOnRestart() = runBlocking {
        val draft = cart("before")
        ledger.save(draft)
        val saved = ledger.beginCard(draft, api.getCatalog().catalog, time, 6000)
        reopen()
        val terminal = TestTerminal().apply { result = CardResult.Unknown }
        val card = CardPayment(ledger, terminal) { time }
        val payments = CheckoutPayments(ledger, card) { time }
        assertEquals(saved, payments.pending())
        assertNull(ledger.load())
        assertEquals(saved, card.checkStatus(draft.id).checkout)
        assertTrue(runCatching { card.pay(draft.id) }.isFailure)
        val cash = CashTender.parse("250", saved.remainingPoisha)!!
        assertTrue(runCatching { payments.finishCash(draft.id, cash) }.isFailure)
        assertEquals(0, terminal.charges)
        assertEquals(1, terminal.queries)
    }

    @Test fun approvalBeforeFailedCommitUsesLookupOnlyAfterRestart() = runBlocking {
        val draft = cart("after")
        ledger.save(draft)
        val terminal = TestTerminal()
        val menu = api.getCatalog().catalog
        db.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER interrupt BEFORE UPDATE ON orders BEGIN SELECT RAISE(ABORT, 'interrupt'); END"
        )
        val card = CardPayment(ledger, terminal) { time }
        assertTrue(runCatching { card.start(draft, menu, 23100, 23100) }.isFailure)
        reopen()
        assertEquals(CheckoutState.AWAITING_CARD, ledger.find(draft.id)!!.state)
        db.openHelper.writableDatabase.execSQL("DROP TRIGGER interrupt")
        val recovered = CardPayment(ledger, terminal) { time }.checkStatus(draft.id).checkout
        assertEquals(CheckoutState.PAID, recovered.state)
        assertEquals(1, recovered.attempts.size)
        assertEquals(1, terminal.charges)
        assertEquals(1, terminal.queries)
        assertTrue(ledger.unfinished().isEmpty())
    }

    @Test fun declinePreservesPreviousPaymentAndCashCoversOnlyRemainder() = runBlocking {
        val terminal = TestTerminal()
        val draft = cart("partial")
        val menu = api.getCatalog().catalog
        val first = CardPayment(ledger, terminal) { time }.start(draft, menu, 23100, 10000)!!
        assertEquals(13100L, first.checkout.remainingPoisha)
        reopen()
        terminal.result = CardResult.Declined("DECLINED")
        val card = CardPayment(ledger, terminal) { time }
        val payments = CheckoutPayments(ledger, card) { time }
        assertEquals(first.checkout, payments.pending())
        val second = card.pay(draft.id).checkout
        assertNull(second.receipt)
        assertEquals(13100L, second.remainingPoisha)
        val paid = payments.finishCash(draft.id, CashTender.parse("150", 13100)!!)
        assertEquals(10000L, paid.approvedPoisha(PaymentKind.CARD))
        assertEquals(13100L, paid.approvedPoisha(PaymentKind.CASH))
        assertEquals(2, ledger.payload(draft.id).payments.size)
        assertEquals(0L, paid.remainingPoisha)
        assertEquals(2, terminal.charges)
    }

    @Test fun lostResponseReplaysFrozenSaleAfterRoomReopens() = runBlocking {
        var outcome = PostOutcome.HTTP_500_AFTER_SAVE
        val server = FakeOrderApi({ time.epochMillis }) { PostBehavior(0, outcome) }
        val order = begin("lost")
        ledger.reserveCard(order.id, 10000, "saved-ref")
        val partial = ledger.resolveCard(order.id, "saved-ref", AttemptState.APPROVED, time)
        val paid = ledger.recordCash(order.id, "cash", partial.remainingPoisha, time)
        val original = ledger.payload(order.id)
        assertEquals(PostOrderResult.Http500, server.postOrder(original))
        assertEquals(1, server.orderCount())

        // Reopen only the client. A separate server would retain its committed sale.
        reopen()
        api.switchToVersionTwo()
        assertEquals(UploadState.PENDING, ledger.find(order.id)!!.upload)
        outcome = PostOutcome.SUCCESS
        val retry = server.postOrder(ledger.payload(order.id)) as PostOrderResult.Accepted
        assertTrue(retry.duplicate)
        assertEquals(original, server.savedOrder(order.id))
        assertEquals(1, server.orderCount())
        assertEquals(paid, ledger.find(order.id))
    }
}

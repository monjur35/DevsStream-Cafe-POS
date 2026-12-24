package com.monjur.cafepos

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.devsstream.terminal.LegacyCardTerminal
import com.monjur.cafepos.data.order.OrderDatabase
import com.monjur.cafepos.data.order.RoomOrderLedger
import com.monjur.cafepos.data.order.entity.OrderRow
import com.monjur.cafepos.domain.order.*
import com.monjur.cafepos.domain.time.BusinessTime
import com.monjur.cafepos.platform.LegacyTerminalAdapter
import kotlinx.coroutines.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class CardPaymentTest {
    private val db = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext, OrderDatabase::class.java
    ).build()
    private val ledger = RoomOrderLedger(db)
    private val sdk = LegacyCardTerminal()
    private val payment = CardPayment(ledger, LegacyTerminalAdapter(sdk)) { BusinessTime(1800000000000L) }

    @After fun close() = db.close()

    // Isolate the terminal's amount-specific scenarios from menu pricing.
    private suspend fun seed(amount: Long) {
        db.orders().insertOrder(
            OrderRow(
                clientId = "order", catalogVersion = 1, quotedAt = 1800000000000L,
                couponCode = null, discountsJson = "{}", subtotalPoisha = amount,
                vatPoisha = 0, payablePoisha = amount
            )
        )
    }

    private suspend fun verify(approved: Int): Checkout {
        val saved = ledger.find("order")!!
        assertEquals(1, sdk.attempts(saved.attempts.single().id))
        assertEquals(approved, saved.attempts.count { it.state == AttemptState.APPROVED })
        withContext(Dispatchers.IO) {
            db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM orders").use {
                assertTrue(it.moveToFirst())
                assertEquals(1, it.getInt(0))
            }
        }
        return saved
    }

    @Test fun tc11DeclineLeavesFullBalanceAvailable() = runBlocking {
        seed(101300)
        assertEquals(CardResult.Declined("INSUFFICIENT_FUNDS"), payment.pay("order").result)
        val order = verify(0)
        assertNull(order.receipt)
        assertEquals(AttemptState.DECLINED, order.attempts.single().state)
        assertEquals(101300L, order.remainingPoisha)
        order.requirePayable(101300)
    }

    @Test fun tc12LostCallbackResolvesWithOneCharge() = runBlocking {
        seed(107700)
        assertEquals(CardResult.Approved(null), payment.pay("order").result)
        val order = verify(1)
        assertEquals(CheckoutState.PAID, order.state)
        assertEquals(0L, order.remainingPoisha)
    }

    @Test fun tc13SecondApprovalDoesNotCreateAnotherPayment() = runBlocking {
        seed(105500)
        val outcome = payment.pay("order")
        delay(1500) // The second approval arrives one second after the first.
        val order = verify(1)
        assertEquals(CheckoutState.PAID, order.state)
        assertNotNull(order.attempts.single().authorization)
        assertEquals(outcome.checkout.receipt, order.receipt)
    }

    @Test fun cancelledChargeCanOnlyBeRecoveredByStatus() = runBlocking {
        seed(107700)
        val job = launch { payment.pay("order") }
        withTimeout(5000) {
            while (ledger.find("order")!!.unresolved?.let { sdk.attempts(it.id) } != 1) delay(10)
        }
        job.cancelAndJoin()
        val fresh = CardPayment(ledger, LegacyTerminalAdapter(LegacyCardTerminal())) { BusinessTime(1800000000000L) }
        assertEquals(CardResult.Unknown, fresh.checkStatus("order").result)
        assertEquals(CheckoutState.AWAITING_CARD, verify(0).state)
        assertTrue(runCatching { payment.pay("order") }.isFailure)
        payment.checkStatus("order")
        assertEquals(CheckoutState.PAID, verify(1).state)
    }
}

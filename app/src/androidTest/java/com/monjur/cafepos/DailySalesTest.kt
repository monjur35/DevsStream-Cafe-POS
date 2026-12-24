package com.monjur.cafepos

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.monjur.cafepos.data.api.CafeCatalog
import com.monjur.cafepos.data.order.OrderDatabase
import com.monjur.cafepos.data.order.RoomOrderLedger
import com.monjur.cafepos.data.report.RoomSalesReports
import com.monjur.cafepos.domain.catalog.ItemSelection
import com.monjur.cafepos.domain.order.*
import com.monjur.cafepos.domain.pricing.OrderLine
import com.monjur.cafepos.domain.report.DailySales
import com.monjur.cafepos.domain.time.BusinessTime
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class DailySalesTest {
    private fun open() = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext, OrderDatabase::class.java
    ).build()
    private val live = open()
    private val sample = open()
    private val reports = RoomSalesReports(live) { sample }
    private val ledger = RoomOrderLedger(live)
    private val day = LocalDate.of(2026, 11, 20)
    private val midnight = BusinessTime(Instant.parse("2026-11-19T18:00:00Z").toEpochMilli())
    private val empty = DailySales(0, 0, 0, 0, null, 0, 0)

    @After fun close() {
        live.close()
        sample.close()
    }

    @Test fun tc18IsolatedSeedsMatchQ1ThroughQ3EvenOnRepeatedLoad() = runBlocking {
        val expected = DailySales(491400, 6, 232500, 258900, "Croissant", 9, 6)
        assertEquals(day, reports.sampleDay)
        repeat(2) { assertEquals(expected, reports.sample().first()) }
        val saved = RoomOrderLedger(sample)
        val amounts = (1..6).map { saved.find("O$it")!!.payablePoisha }
        assertEquals(listOf(34700L, 87600L, 98800L, 121300L, 52000L, 97000L), amounts)
        assertEquals(2, sample.orderLines().lines("O6").sumOf { it.freeUnits })
        assertEquals(empty, reports.observe(day).first())
        assertNull(live.uploads().next())
    }

    @Test fun midnightAndProductTieUseStoredDhakaDayAndStableId() = runBlocking {
        val previous = BusinessTime(midnight.epochMillis - 1)
        val lines = listOf(OrderLine(ItemSelection("croissant"), 1), OrderLine(ItemSelection("brownie"), 1))
        for (time in listOf(previous, midnight)) {
            val id = time.date.toString()
            val order = ledger.begin(Cart(id, lines, ""), CafeCatalog.initial, time)
            ledger.recordCash(id, "cash-$id", order.payablePoisha, time)
        }
        assertEquals(1L, reports.observe(day.minusDays(1)).first().orderCount)
        val today = reports.observe(day).first()
        assertEquals(1L, today.orderCount)
        assertEquals("Brownie", today.topItem)
        assertEquals(1L, today.topUnits)
        assertEquals(empty, reports.observe(day.plusDays(1)).first())
    }

    @Test fun flowExcludesPartialAndDeclinedAmountsAndUpdatesAfterSync() = runBlocking {
        val updates = Channel<DailySales>(Channel.UNLIMITED)
        val listener = launch { reports.observe(day).collect { updates.send(it) } }
        suspend fun next() = withTimeout(5000) { updates.receive() }
        try {
            assertEquals(empty, next())
            val cart = Cart("split", listOf(
                OrderLine(ItemSelection("brownie"), 3),
                OrderLine(ItemSelection("croissant"), 1)
            ), "")
            val order = ledger.begin(cart, CafeCatalog.initial, midnight)
            ledger.reserveCard(order.id, 10000, "declined")
            ledger.resolveCard(order.id, "declined", AttemptState.DECLINED, midnight)
            ledger.reserveCard(order.id, 10000, "approved")
            val partial = ledger.resolveCard(order.id, "approved", AttemptState.APPROVED, midnight)
            assertEquals(empty, reports.observe(day).first())
            val tender = CashTender.parse("400", partial.remainingPoisha)!!
            assertTrue(tender.changePoisha > 0)
            ledger.recordCash(order.id, "cash", tender.appliedPoisha, midnight)
            val paid = next()
            assertEquals(DailySales(41000, 1, 31000, 10000, "Brownie", 3, 1), paid)
            live.uploads().recordFailure(order.id, 5, UploadState.FAILED)
            assertEquals(paid, reports.observe(day).first())
            live.uploads().retryFailed(order.id)
            live.uploads().acknowledge(order.id, "S-1")
            assertEquals(paid.copy(unsynced = 0), next())
        } finally {
            listener.cancelAndJoin()
        }
    }
}

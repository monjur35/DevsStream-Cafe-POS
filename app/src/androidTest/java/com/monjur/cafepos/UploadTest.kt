package com.monjur.cafepos

import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.monjur.cafepos.data.api.*
import com.monjur.cafepos.data.order.OrderDatabase
import com.monjur.cafepos.data.order.RoomOrderLedger
import com.monjur.cafepos.data.sync.ApiSubmitSale
import com.monjur.cafepos.domain.catalog.ItemSelection
import com.monjur.cafepos.domain.order.*
import com.monjur.cafepos.domain.pricing.OrderLine
import com.monjur.cafepos.domain.sync.SyncOrders
import com.monjur.cafepos.domain.sync.SyncResult
import com.monjur.cafepos.domain.time.BusinessTime
import com.monjur.cafepos.platform.sync.UploadScheduler
import com.monjur.cafepos.platform.sync.UploadWorkerFactory
import com.monjur.cafepos.presentation.sync.UploadStatus
import com.monjur.cafepos.presentation.sync.UploadsViewModel
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class UploadTest {
    @get:Rule val ui = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "uploads-${UUID.randomUUID()}.db"
    private fun open() = Room.databaseBuilder(context, OrderDatabase::class.java, name).build()
    private var db = open()
    private val time = BusinessTime(1800000000000L)
    private var outcome = PostOutcome.SUCCESS
    private val server = FakeOrderApi({ time.epochMillis }) { PostBehavior(0, outcome) }
    private fun sync() = SyncOrders(db.uploads(), ApiSubmitSale(RoomOrderLedger(db), server))

    private suspend fun sell(id: String): OrderPayload {
        val ledger = RoomOrderLedger(db)
        val cart = Cart(id, listOf(OrderLine(ItemSelection("latte", "regular"), 1)), "")
        val order = ledger.begin(cart, CafeCatalog.initial, time)
        ledger.recordCash(id, "cash-$id", order.payablePoisha, time)
        return ledger.payload(id)
    }

    @After fun close() {
        db.close()
        context.deleteDatabase(name)
    }

    @Test fun tc14ReconnectAndRepeatedSchedulingKeepOriginalSequence() = runBlocking {
        val config = Configuration.Builder().setWorkerFactory(UploadWorkerFactory(sync())).build()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, config)
        val manager = WorkManager.getInstance(context)
        val driver = checkNotNull(WorkManagerTestInitHelper.getTestDriver(context))
        val scheduler = UploadScheduler(manager)
        val original = listOf("z", "a", "b").map { sell(it) }
        val catalog = FakeCatalogApi({ time.epochMillis }) { CallBehavior(0, false) }
        catalog.switchToVersionTwo()
        assertEquals(24000L, catalog.getCatalog().catalog.products.getValue("latte").basePoisha)
        val watcher = launch { scheduler.observe(db.uploads()) }
        try {
            fun work() = manager.getWorkInfosForUniqueWork(UploadScheduler.NAME).get()
            withTimeout(10000.milliseconds) { while (work().isEmpty()) delay(20.milliseconds) }
            repeat(3) { scheduler.enqueue() }
            assertEquals(1, work().count { !it.state.isFinished })
            assertEquals(0, server.orderCount())
            assertEquals(3, db.uploads().outstanding().first().size)
            withTimeout(10000.milliseconds) {
                while (work().any { !it.state.isFinished }) {
                    work().filter { it.state == WorkInfo.State.ENQUEUED }.forEach {
                        driver.setAllConstraintsMet(it.id)
                    }
                    delay(50.milliseconds)
                }
            }
            assertTrue(work().all { it.state == WorkInfo.State.SUCCEEDED })
            assertEquals(3, server.orderCount())
            original.forEachIndexed { index, order ->
                val row = db.orders().order(order.clientOrderId)!!
                assertEquals("S-${index + 1}", row.serverOrderNo)
                assertEquals(UploadState.SYNCED, row.upload)
                assertEquals(order, server.savedOrder(order.clientOrderId))
            }
        } finally {
            watcher.cancelAndJoin()
            WorkManagerTestInitHelper.closeWorkDatabase()
        }
    }

    @Test fun tc15LostAcknowledgementAcrossReopen() = runBlocking {
        val original = sell("lost")
        outcome = PostOutcome.HTTP_500_AFTER_SAVE
        assertEquals(SyncResult.BACK_OFF, sync().run())
        assertEquals(1, server.orderCount())
        db.close()
        db = open()
        assertEquals(1, db.uploads().next()!!.failedAttempts)
        outcome = PostOutcome.SUCCESS
        assertEquals(SyncResult.COMPLETE, sync().run(true))
        val row = db.orders().order("lost")!!
        assertEquals(UploadState.SYNCED, row.upload)
        assertEquals("S-1", row.serverOrderNo)
        assertEquals(original, server.savedOrder("lost"))
        assertEquals(1, server.orderCount())
    }

    @Test fun tc16FailedSaleRemainsVisibleAndRetryResetsOnlyIt() = runBlocking {
        val original = sell("old")
        sell("new")
        outcome = PostOutcome.IO_FAILURE
        repeat(4) { assertEquals(SyncResult.BACK_OFF, sync().run(true)) }
        db.close()
        db = open()
        assertEquals(SyncResult.CONTINUE, sync().run(true))
        val failed = db.orders().order("old")!!
        assertEquals(5, failed.failedAttempts)
        assertEquals(UploadState.FAILED, failed.upload)
        outcome = PostOutcome.SUCCESS
        sync().run()
        assertEquals(UploadState.SYNCED, db.orders().order("new")!!.upload)
        val model = UploadsViewModel(db.uploads())
        ui.setContent { UploadStatus(model.outstanding.collectAsState().value, null, model::retry) }
        ui.waitUntil(5000) { ui.onAllNodesWithText("Review uploads", substring = true).fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Review uploads", substring = true).performClick()
        ui.onNodeWithText(original.receiptNumber).assertExists()
        ui.onNodeWithText("Retry").performClick()
        withTimeout(5000.milliseconds) { while (db.uploads().next() == null) delay(20.milliseconds) }
        assertEquals(0, db.uploads().next()!!.failedAttempts)
        sync().run()
        assertEquals(2, server.orderCount())
        assertEquals(original, server.savedOrder("old"))
        assertTrue(db.uploads().outstanding().first().isEmpty())
    }
}

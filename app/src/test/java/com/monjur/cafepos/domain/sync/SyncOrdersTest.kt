package com.monjur.cafepos.domain.sync

import com.monjur.cafepos.domain.order.UploadState
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class SyncOrdersTest {
    private class Queue : UploadQueue {
        val rows = listOf("z", "a", "m").map {
            SaleUpload(it, "receipt-$it", 23100, UploadState.PENDING, 0)
        }.associateBy { it.clientId }.toMutableMap()
        override fun outstanding() = flowOf(rows.values.filter { it.upload != UploadState.SYNCED })
        override fun latestPendingSequence() = flowOf<Long?>(null)
        override suspend fun next() = rows.values.firstOrNull { it.upload == UploadState.PENDING }
        override suspend fun acknowledge(id: String, serverOrderNo: String) {
            rows[id] = rows.getValue(id).copy(upload = UploadState.SYNCED)
        }
        override suspend fun recordFailure(id: String, failures: Int, state: UploadState) {
            rows[id] = rows.getValue(id).copy(upload = state, failedAttempts = failures)
        }
        override suspend fun retryFailed(id: String) {
            if (rows.getValue(id).upload == UploadState.FAILED) recordFailure(id, 0, UploadState.PENDING)
        }
    }

    private val queue = Queue()
    private val calls = mutableListOf<String>()

    @Test fun tc14ConcurrentRunsDrainThreeSalesOnceInOrder() = runTest {
        val sync = SyncOrders(queue) { calls.add(it); delay(300); "server-$it" }
        List(4) { async { sync.run() } }.awaitAll()
        assertEquals(listOf("z", "a", "m"), calls)
        assertNull(queue.next())
    }

    @Test fun tc15CancellationAfterServerCommitKeepsSalePending() = runTest {
        val saved = mutableMapOf<String, String>()
        val committed = CompletableDeferred<Unit>()
        val sync = SyncOrders(queue) {
            val number = saved.getOrPut(it) { "server-$it" }
            calls.add(it)
            if (committed.complete(Unit)) awaitCancellation()
            number
        }
        val job = launch { sync.run() }
        committed.await()
        job.cancelAndJoin()
        assertEquals(0, queue.next()!!.failedAttempts)
        assertEquals(SyncResult.COMPLETE, sync.run())
        assertEquals(listOf("z", "z", "a", "m"), calls)
        assertEquals(3, saved.size)
    }

    @Test fun tc16FifthFailureReleasesQueueAndManualRetryStartsFresh() = runTest {
        val sync = SyncOrders(queue) {
            calls.add(it)
            if (calls.size <= 5) null else "server-$it"
        }
        repeat(4) {
            assertEquals(SyncResult.BACK_OFF, sync.run())
            assertEquals(it + 1, queue.next()!!.failedAttempts)
        }
        assertEquals(SyncResult.CONTINUE, sync.run(retrying = true))
        assertEquals(UploadState.FAILED, queue.rows.getValue("z").upload)
        assertEquals("a", queue.next()!!.clientId)
        sync.run()
        queue.retryFailed("z")
        assertEquals(0, queue.next()!!.failedAttempts)
        sync.run()
        assertEquals(List(5) { "z" } + listOf("a", "m", "z"), calls)
        assertNull(queue.next())
    }
}

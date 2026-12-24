package com.monjur.cafepos.domain.sync

import com.monjur.cafepos.domain.order.UploadState
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class SyncResult { COMPLETE, BACK_OFF, CONTINUE }

class SyncOrders(private val queue: UploadQueue, private val submit: SubmitSale) {
    private val lock = Mutex()

    suspend fun run(retrying: Boolean = false): SyncResult = lock.withLock {
        var sale = queue.next()
        while (sale != null) {
            currentCoroutineContext().ensureActive()
            val number = submit.submit(sale.clientId)
            currentCoroutineContext().ensureActive()
            if (number != null) {
                queue.acknowledge(sale.clientId, number)
            } else {
                val failures = sale.failedAttempts + 1
                val state =
                    if (failures >= MAX_FAILURES) UploadState.FAILED else UploadState.PENDING
                queue.recordFailure(sale.clientId, failures, state)
                if (state == UploadState.PENDING) return@withLock SyncResult.BACK_OFF
            }
            sale = queue.next()
            // Give the next sale a fresh backoff interval after this retry finishes.
            if (retrying && sale != null) return@withLock SyncResult.CONTINUE
        }
        SyncResult.COMPLETE
    }

    companion object {
        const val MAX_FAILURES = 5
    }
}

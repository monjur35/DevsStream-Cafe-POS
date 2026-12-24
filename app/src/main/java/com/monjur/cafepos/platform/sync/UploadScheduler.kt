package com.monjur.cafepos.platform.sync

import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.await
import com.monjur.cafepos.domain.sync.UploadQueue
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

class UploadScheduler(private val manager: WorkManager) {
    suspend fun observe(queue: UploadQueue) {
        queue.latestPendingSequence().distinctUntilChanged().filterNotNull().collect {
            enqueue()
        }
    }

    suspend fun enqueue() {
        // A waiting worker will read the latest Room queue when it starts.
        val scheduled = withContext(Dispatchers.IO) {
            manager.getWorkInfosForUniqueWork(NAME).get(10, TimeUnit.SECONDS)
        }
        if (scheduled.any { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.BLOCKED }) return

        val request = OneTimeWorkRequestBuilder<UploadWorker>()
            .setConstraints(
                Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        // Append so a commit racing the last empty queue read cannot lose its wake-up.
        manager.enqueueUniqueWork(NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request).await()
    }

    companion object {
        const val NAME = "paid-order-uploads"
    }
}

package com.monjur.cafepos.platform.sync

import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.work.CoroutineWorker
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.monjur.cafepos.domain.sync.SyncOrders
import com.monjur.cafepos.domain.sync.SyncResult

class UploadWorker(
    context: Context,
    params: WorkerParameters,
    private val sync: SyncOrders
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        when (sync.run(retrying = runAttemptCount > 0)) {
            SyncResult.COMPLETE -> Result.success()
            SyncResult.BACK_OFF -> Result.retry()
            SyncResult.CONTINUE -> {
                UploadScheduler(WorkManager.getInstance(applicationContext)).enqueue()
                Result.success()
            }
        }
    } catch (_: SQLiteException) {
        // Local storage trouble does not count as a failed POST.
        Result.retry()
    }
}

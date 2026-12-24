package com.monjur.cafepos.platform.sync

import android.content.Context
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import com.monjur.cafepos.domain.sync.SyncOrders
import javax.inject.Inject

class UploadWorkerFactory @Inject constructor(private val sync: SyncOrders) : WorkerFactory() {
    override fun createWorker(appContext: Context, workerClassName: String, workerParameters: WorkerParameters) =
        if (workerClassName == UploadWorker::class.java.name) UploadWorker(appContext, workerParameters, sync)
        else null
}

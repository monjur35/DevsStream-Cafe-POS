package com.monjur.cafepos

import android.app.Application
import android.util.Log
import androidx.work.Configuration
import androidx.work.WorkManager
import com.monjur.cafepos.domain.sync.UploadQueue
import com.monjur.cafepos.platform.sync.UploadScheduler
import com.monjur.cafepos.platform.sync.UploadWorkerFactory
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.*

@HiltAndroidApp
class CafePosApplication : Application(), Configuration.Provider {
    @Inject lateinit var workerFactory: UploadWorkerFactory
    @Inject lateinit var queue: UploadQueue
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            while (isActive) {
                try {
                    UploadScheduler(WorkManager.getInstance(this@CafePosApplication)).observe(queue)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("OrderSync", "Could not schedule uploads", e)
                    delay(30_000)
                }
            }
        }
    }
}

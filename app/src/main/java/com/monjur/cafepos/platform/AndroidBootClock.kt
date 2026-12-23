package com.monjur.cafepos.platform

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import com.monjur.cafepos.data.catalog.BootClock
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

class AndroidBootClock @Inject constructor(@ApplicationContext context: Context) : BootClock {
    override val bootCount: Int? by lazy {
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
            .takeIf { it >= 0 }
    }

    override fun elapsedMillis(): Long = SystemClock.elapsedRealtime()
}

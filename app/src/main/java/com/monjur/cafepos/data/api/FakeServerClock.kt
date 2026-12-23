package com.monjur.cafepos.data.api

import com.monjur.cafepos.data.catalog.BootClock

class FakeServerClock(
    private val clock: BootClock,
    private val networkEpochMillis: () -> Long?
) {
    private data class Override(val serverMillis: Long, val elapsedMillis: Long)

    @Volatile
    private var overrideTime: Override? = null

    fun setServerTime(epochMillis: Long?) {
        overrideTime = epochMillis?.let { Override(it, clock.elapsedMillis()) }
    }

    fun now(): Long? {
        overrideTime?.let { return it.serverMillis + (clock.elapsedMillis() - it.elapsedMillis) }
        return networkEpochMillis()?.plus(150_000L)
    }
}

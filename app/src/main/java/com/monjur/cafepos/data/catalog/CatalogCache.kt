package com.monjur.cafepos.data.catalog

import com.monjur.cafepos.domain.catalog.Catalog
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

interface BootClock {
    val bootCount: Int?
    fun elapsedMillis(): Long
}

@Serializable
data class ServerAnchor(val serverMillis: Long, val elapsedMillis: Long, val bootCount: Int?) {
    fun estimate(clock: BootClock, restored: Boolean): Long? {
        if (bootCount != clock.bootCount || (restored && bootCount == null)) return null
        if (elapsedMillis < 0) return null
        val delta = clock.elapsedMillis() - elapsedMillis
        if (delta < 0 || serverMillis <= 0 || serverMillis > Long.MAX_VALUE - delta) return null
        return serverMillis + delta
    }
}

@Serializable
data class CatalogCache(val catalog: Catalog, val anchor: ServerAnchor?)

interface CatalogStore {
    fun read(): String?
    fun write(value: String)
}

internal val cacheJson = Json { encodeDefaults = true }

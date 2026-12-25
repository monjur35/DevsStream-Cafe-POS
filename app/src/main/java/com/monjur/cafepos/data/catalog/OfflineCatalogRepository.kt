package com.monjur.cafepos.data.catalog

import com.monjur.cafepos.data.api.CafeCatalog
import com.monjur.cafepos.domain.catalog.Catalog
import com.monjur.cafepos.domain.catalog.CatalogRepository
import com.monjur.cafepos.domain.catalog.CatalogSource
import com.monjur.cafepos.domain.catalog.RefreshResult
import com.monjur.cafepos.domain.time.BusinessClock
import com.monjur.cafepos.domain.time.BusinessTime
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class OfflineCatalogRepository(
    private val source: CatalogSource,
    private val store: CatalogStore,
    private val clock: BootClock,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val serverTimeMillis: () -> Long? = { null }
) : CatalogRepository, BusinessClock {
    private val refreshLock = Mutex()
    private val storageLock = Mutex()
    private var loaded = false
    private var saved: CatalogCache? = null
    private var restored = true

    private fun loadOnce(): CatalogCache? {
        if (!loaded) {
            saved = try {
                store.read()?.let { cacheJson.decodeFromString<CatalogCache>(it) }
                    ?.takeIf { it.catalog.isUsable() }
            } catch (_: IllegalArgumentException) {
                null
            } catch (_: IOException) {
                return null
            }
            loaded = true
        }
        return saved
    }

    override suspend fun current(): Catalog = withContext(io) {
        storageLock.withLock { loadOnce()?.catalog ?: CafeCatalog.initial }
    }

    override suspend fun now(): BusinessTime? = withContext(io) {
        storageLock.withLock {
            val cache = loadOnce()
            val estimated = cache?.anchor?.estimate(clock, restored)
            // Android can correct network time while the cached menu remains unchanged.
            val current = serverTimeMillis()?.takeIf { it > 0 }
                ?: return@withLock estimated?.let(::BusinessTime)
            if (estimated == null || kotlin.math.abs(current - estimated) >= 1_000L) {
                val corrected = CatalogCache(
                    cache?.catalog ?: CafeCatalog.initial,
                    ServerAnchor(current, clock.elapsedMillis(), clock.bootCount)
                )
                if (loaded) {
                    try {
                        store.write(cacheJson.encodeToString(corrected))
                    } catch (_: IOException) {
                        // Keep the corrected time for this process even if storage is full.
                    }
                    saved = corrected
                    restored = false
                }
            }
            BusinessTime(current)
        }
    }

    override suspend fun refresh(): RefreshResult = withContext(io) {
        refreshLock.withLock {
            val response = try {
                source.getCatalog()
            } catch (_: IOException) {
                return@withContext RefreshResult.REQUEST_FAILED
            }
            val anchor = response.serverTimeEpochMillis?.let {
                ServerAnchor(it, clock.elapsedMillis(), clock.bootCount)
            }
            val catalog = response.catalog
            if ((anchor != null && anchor.serverMillis <= 0) || !catalog.isUsable()) {
                return@withContext RefreshResult.INVALID_RESPONSE
            }

            storageLock.withLock {
                // The in-memory fake can restart with an older catalog but a valid new time.
                val previous = loadOnce()?.catalog
                val latest = if (previous != null && previous.version > catalog.version) previous else catalog
                val next = CatalogCache(latest, anchor ?: saved?.anchor)
                try {
                    store.write(cacheJson.encodeToString(next))
                } catch (_: IOException) {
                    return@withContext RefreshResult.STORAGE_FAILED
                }
                saved = next
                if (anchor != null) restored = false
                RefreshResult.UPDATED
            }
        }
    }
}

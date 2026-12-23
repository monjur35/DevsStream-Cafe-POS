package com.monjur.cafepos.data.api

import com.monjur.cafepos.domain.catalog.Catalog
import com.monjur.cafepos.domain.catalog.CatalogSnapshot
import com.monjur.cafepos.domain.catalog.CatalogSource
import java.io.IOException
import kotlin.random.Random
import kotlinx.coroutines.delay

data class CallBehavior(val latencyMillis: Long, val fail: Boolean) {
    init {
        require(latencyMillis >= 0)
    }

    companion object {
        fun simulated(random: Random = Random.Default) = CallBehavior(
            latencyMillis = random.nextLong(300, 2_001),
            fail = random.nextInt(100) < 20
        )
    }
}

class FakeCatalogApi(
    private val serverTimeMillis: () -> Long?,
    private val behavior: () -> CallBehavior = { CallBehavior.simulated() }
) : CatalogSource {
    @Volatile
    private var catalog = CafeCatalog.initial

    fun replaceCatalog(replacement: Catalog) {
        catalog = replacement
    }

    fun switchToVersionTwo() = replaceCatalog(CafeCatalog.versionTwo())

    override suspend fun getCatalog(): CatalogSnapshot {
        val call = behavior()
        delay(call.latencyMillis)
        if (call.fail) throw IOException("Catalog request failed")
        return CatalogSnapshot(catalog, serverTimeMillis())
    }
}

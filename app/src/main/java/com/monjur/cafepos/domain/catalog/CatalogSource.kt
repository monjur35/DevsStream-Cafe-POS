package com.monjur.cafepos.domain.catalog

data class CatalogSnapshot(
    val catalog: Catalog,
    val serverTimeEpochMillis: Long?
)

fun interface CatalogSource {
    suspend fun getCatalog(): CatalogSnapshot
}

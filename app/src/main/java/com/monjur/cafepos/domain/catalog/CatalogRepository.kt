package com.monjur.cafepos.domain.catalog

interface CatalogRepository {
    suspend fun current(): Catalog
    suspend fun refresh(): RefreshResult
}

enum class RefreshResult { UPDATED, INVALID_RESPONSE, REQUEST_FAILED, STORAGE_FAILED }

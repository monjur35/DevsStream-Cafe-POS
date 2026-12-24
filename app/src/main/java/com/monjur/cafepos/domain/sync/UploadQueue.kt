package com.monjur.cafepos.domain.sync

import com.monjur.cafepos.domain.order.UploadState
import kotlinx.coroutines.flow.Flow

data class SaleUpload(
    val clientId: String,
    val receipt: String,
    val payablePoisha: Long,
    val upload: UploadState,
    val failedAttempts: Int
)

interface UploadQueue {
    fun outstanding(): Flow<List<SaleUpload>>
    fun latestPendingSequence(): Flow<Long?>
    suspend fun next(): SaleUpload?
    suspend fun acknowledge(id: String, serverOrderNo: String)
    suspend fun recordFailure(id: String, failures: Int, state: UploadState)
    suspend fun retryFailed(id: String)
}

fun interface SubmitSale {
    /** A missing acknowledgement means the server may already have saved the sale. */
    suspend fun submit(id: String): String?
}

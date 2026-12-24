package com.monjur.cafepos.data.order.dao

import androidx.room.Dao
import androidx.room.Query
import com.monjur.cafepos.domain.order.UploadState
import com.monjur.cafepos.domain.sync.SaleUpload
import com.monjur.cafepos.domain.sync.UploadQueue
import kotlinx.coroutines.flow.Flow

private const val UPLOADS = "SELECT clientId, receipt, payablePoisha, upload, failedAttempts " +
        "FROM orders WHERE receipt IS NOT NULL AND "

@Dao
interface UploadDao : UploadQueue {
    @Query(UPLOADS + "upload IN ('PENDING', 'FAILED') ORDER BY sequence")
    override fun outstanding(): Flow<List<SaleUpload>>

    @Query("SELECT MAX(sequence) FROM orders WHERE upload = 'PENDING'")
    override fun latestPendingSequence(): Flow<Long?>

    @Query(UPLOADS + "upload = 'PENDING' ORDER BY sequence LIMIT 1")
    override suspend fun next(): SaleUpload?

    @Query(
        """
        UPDATE orders SET upload = 'SYNCED', serverOrderNo = :serverOrderNo
        WHERE clientId = :id AND upload = 'PENDING'
    """
    )
    override suspend fun acknowledge(id: String, serverOrderNo: String)

    @Query(
        """
        UPDATE orders SET failedAttempts = :failures, upload = :state
        WHERE clientId = :id AND upload = 'PENDING'
    """
    )
    override suspend fun recordFailure(id: String, failures: Int, state: UploadState)

    @Query(
        """
        UPDATE orders SET failedAttempts = 0, upload = 'PENDING'
        WHERE clientId = :id AND upload = 'FAILED'
    """
    )
    override suspend fun retryFailed(id: String)
}

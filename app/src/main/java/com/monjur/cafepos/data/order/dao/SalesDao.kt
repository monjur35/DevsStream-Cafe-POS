package com.monjur.cafepos.data.order.dao

import androidx.room.Dao
import androidx.room.Query
import com.monjur.cafepos.domain.report.DailySales
import kotlinx.coroutines.flow.Flow

@Dao
interface SalesDao {
    // Aggregate orders, tenders and lines independently in the same database snapshot.
    @Query("""
        WITH paid AS (
            SELECT clientId, payablePoisha, upload
            FROM orders WHERE businessDay = :day AND receipt IS NOT NULL
        ), totals AS (
            SELECT COALESCE(SUM(payablePoisha), 0) AS payablePoisha,
                   COUNT(*) AS orderCount,
                   COUNT(CASE WHEN upload IN ('PENDING','FAILED') THEN 1 END) AS unsynced
            FROM paid
        ), tenders AS (
            SELECT COALESCE(SUM(CASE WHEN kind = 'CASH' THEN amountPoisha ELSE 0 END), 0) AS cashPoisha,
                   COALESCE(SUM(CASE WHEN kind = 'CARD' THEN amountPoisha ELSE 0 END), 0) AS cardPoisha
            FROM payments JOIN paid ON clientId = orderId
            WHERE state = 'APPROVED'
        ), leader AS (
            SELECT MIN(productName) AS topItem, SUM(quantity) AS topUnits
            FROM order_lines JOIN paid ON clientId = orderId
            GROUP BY productId
            ORDER BY topUnits DESC, productId ASC LIMIT 1
        )
        SELECT totals.*, tenders.*, leader.topItem, COALESCE(leader.topUnits, 0) AS topUnits
        FROM totals CROSS JOIN tenders LEFT JOIN leader ON 1 = 1
    """)
    fun observe(day: String): Flow<DailySales>
}

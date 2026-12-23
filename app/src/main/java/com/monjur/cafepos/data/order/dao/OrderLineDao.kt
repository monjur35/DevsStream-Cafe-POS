package com.monjur.cafepos.data.order.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.monjur.cafepos.data.order.entity.LineRow

@Dao
interface OrderLineDao {
    @Insert
    suspend fun insertLines(rows: List<LineRow>)

    @Query("SELECT * FROM order_lines WHERE orderId = :id ORDER BY position")
    suspend fun lines(id: String): List<LineRow>
}

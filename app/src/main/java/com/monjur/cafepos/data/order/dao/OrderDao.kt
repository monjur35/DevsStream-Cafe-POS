package com.monjur.cafepos.data.order.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.monjur.cafepos.data.order.entity.OrderRow

@Dao
interface OrderDao {
    @Insert
    suspend fun insertOrder(row: OrderRow)

    @Update
    suspend fun updateOrder(row: OrderRow)

    @Query("SELECT * FROM orders WHERE clientId = :id")
    suspend fun order(id: String): OrderRow?

    @Query("SELECT * FROM orders WHERE receipt IS NULL ORDER BY sequence")
    suspend fun unfinished(): List<OrderRow>
}

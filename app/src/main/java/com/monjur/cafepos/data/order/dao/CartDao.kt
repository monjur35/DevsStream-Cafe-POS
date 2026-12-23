package com.monjur.cafepos.data.order.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.monjur.cafepos.data.order.entity.CartRow

@Dao
interface CartDao {
    @Query("SELECT * FROM cart WHERE slot = 1")
    suspend fun cart(): CartRow?

    @Upsert
    suspend fun saveCart(row: CartRow)

    @Query("DELETE FROM cart WHERE slot = 1")
    suspend fun clearCart()

    @Query("DELETE FROM cart WHERE clientId = :id")
    suspend fun releaseCart(id: String)
}

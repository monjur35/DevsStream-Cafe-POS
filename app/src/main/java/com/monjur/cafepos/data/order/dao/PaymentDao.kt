package com.monjur.cafepos.data.order.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.monjur.cafepos.data.order.entity.PaymentRow

@Dao
interface PaymentDao {
    @Insert
    suspend fun insertPayment(row: PaymentRow)

    @Update
    suspend fun updatePayment(row: PaymentRow)

    @Query("SELECT * FROM payments WHERE orderId = :id ORDER BY rowid")
    suspend fun payments(id: String): List<PaymentRow>
}

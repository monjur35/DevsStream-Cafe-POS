package com.monjur.cafepos.data.order.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.monjur.cafepos.data.order.entity.ReceiptCounter

@Dao
interface ReceiptCounterDao {
    @Query("SELECT lastNumber FROM receipt_counters WHERE day = :day")
    suspend fun last(day: String): Long?

    @Upsert
    suspend fun saveCounter(row: ReceiptCounter)
}

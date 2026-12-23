package com.monjur.cafepos.data.order.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "receipt_counters")
data class ReceiptCounter(
    @PrimaryKey val day: String,
    val lastNumber: Long
)

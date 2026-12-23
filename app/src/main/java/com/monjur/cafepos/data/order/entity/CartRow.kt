package com.monjur.cafepos.data.order.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "cart")
data class CartRow(
    @PrimaryKey val slot: Int = 1,
    val clientId: String,
    val linesJson: String,
    val coupon: String
)

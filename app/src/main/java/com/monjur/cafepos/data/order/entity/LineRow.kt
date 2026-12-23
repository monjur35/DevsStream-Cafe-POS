package com.monjur.cafepos.data.order.entity

import androidx.room.Entity
import androidx.room.ForeignKey

@Entity(
    tableName = "order_lines", primaryKeys = ["orderId", "position"],
    foreignKeys = [ForeignKey(entity = OrderRow::class,
        parentColumns = ["clientId"],
        childColumns = ["orderId"])]
)
data class LineRow(
    val orderId: String,
    val position: Int,
    val productId: String,
    val productName: String,
    val sizeId: String?,
    val sizeName: String?,
    val optionsJson: String,
    val optionNamesJson: String,
    val quantity: Int,
    val unitPricePoisha: Long,
    val freeUnits: Int,
    val happyHourPoisha: Long
)

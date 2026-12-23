package com.monjur.cafepos.data.order.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.monjur.cafepos.domain.order.AttemptState
import com.monjur.cafepos.domain.order.PaymentKind

@Entity(
    tableName = "payments", indices = [Index("orderId")],
    foreignKeys = [ForeignKey(entity = OrderRow::class,
        parentColumns = ["clientId"],
        childColumns = ["orderId"])]
)
data class PaymentRow(
    @PrimaryKey val id: String,
    val orderId: String,
    val kind: PaymentKind,
    val amountPoisha: Long,
    val state: AttemptState,
    val authorization: String? = null
)

package com.monjur.cafepos.data.order.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.monjur.cafepos.domain.order.UploadState

@Entity(
    tableName = "orders",
    indices = [Index(value = ["clientId"], unique = true),
        Index(value = ["receipt"], unique = true),
        Index("businessDay"),
        Index("upload")]
)
data class OrderRow(
    @PrimaryKey(autoGenerate = true) val sequence: Long = 0,
    val clientId: String,
    val catalogVersion: Int,
    val quotedAt: Long,
    val couponCode: String?,
    val discountsJson: String,
    val subtotalPoisha: Long,
    val vatPoisha: Long,
    val payablePoisha: Long,
    val soldAt: Long? = null,
    val businessDay: String? = null,
    val receipt: String? = null,
    val upload: UploadState? = null,
    val failedAttempts: Int = 0,
    val serverOrderNo: String? = null
)

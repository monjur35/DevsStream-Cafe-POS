package com.monjur.cafepos.domain.catalog

import kotlinx.serialization.Serializable

@Serializable
data class Promotions(
    val cheapestFree: CheapestFree,
    val happyHour: HappyHour,
    val threshold: ThresholdDiscount,
    val coupon: CouponDiscount
)

@Serializable
data class CheapestFree(val id: String, val categoryId: String, val unitsPerFreeItem: Int)

// Minutes since local midnight. The start is inclusive and the end exclusive.
@Serializable
data class HappyHour(
    val id: String,
    val categoryId: String,
    val percent: Int,
    val startMinute: Int,
    val endMinute: Int,
    val zoneId: String
)

@Serializable
data class ThresholdDiscount(val id: String, val minimumPoisha: Long, val amountPoisha: Long)

@Serializable
data class CouponDiscount(
    val id: String,
    val code: String,
    val percent: Int,
    val capPoisha: Long,
    val expiresAtEpochMillis: Long
)

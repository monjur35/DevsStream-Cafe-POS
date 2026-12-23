package com.monjur.cafepos.data.api

@kotlinx.serialization.Serializable
data class OrderPayload(
    val clientOrderId: String,
    val receiptNumber: String,
    val catalogVersion: Int,
    val soldAtEpochMillis: Long,
    val lines: List<LinePayload>,
    val promotionDiscountsPoisha: Map<String, Long>,
    val couponCode: String?,
    val subtotalPoisha: Long,
    val vatPoisha: Long,
    val payablePoisha: Long,
    val payments: List<PaymentPayload>
)

@kotlinx.serialization.Serializable
data class LinePayload(
    val productId: String,
    val sizeId: String?,
    val optionQuantities: Map<String, Int>,
    val quantity: Int,
    val unitPricePoisha: Long
)

@kotlinx.serialization.Serializable
data class PaymentPayload(
    val tender: Tender,
    val appliedPoisha: Long,
    val cardReference: String? = null
)

enum class Tender { CASH, CARD }

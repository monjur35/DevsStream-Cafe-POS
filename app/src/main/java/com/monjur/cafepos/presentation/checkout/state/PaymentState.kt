package com.monjur.cafepos.presentation.checkout.state

import com.monjur.cafepos.domain.order.CashTender
import com.monjur.cafepos.domain.order.Checkout
import com.monjur.cafepos.domain.order.PaymentKind

enum class PaymentMethod(val label: String) {
    CASH("Cash"),
    CARD("Card"),
    SPLIT("Split")
}

data class SaleReceipt(
    val number: String,
    val total: Long,
    val card: Long,
    val cash: Long,
    val tender: CashTender?
)

fun Checkout.receiptDetails(tender: CashTender?) = SaleReceipt(
    checkNotNull(receipt),
    payablePoisha,
    approvedPoisha(PaymentKind.CARD),
    approvedPoisha(PaymentKind.CASH),
    tender
)

package com.monjur.cafepos.presentation.catalog.state

import com.monjur.cafepos.domain.catalog.Catalog
import com.monjur.cafepos.domain.catalog.RefreshResult
import com.monjur.cafepos.domain.order.CashTender
import com.monjur.cafepos.domain.order.Checkout
import com.monjur.cafepos.domain.order.SplitTender
import com.monjur.cafepos.domain.pricing.OrderLine
import com.monjur.cafepos.domain.pricing.PricedOrder
import com.monjur.cafepos.domain.time.BusinessTime
import com.monjur.cafepos.presentation.checkout.state.PaymentMethod
import com.monjur.cafepos.presentation.checkout.state.SaleReceipt

data class CashierState(
    val cartId: String? = null,
    val saving: Boolean = false,
    val storageError: String? = null,
    val menu: Catalog? = null,
    val refreshing: Boolean = true,
    val result: RefreshResult? = null,
    val time: BusinessTime? = null,
    val lines: List<OrderLine> = emptyList(),
    val draft: Draft? = null,
    val coupon: String = "",
    val quote: PricedOrder? = null,
    val error: String? = null,
    val checking: Boolean = false,
    val reviewing: Boolean = false,
    val previousTotal: Long? = null,
    val amountInput: String = "",
    val submitting: Boolean = false,
    val paymentError: String? = null,
    val method: PaymentMethod = PaymentMethod.CASH,
    val locked: Checkout? = null,
    val reloadOnly: Boolean = false,
    val paid: SaleReceipt? = null
) {
    val due get() = locked?.remainingPoisha ?: quote?.payablePoisha
    val tender get() = due?.let { CashTender.parse(amountInput, it) }
    val split get() = due?.let { SplitTender.parse(amountInput, it) }
    val cardAmount get() = when (method) {
        PaymentMethod.CARD -> due
        PaymentMethod.SPLIT -> split?.cardPoisha
        PaymentMethod.CASH -> null
    }
}

package com.monjur.cafepos.domain.order

import com.monjur.cafepos.domain.catalog.Catalog
import com.monjur.cafepos.domain.pricing.PricedOrder
import com.monjur.cafepos.domain.pricing.priceOrder
import com.monjur.cafepos.domain.time.BusinessClock

sealed interface CashResult {
    data object TimeUnavailable : CashResult
    data class TotalChanged(val quote: PricedOrder) : CashResult
    data class Paid(val receipt: String, val tender: CashTender) : CashResult
}

class CashCheckout(private val store: PaidSaleStore, private val clock: BusinessClock) {
    suspend operator fun invoke(cart: Cart, menu: Catalog, tender: CashTender): CashResult {
        require(tender.shortfallPoisha == 0L)
        val time = clock.now() ?: return CashResult.TimeUnavailable
        val quote = priceOrder(cart.lines, menu, cart.coupon, time)
        if (quote.payablePoisha != tender.duePoisha) return CashResult.TotalChanged(quote)

        val payment = Attempt(
            "cash-${cart.id}", PaymentKind.CASH, tender.appliedPoisha, AttemptState.APPROVED
        )
        val sale = store.savePaidSale(cart, menu, time, payment)
        check(sale.remainingPoisha == 0L)
        return CashResult.Paid(checkNotNull(sale.receipt), tender)
    }
}

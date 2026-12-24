package com.monjur.cafepos.domain.order

import com.monjur.cafepos.domain.time.BusinessClock

class CheckoutPayments(
    private val ledger: OrderLedger,
    val card: CardPayment,
    private val clock: BusinessClock
) {
    suspend fun pending(): Checkout? = ledger.unfinished().firstOrNull()

    suspend fun reload(id: String): Checkout? = ledger.find(id)

    suspend fun finishCash(id: String, tender: CashTender): Checkout {
        val order = checkNotNull(ledger.find(id))
        order.requirePayable(tender.appliedPoisha)
        require(tender.appliedPoisha == order.remainingPoisha)
        val time = checkNotNull(clock.now()) { "Business time unavailable." }
        return ledger.recordCash(id, "cash-$id", tender.appliedPoisha, time)
    }
}

package com.monjur.cafepos.domain.order

import com.monjur.cafepos.domain.catalog.Catalog
import com.monjur.cafepos.domain.pricing.priceOrder
import com.monjur.cafepos.domain.time.BusinessClock

data class CardOutcome(val checkout: Checkout, val result: CardResult)

class CardPayment(
    private val ledger: OrderLedger,
    private val terminal: CardTerminal,
    private val clock: BusinessClock
) {
    suspend fun start(cart: Cart, menu: Catalog, expected: Long, amount: Long): CardOutcome? {
        require(amount in 1..expected)
        val time = clock.now() ?: return null
        val quote = priceOrder(cart.lines, menu, cart.coupon, time)
        if (quote.payablePoisha != expected) return null
        return submit(ledger.beginCard(cart, menu, time, amount))
    }

    suspend fun pay(orderId: String, amount: Long? = null): CardOutcome {
        val order = checkNotNull(ledger.find(orderId))
        checkNotNull(clock.now()) { "Business time unavailable." }
        return submit(ledger.reserveCard(orderId, amount ?: order.remainingPoisha))
    }

    // Only a newly committed reservation can reach charge. Recovery uses checkStatus.
    private suspend fun submit(reserved: Checkout): CardOutcome {
        val attempt = checkNotNull(reserved.unresolved)
        val result = terminal.charge(attempt.amountPoisha, attempt.id)
        return record(reserved, attempt.id, result)
    }

    suspend fun checkStatus(orderId: String): CardOutcome {
        val order = checkNotNull(ledger.find(orderId))
        val reference = checkNotNull(order.unresolved).id
        return record(order, reference, terminal.queryStatus(reference))
    }

    private suspend fun record(
        order: Checkout, reference: String, result: CardResult
    ): CardOutcome {
        suspend fun settlementTime() = checkNotNull(clock.now()) {
            "Check terminal status again when business time returns."
        }
        val checkout = when (result) {
            is CardResult.Approved -> ledger.resolveCard(
                order.id, reference, AttemptState.APPROVED, settlementTime(), result.authorization
            )
            is CardResult.Declined -> ledger.resolveCard(
                order.id, reference, AttemptState.DECLINED, settlementTime()
            )
            CardResult.Unknown -> order
        }
        return CardOutcome(checkout, result)
    }
}

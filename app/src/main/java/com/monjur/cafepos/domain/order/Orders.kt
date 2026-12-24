package com.monjur.cafepos.domain.order

import com.monjur.cafepos.domain.catalog.Catalog
import com.monjur.cafepos.domain.pricing.OrderLine
import com.monjur.cafepos.domain.time.BusinessTime
import java.util.UUID

data class Cart(val id: String, val lines: List<OrderLine>, val coupon: String) {
    init {
        require(id.isNotBlank() && lines.isNotEmpty())
    }
}

interface CartStore {
    suspend fun load(): Cart?
    suspend fun save(cart: Cart?)
}

enum class CheckoutState { OPEN, PARTIAL, AWAITING_CARD, PAID }
enum class UploadState { PENDING, FAILED, SYNCED }
enum class PaymentKind { CASH, CARD }
enum class AttemptState { UNRESOLVED, APPROVED, DECLINED }

data class Attempt(
    val id: String,
    val kind: PaymentKind,
    val amountPoisha: Long,
    val state: AttemptState,
    val authorization: String? = null
) {
    init {
        require(id.isNotBlank() && amountPoisha > 0)
        require(kind == PaymentKind.CARD || state == AttemptState.APPROVED)
    }
}

data class Checkout(
    val id: String,
    val payablePoisha: Long,
    val attempts: List<Attempt>,
    val receipt: String?,
    val upload: UploadState?
) {
    val remainingPoisha = attempts.filter { it.state == AttemptState.APPROVED }
        .fold(payablePoisha) { balance, payment -> Math.subtractExact(balance, payment.amountPoisha) }
    fun approvedPoisha(kind: PaymentKind) = attempts
        .filter { it.kind == kind && it.state == AttemptState.APPROVED }
        .sumOf { it.amountPoisha }

    val unresolved = attempts.singleOrNull { it.state == AttemptState.UNRESOLVED }
    val state = when {
        receipt != null -> CheckoutState.PAID
        unresolved != null -> CheckoutState.AWAITING_CARD
        remainingPoisha < payablePoisha -> CheckoutState.PARTIAL
        else -> CheckoutState.OPEN
    }

    fun requirePayable(amount: Long) {
        check(receipt == null && unresolved == null) { "Checkout is paid or requires a card lookup." }
        require(amount in 1..remainingPoisha) { "Payment exceeds the outstanding balance." }
    }
}

fun interface PaidSaleStore {
    /** Single-transaction storage path for a fully covered sale without a terminal operation. */
    suspend fun savePaidSale(cart: Cart, menu: Catalog, time: BusinessTime, payment: Attempt): Checkout
}

interface OrderLedger : PaidSaleStore {
    suspend fun begin(cart: Cart, menu: Catalog, quoteTime: BusinessTime): Checkout
    suspend fun beginCard(cart: Cart, menu: Catalog, time: BusinessTime, amount: Long): Checkout
    suspend fun find(id: String): Checkout?
    suspend fun unfinished(): List<Checkout>
    suspend fun reserveCard(id: String, amountPoisha: Long, reference: String = UUID.randomUUID().toString()): Checkout
    suspend fun resolveCard(id: String, reference: String, result: AttemptState, time: BusinessTime, authorization: String? = null): Checkout
    suspend fun recordCash(id: String, paymentId: String, appliedPoisha: Long, time: BusinessTime): Checkout
}

package com.monjur.cafepos.presentation.checkout

import com.monjur.cafepos.domain.order.*
import com.monjur.cafepos.presentation.catalog.state.CashierState
import com.monjur.cafepos.presentation.checkout.state.PaymentMethod
import com.monjur.cafepos.presentation.checkout.state.SaleReceipt
import com.monjur.cafepos.presentation.checkout.state.receiptDetails
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class CheckoutController(
    private val state: MutableStateFlow<CashierState>,
    private val scope: CoroutineScope,
    private val payments: CheckoutPayments,
    private val cashCheckout: CashCheckout,
    private val reviewAgain: () -> Unit
) {
    fun select(method: PaymentMethod) {
        val s = state.value
        if (!s.reviewing || s.submitting || s.reloadOnly || s.locked?.unresolved != null) return
        state.value = s.copy(method = method, amountInput = "", paymentError = null)
    }

    fun confirm() {
        val s = state.value
        val id = s.cartId ?: return
        if (!s.reviewing || s.submitting || s.refreshing) return
        val locked = s.locked
        val lookup = locked?.unresolved != null
        val cash = s.method == PaymentMethod.CASH
        if (!lookup && !s.reloadOnly) {
            if (cash && s.tender?.shortfallPoisha != 0L) return
            if (!cash && s.cardAmount == null) return
        }
        state.value = s.copy(submitting = true, paymentError = null)
        scope.launch {
            try {
                when {
                    s.reloadOnly -> reload(s, id)
                    lookup -> showCard(s, payments.card.checkStatus(id))
                    cash -> acceptCash(s, id)
                    else -> {
                        val amount = checkNotNull(s.cardAmount)
                        val result = if (locked == null) {
                            payments.card.start(s.cart(id), checkNotNull(s.menu), checkNotNull(s.due), amount)
                        } else payments.card.pay(id, amount)
                        if (result == null) reviewAgain() else showCard(s, result)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (cash && locked == null && !s.reloadOnly) {
                    state.value = s.copy(paymentError = "Could not save sale. Retry confirmation.")
                } else reload(s, id)
            }
        }
    }

    private fun CashierState.cart(id: String) = Cart(id, lines, coupon)

    private suspend fun acceptCash(s: CashierState, id: String) {
        val tender = checkNotNull(s.tender)
        if (s.locked != null) {
            val paid = payments.finishCash(id, tender)
            complete(s, paid.receiptDetails(tender))
            return
        }
        when (val result = cashCheckout(s.cart(id), checkNotNull(s.menu), tender)) {
            CashResult.TimeUnavailable -> state.value = s.copy(
                reviewing = false, time = null, quote = null, amountInput = "",
                previousTotal = null, paymentError = null
            )
            is CashResult.TotalChanged -> state.value = s.copy(
                time = result.quote.serverTime, quote = result.quote,
                previousTotal = tender.duePoisha, amountInput = "", paymentError = null
            )
            is CashResult.Paid -> complete(s, SaleReceipt(
                result.receipt, tender.appliedPoisha, 0, tender.appliedPoisha, tender
            ))
        }
    }

    private fun showCard(s: CashierState, outcome: CardOutcome) {
        val message = when (val result = outcome.result) {
            is CardResult.Approved -> null
            is CardResult.Declined -> "Card declined. " + (result.reason ?: "Choose another tender.")
            CardResult.Unknown -> "Status unknown. Check the reference with the provider before proceeding."
        }
        showOrder(s, outcome.checkout, message)
    }

    private fun showOrder(s: CashierState, order: Checkout, message: String?) {
        if (order.receipt != null) {
            complete(s, order.receiptDetails(null))
        } else {
            state.value = s.copy(
                locked = order, reviewing = true, reloadOnly = false, submitting = false,
                method = PaymentMethod.CASH, amountInput = "", paymentError = message,
                previousTotal = null, quote = null, lines = emptyList(), coupon = ""
            )
        }
    }

    // A failed write may follow a real debit. Always read Room before offering another tender.
    private suspend fun reload(s: CashierState, id: String) {
        val saved = try {
            payments.reload(id)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            state.value = s.copy(reloadOnly = true, paymentError = "Unable to read payment. Reload before continuing.")
            return
        }
        val message = "Payment interrupted. Check storage and business time, then try again."
        if (saved == null && s.locked == null) {
            state.value = s.copy(reloadOnly = false, paymentError = message)
        } else if (saved != null) {
            showOrder(s, saved, message)
        } else {
            state.value = s.copy(reloadOnly = true, paymentError = "Saved order unavailable.")
        }
    }

    private fun complete(s: CashierState, receipt: SaleReceipt) {
        state.value = CashierState(menu = s.menu, refreshing = false, result = s.result, time = s.time, paid = receipt)
    }
}

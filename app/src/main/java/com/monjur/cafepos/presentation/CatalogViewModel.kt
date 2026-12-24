package com.monjur.cafepos.presentation


import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.monjur.cafepos.domain.catalog.Catalog
import com.monjur.cafepos.domain.catalog.CatalogRepository
import com.monjur.cafepos.domain.catalog.ItemSelection
import com.monjur.cafepos.domain.catalog.RefreshResult
import com.monjur.cafepos.domain.order.Cart
import com.monjur.cafepos.domain.order.Checkout
import com.monjur.cafepos.domain.order.CheckoutPayments
import com.monjur.cafepos.domain.order.CashCheckout
import com.monjur.cafepos.domain.order.SplitTender
import com.monjur.cafepos.domain.order.CashTender
import com.monjur.cafepos.domain.order.CartStore
import com.monjur.cafepos.domain.order.mergeCartLines
import com.monjur.cafepos.domain.pricing.OrderLine
import com.monjur.cafepos.domain.pricing.PricedOrder
import com.monjur.cafepos.domain.pricing.priceOrder
import com.monjur.cafepos.domain.time.BusinessClock
import com.monjur.cafepos.domain.time.BusinessTime
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import javax.inject.Inject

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

data class Draft(
    val editor: ItemEditorState,
    val quantity: Int,
    val index: Int?
)

@HiltViewModel
class CatalogViewModel @Inject constructor(
    private val catalog: CatalogRepository,
    private val carts: CartStore,
    private val clock: BusinessClock,
    cashCheckout: CashCheckout,
    private val payments: CheckoutPayments
) : ViewModel() {
    private val state = MutableStateFlow(CashierState())
    val status = state.asStateFlow()
    private val current get() = state.value
    private var pricingJob: Job? = null

    val checkout = CheckoutController(state, viewModelScope, payments, cashCheckout) {
        reprice(current.copy(submitting = false, amountInput = "", paymentError = null), true)
    }

    private val writes = Mutex()
    private var revision = 0L

    init {
        restore()
    }

    private fun restore() {
        state.value = current.copy(storageError = null)
        viewModelScope.launch {
            val saved = try {
                val pending = payments.pending()
                if (pending != null) {
                    state.value = current.copy(locked = pending, reviewing = true, cartId = pending.id)
                    null
                } else carts.load()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                state.value = current.copy(
                    refreshing = false,
                    storageError = "Could not restore the cart. Retry before starting an order."
                )
                return@launch
            }
            if (saved != null) state.value =
                current.copy(cartId = saved.id, lines = saved.lines.mergeCartLines(), coupon = saved.coupon)
            publishMenu(catalog.current(), null)
            fetch()
            if (current.locked?.unresolved != null) checkout.confirm()
        }
    }

    fun refresh() {
        if (current.refreshing || current.reviewing || current.paid != null) return
        if (current.menu == null) {
            state.value = current.copy(refreshing = true)
            restore()
            return
        }
        if (current.storageError != null) persist(current)
        state.value = current.copy(refreshing = true, reviewing = false)
        viewModelScope.launch { fetch() }
    }

    private suspend fun fetch() {
        val result = catalog.refresh()
        publishMenu(catalog.current(), result)
    }

    private fun publishMenu(menu: Catalog, result: RefreshResult?) {
        if (current.locked != null) {
            state.value = current.copy(menu = menu, result = result, refreshing = result == null)
            return
        }
        val draft = current.draft?.let {
            it.copy(editor = ItemEditorState(it.editor.selection, menu))
        }
        reprice(
            current.copy(
                menu = menu,
                result = result,
                refreshing = result == null,
                draft = draft
            )
        )
    }

    // Keep writes ordered independently of cancellable price calculations.
    private fun persist(next: CashierState) {
        if (current.reviewing || current.paid != null) return
        val id = if (next.lines.isEmpty()) null else next.cartId ?: UUID.randomUUID().toString()
        val snapshot = id?.let { Cart(it, next.lines, next.coupon) }
        val token = ++revision
        reprice(next.copy(cartId = id, saving = true, storageError = null))
        viewModelScope.launch {
            val error = try {
                writes.withLock { carts.save(snapshot) }
                null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                "Cart not saved. Tap Retry before checkout."
            }
            if (revision == token) state.value = current.copy(saving = false, storageError = error)
        }
    }

    fun open(productId: String, index: Int? = null) {
        val menu = current.menu ?: return
        val line = index?.let { current.lines.getOrNull(it) }
        val selection = line?.selection ?: ItemSelection(productId)
        state.value = current.copy(
            draft = Draft(
                ItemEditorState(selection, menu),
                line?.quantity ?: 1,
                index
            )
        )
    }

    fun edit(selection: ItemSelection) {
        val draft = current.draft ?: return
        state.value = current.copy(draft = draft.copy(editor = draft.editor.edit(selection)))
    }

    fun draftQuantity(quantity: Int) {
        if (quantity > 0) state.value =
            current.copy(draft = current.draft?.copy(quantity = quantity))
    }

    fun closeEditor() {
        state.value = current.copy(draft = null)
    }

    fun save() {
        val draft = current.draft ?: return
        val menu = current.menu ?: return
        draft.editor.tryAdd(menu) { selection ->
            val line = OrderLine(selection, draft.quantity)
            val lines = current.lines.toMutableList()
            if (draft.index == null) lines.add(line) else lines[draft.index] = line
            persist(current.copy(lines = lines.mergeCartLines(), draft = null))
        }
    }

    fun changeQuantity(index: Int, quantity: Int) {
        if (quantity <= 0) return
        val lines = current.lines.toMutableList()
        val line = lines.getOrNull(index) ?: return
        lines[index] = line.copy(quantity = quantity)
        persist(current.copy(lines = lines))
    }

    fun remove(index: Int) {
        if (index !in current.lines.indices) return
        val lines = current.lines.filterIndexed { i, _ -> i != index }
        persist(current.copy(lines = lines, coupon = if (lines.isEmpty()) "" else current.coupon))
    }

    fun applyCoupon(code: String) = persist(current.copy(coupon = code.trim()))

    fun checkTime() {
        if (current.menu != null && !current.reviewing && !current.checking) reprice(current)
    }

    fun review() {
        if (!current.reviewing && !current.saving && current.storageError == null && !current.refreshing && !current.checking && current.quote != null) reprice(
            current,
            true
        )
    }

    fun dismissReview() {
        if (current.submitting || current.locked != null || current.reloadOnly) return
        state.value = current.copy(
            reviewing = false, previousTotal = null, amountInput = "", paymentError = null, method = PaymentMethod.CASH
        )
    }

    fun refreshPaymentTime() {
        if (current.locked == null || current.submitting || current.refreshing) return
        state.value = current.copy(refreshing = true)
        viewModelScope.launch { fetch() }
    }

    fun enterAmount(value: String) {
        if (current.reviewing && !current.submitting) {
            state.value = current.copy(amountInput = value, paymentError = null)
        }
    }

    fun newOrder() {
        if (current.paid == null) return
        state.value = CashierState()
        restore()
    }

    private fun reprice(next: CashierState, review: Boolean = false) {
        val menu = next.menu ?: return
        pricingJob?.cancel()
        val unchanged = next.lines == current.lines && next.coupon == current.coupon
        val previous = if (unchanged) current.quote?.payablePoisha else null
        state.value = next.copy(checking = true, reviewing = false, quote = null, error = null)
        pricingJob = viewModelScope.launch {
            val time = clock.now()
            var error: String? = null
            val quote = if (time == null || next.lines.isEmpty()) null else try {
                priceOrder(next.lines, menu, next.coupon, time)
            } catch (e: IllegalArgumentException) {
                error = e.message ?: "Check the items in this order."
                null
            } catch (_: ArithmeticException) {
                error = "Amount too large. Reduce the quantity."
                null
            }
            val changed = previous?.takeIf { quote != null && it != quote.payablePoisha }
            state.value = current.copy(
                time = time, quote = quote, error = error, checking = false,
                reviewing = review && quote != null,
                previousTotal = changed ?: next.previousTotal.takeIf { unchanged }
            )
        }
    }
}

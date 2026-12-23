package com.monjur.cafepos.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.monjur.cafepos.domain.catalog.Catalog
import com.monjur.cafepos.domain.catalog.CatalogRepository
import com.monjur.cafepos.domain.catalog.ItemSelection
import com.monjur.cafepos.domain.catalog.RefreshResult
import com.monjur.cafepos.domain.pricing.OrderLine
import com.monjur.cafepos.domain.pricing.PricedOrder
import com.monjur.cafepos.domain.pricing.priceOrder
import com.monjur.cafepos.domain.time.BusinessClock
import com.monjur.cafepos.domain.time.BusinessTime
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class Draft(val editor: ItemEditorState, val quantity: Int, val index: Int?)

data class CashierState(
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
    val previousTotal: Long? = null
)

@HiltViewModel
class CatalogViewModel @Inject constructor(
    private val catalog: CatalogRepository,
    private val clock: BusinessClock
) : ViewModel() {
    private val state = MutableStateFlow(CashierState())
    val status = state.asStateFlow()
    private val current get() = state.value
    private var pricingJob: Job? = null

    init {
        viewModelScope.launch {
            publishMenu(catalog.current(), null)
            fetch()
        }
    }

    fun refresh() {
        if (current.refreshing) return
        state.value = current.copy(refreshing = true, reviewing = false)
        viewModelScope.launch { fetch() }
    }

    private suspend fun fetch() {
        val result = catalog.refresh()
        publishMenu(catalog.current(), result)
    }

    private fun publishMenu(menu: Catalog, result: RefreshResult?) {
        val draft = current.draft?.let {
            it.copy(editor = ItemEditorState(it.editor.selection, menu))
        }
        reprice(current.copy(menu = menu, result = result, refreshing = result == null, draft = draft))
    }

    fun open(productId: String, index: Int? = null) {
        val menu = current.menu ?: return
        val line = index?.let { current.lines.getOrNull(it) }
        val selection = line?.selection ?: ItemSelection(productId)
        state.value = current.copy(draft = Draft(ItemEditorState(selection, menu), line?.quantity ?: 1, index))
    }

    fun edit(selection: ItemSelection) {
        val draft = current.draft ?: return
        state.value = current.copy(draft = draft.copy(editor = draft.editor.edit(selection)))
    }

    fun draftQuantity(quantity: Int) {
        if (quantity > 0) state.value = current.copy(draft = current.draft?.copy(quantity = quantity))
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
            // Separate additions keep their own per-line rounding boundaries.
            if (draft.index == null) lines.add(line) else lines[draft.index] = line
            reprice(current.copy(lines = lines, draft = null))
        }
    }

    fun changeQuantity(index: Int, quantity: Int) {
        if (quantity <= 0) return
        val lines = current.lines.toMutableList()
        val line = lines.getOrNull(index) ?: return
        lines[index] = line.copy(quantity = quantity)
        reprice(current.copy(lines = lines))
    }

    fun remove(index: Int) {
        if (index !in current.lines.indices) return
        val lines = current.lines.filterIndexed { i, _ -> i != index }
        reprice(current.copy(lines = lines, coupon = if (lines.isEmpty()) "" else current.coupon))
    }

    fun applyCoupon(code: String) = reprice(current.copy(coupon = code.trim()))

    fun checkTime() {
        if (current.menu != null && !current.reviewing && !current.checking) reprice(current)
    }

    fun review() {
        if (!current.refreshing && !current.checking && current.quote != null) reprice(current, true)
    }

    fun dismissReview() {
        state.value = current.copy(reviewing = false, previousTotal = null)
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

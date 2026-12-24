package com.monjur.cafepos.presentation.cart

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import com.monjur.cafepos.domain.catalog.Catalog
import com.monjur.cafepos.domain.pricing.CouponStatus
import com.monjur.cafepos.domain.pricing.PricedOrder
import com.monjur.cafepos.presentation.catalog.CatalogViewModel
import com.monjur.cafepos.presentation.catalog.state.CashierState
import com.monjur.cafepos.presentation.common.components.Notice
import com.monjur.cafepos.presentation.common.components.Stepper
import com.monjur.cafepos.presentation.common.formatter.formatBdt
import kotlin.math.abs

@Composable
internal fun OrderPanel(state: CashierState, menu: Catalog, model: CatalogViewModel) {
    val quote = state.quote
    var code by rememberSaveable(state.coupon) { mutableStateOf(state.coupon) }
    val focus = LocalFocusManager.current
    val names = remember(menu) { menu.groups.values.flatMap { it.options.entries }.associate { it.key to it.value.name } }


    LazyColumn(contentPadding = PaddingValues(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (state.lines.isEmpty()) item { Text("Your order is empty. Return to the menu to add items.") }
        itemsIndexed(state.lines) { index, line ->
            val selection = line.selection
            val product = menu.products[selection.productId]
            val name = product?.name ?: selection.productId
            val details = listOfNotNull(product?.sizes?.get(selection.sizeId)?.name) +
                selection.optionQuantities.filterValues { it > 0 }.map { (id, count) -> "${names[id] ?: id} ×$count" }
            val priced = quote?.lines?.get(index)


            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row {
                        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        priced?.let { Text(formatBdt(it.priced.lineTotalPoisha)) }
                    }
                    if (details.isNotEmpty()) Text(details.joinToString(" · "))
                    if (priced != null) {
                        Text("${formatBdt(priced.priced.unitPricePoisha)} each", style = MaterialTheme.typography.bodySmall)
                        if (priced.freeUnits > 0) Text("${priced.freeUnits} free · ${quote?.cheapestFreeId}")
                        if (priced.happyHourPoisha > 0) Text("Happy hour saves ${formatBdt(priced.happyHourPoisha)}")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Stepper(name, line.quantity, 1) { model.changeQuantity(index, it) }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { model.open(selection.productId, index) }) { Text("Edit") }
                        TextButton(onClick = { model.remove(index) }) { Text("Remove") }
                    }
                }
            }
        }

        if (state.lines.isNotEmpty()) item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(code, { code = it }, Modifier.weight(1f), singleLine = true,
                    label = { Text("Coupon code") })
                TextButton(onClick = {
                    focus.clearFocus()
                    model.applyCoupon(code)
                }) { Text("Apply") }
            }
            if (state.coupon.isNotEmpty()) {
                TextButton(onClick = { code = ""; model.applyCoupon("") }) { Text("Remove ${state.coupon}") }
            }
            state.error?.let { Notice(it) }
        }
        if (quote != null) item {
            state.previousTotal?.let { Notice("Total changed from ${formatBdt(it)} to ${formatBdt(quote.payablePoisha)}") }
            Breakdown(quote, menu.vatPercent)
        }
    }
}

@Composable
private fun Amount(label: String, value: Long, bold: Boolean = false) {
    val style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, Modifier.weight(1f), style = style)
        Text((if (value < 0) "−" else "") + formatBdt(abs(value)), style = style)
    }
}

@Composable
private fun Breakdown(order: PricedOrder, vatPercent: Int) {
    val discount = order.discount
    when (discount.couponStatus) {
        CouponStatus.INVALID_CODE -> Notice("Unknown coupon code")
        CouponStatus.EXPIRED -> Notice("Coupon expired")
        CouponStatus.OUTRANKED -> Text("Threshold discount wins or ties the coupon.")
        CouponStatus.APPLIED -> Text(if (discount.uncappedCouponPoisha > discount.couponPoisha)
            "Coupon applied at its limit" else "Coupon applied")
        CouponStatus.NOT_ENTERED -> Unit
    }
    Amount("Items", order.grossPoisha)
    Amount("${order.cheapestFreeId} · Bakery", -order.cheapestFreePoisha)
    Amount("${order.happyHourId} · Happy hour", -order.happyHourPoisha)
    HorizontalDivider()
    Amount("Subtotal", order.subtotalPoisha, true)
    Amount(discount.appliedId?.let { "$it · Discount" } ?: "Discount", -discount.amountPoisha)
    Amount("After discount", order.discountedSubtotalPoisha)
    Amount("VAT ($vatPercent%)", order.vatPoisha)
    Amount("Before rounding", order.beforeRoundingPoisha)
    Amount("Rounding", order.roundingAdjustmentPoisha)
    HorizontalDivider()
    Amount("Payable", order.payablePoisha, true)
}

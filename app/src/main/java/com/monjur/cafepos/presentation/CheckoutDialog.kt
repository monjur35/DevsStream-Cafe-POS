package com.monjur.cafepos.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.monjur.cafepos.domain.order.AttemptState
import com.monjur.cafepos.domain.order.PaymentKind

@Composable
internal fun CheckoutDialog(
    state: CashierState,
    onSelect: (PaymentMethod) -> Unit,
    onInput: (String) -> Unit,
    onConfirm: () -> Unit,
    onBack: () -> Unit,
    onRefresh: () -> Unit
) {
    val due = state.due ?: return
    val order = state.locked
    val pending = order?.unresolved
    val busy = state.submitting || state.refreshing
    val valid = when {
        state.reloadOnly || pending != null -> true
        state.method == PaymentMethod.CASH -> state.tender?.shortfallPoisha == 0L
        else -> state.cardAmount != null
    }
    val action = when {
        state.refreshing -> "Restoring…"
        state.submitting -> "Processing…"
        state.reloadOnly -> "Reload payment"
        pending != null -> "Check status"
        state.method == PaymentMethod.CASH -> "Confirm cash"
        else -> "Charge card"
    }
    AlertDialog(
        onDismissRequest = onBack,
        title = { Text(when {
            pending != null -> "Card pending"
            state.previousTotal != null -> "Total changed"
            order != null -> "Balance due"
            else -> "Payment"
        }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                state.previousTotal?.let { Text("Previous total  ${formatBdt(it)}") }
                if (order != null) {
                    Text("Order total  ${formatBdt(order.payablePoisha)}")
                    PaymentKind.entries.forEach { kind ->
                        val amount = order.approvedPoisha(kind)
                        if (amount > 0) Text("${kind.name.lowercase().replaceFirstChar { it.uppercase() }} paid  ${formatBdt(amount)}")
                    }
                    if (order.attempts.lastOrNull()?.state == AttemptState.DECLINED && state.paymentError == null) {
                        Text("Previous card declined")
                    }
                }
                Text(formatBdt(due), style = MaterialTheme.typography.headlineMedium)
                state.quote?.let { Text("Checked at ${it.serverTime.dhakaTime.toLocalTime().withNano(0)} · Dhaka") }
                if (pending != null) {
                    Text("Awaiting card confirmation for ${formatBdt(pending.amountPoisha)}")
                    Text("Reference  ${pending.id}")
                    Text("Do not take another payment.")
                } else if (!state.reloadOnly) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PaymentMethod.entries.forEach { method ->
                            FilterChip(
                                selected = state.method == method, enabled = !busy,
                                onClick = { onSelect(method) }, label = { Text(method.label) }
                            )
                        }
                    }
                    TenderInput(state, due, busy, onInput)
                }
                state.paymentError?.let {
                    Notice(it)
                    if (order != null) TextButton(onClick = onRefresh, enabled = !busy) { Text("Refresh time") }
                }
            }
        },
        confirmButton = {
            Button(onClick = onConfirm, enabled = !busy && valid) { Text(action) }
        },
        dismissButton = {
            if (order == null && !state.reloadOnly) {
                TextButton(onClick = onBack, enabled = !busy) { Text("Back to order") }
            }
        }
    )
}

@Composable
private fun TenderInput(state: CashierState, due: Long, busy: Boolean, onInput: (String) -> Unit) {
    if (state.method == PaymentMethod.CARD) {
        Text("Charge the full balance of ${formatBdt(due)} to the card.")
        return
    }
    val split = state.method == PaymentMethod.SPLIT
    OutlinedTextField(
        value = state.amountInput, onValueChange = onInput,
        enabled = !busy, singleLine = true,
        label = { Text(if (split) "Card amount (BDT)" else "Cash received (BDT)") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    )
    if (split) {
        val amount = state.split?.cashPoisha
        if (amount == null) Text("Enter a card amount above zero and below the balance.")
        else Text("Collect ${formatBdt(amount)} in cash after approval.")
        return
    }
    val tender = state.tender
    when {
        tender == null && state.amountInput.isNotEmpty() ->
            Notice("Enter a positive amount with up to two decimal places.")
        tender == null -> Text("Enter the cash received.")
        tender.shortfallPoisha > 0 -> Notice("Short by  ${formatBdt(tender.shortfallPoisha)}")
        else -> {
            Text("Applied to sale  ${formatBdt(tender.appliedPoisha)}")
            Text("Change  ${formatBdt(tender.changePoisha)}", style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
internal fun ReceiptDialog(paid: SaleReceipt, onNewOrder: () -> Unit) {
    AlertDialog(
        onDismissRequest = onNewOrder,
        title = { Text("Done") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                Text("Receipt  ${paid.number}")
                if (paid.card > 0) Text("Card  ${formatBdt(paid.card)}")
                if (paid.cash > 0) Text("Cash  ${formatBdt(paid.cash)}")
                paid.tender?.let { Text("Cash received  ${formatBdt(it.receivedPoisha)}") }
                Text("Paid  ${formatBdt(paid.total)}")
                paid.tender?.let { Text("Change  ${formatBdt(it.changePoisha)}", style = MaterialTheme.typography.titleLarge) }
            }
        },
        confirmButton = { Button(onClick = onNewOrder) { Text("New order") } }
    )
}

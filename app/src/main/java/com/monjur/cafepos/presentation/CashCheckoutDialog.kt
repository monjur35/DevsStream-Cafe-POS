package com.monjur.cafepos.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.monjur.cafepos.domain.order.CashResult

@Composable
internal fun CashCheckoutDialog(
    state: CashierState,
    onInput: (String) -> Unit,
    onConfirm: () -> Unit,
    onBack: () -> Unit
) {
    val quote = state.quote ?: return
    val tender = state.tender
    AlertDialog(
        onDismissRequest = onBack,
        title = { Text(if (state.previousTotal != null) "Total changed" else "Cash payment") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                state.previousTotal?.let { Text("Previous total  ${formatBdt(it)}") }
                Text(formatBdt(quote.payablePoisha), style = MaterialTheme.typography.headlineMedium)
                Text("Checked at ${quote.serverTime.dhakaTime.toLocalTime().withNano(0)} · Dhaka")
                OutlinedTextField(
                    value = state.cashInput, onValueChange = onInput,
                    enabled = !state.submitting, singleLine = true,
                    label = { Text("Cash received (BDT)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                when {
                    tender == null && state.cashInput.isNotEmpty() ->
                        Notice("Enter a positive amount with up to two decimal places.")
                    tender == null -> Text("Enter the cash received.")
                    tender.shortfallPoisha > 0 -> Notice("Short by  ${formatBdt(tender.shortfallPoisha)}")
                    else -> {
                        Text("Applied to sale  ${formatBdt(tender.appliedPoisha)}")
                        Text("Change  ${formatBdt(tender.changePoisha)}", style = MaterialTheme.typography.titleLarge)
                    }
                }
                state.paymentError?.let { Notice(it) }
            }
        },
        confirmButton = {
            Button(onClick = onConfirm, enabled = !state.submitting && tender?.shortfallPoisha == 0L) {
                Text(if (state.submitting) "Saving…" else "Confirm cash")
            }
        },
        dismissButton = {
            TextButton(onClick = onBack, enabled = !state.submitting) { Text("Back to order") }
        }
    )
}

@Composable
internal fun ReceiptDialog(paid: CashResult.Paid, onNewOrder: () -> Unit) {
    AlertDialog(
        onDismissRequest = onNewOrder,
        title = { Text("Done") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                Text("Receipt  ${paid.receipt}")
                Text("Cash received  ${formatBdt(paid.tender.receivedPoisha)}")
                Text("Paid  ${formatBdt(paid.tender.appliedPoisha)}")
                Text("Change  ${formatBdt(paid.tender.changePoisha)}", style = MaterialTheme.typography.titleLarge)
            }
        },
        confirmButton = { Button(onClick = onNewOrder) { Text("New order") } }
    )
}

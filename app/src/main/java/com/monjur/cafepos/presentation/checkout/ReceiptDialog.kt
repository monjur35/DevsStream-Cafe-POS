package com.monjur.cafepos.presentation.checkout

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.monjur.cafepos.presentation.checkout.state.SaleReceipt
import com.monjur.cafepos.presentation.common.formatter.formatBdt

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

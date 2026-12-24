package com.monjur.cafepos.presentation.sync

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.monjur.cafepos.domain.order.UploadState
import com.monjur.cafepos.domain.sync.SaleUpload
import com.monjur.cafepos.domain.sync.SyncOrders
import com.monjur.cafepos.presentation.common.components.Notice
import com.monjur.cafepos.presentation.common.formatter.formatBdt

@Composable
internal fun UploadStatus(sales: List<SaleUpload>, error: String?, retry: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val failed = sales.count { it.upload == UploadState.FAILED }
    if (sales.isNotEmpty()) {
        TextButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            val label = if (failed == 0) "Uploads pending (${sales.size})"
                else "$failed failed · ${sales.size - failed} pending · Review uploads"
            Text(label, color = if (failed > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        }
    }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("Sale uploads") },
        text = {
            Column {
                if (sales.isEmpty()) Text("All paid orders uploaded.")
                else Text("These orders are paid. Retry only sends the saved receipt.")
                error?.let { Notice(it) }
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(sales, key = { it.clientId }) { sale ->
                        HorizontalDivider(Modifier.padding(vertical = 10.dp))
                        Text(sale.receipt, style = MaterialTheme.typography.titleSmall)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(formatBdt(sale.payablePoisha))
                                val status = if (sale.upload == UploadState.FAILED) "Failed" else "Pending"
                                Text("$status · ${sale.failedAttempts}/${SyncOrders.MAX_FAILURES} failures")
                            }
                            if (sale.upload == UploadState.FAILED) {
                                TextButton(onClick = { retry(sale.clientId) }) { Text("Retry") }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text("Close") } }
    )
}

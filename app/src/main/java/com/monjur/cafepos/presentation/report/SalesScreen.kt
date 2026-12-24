package com.monjur.cafepos.presentation.report

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.monjur.cafepos.domain.report.DailySales
import com.monjur.cafepos.presentation.common.formatter.formatBdt
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dateFormat = DateTimeFormatter.ofPattern("d MMMM uuuu", Locale.ENGLISH)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SalesScreen(model: SalesViewModel, onClose: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    var picking by rememberSaveable { mutableStateOf(false) }
    BackHandler(onBack = onClose)
    Scaffold { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Daily sales", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                TextButton(onClick = onClose) { Text("Back to POS") }
            }
            Column {
                Text(if (state.sample) "Appendix B · Sample data" else "Business day · Asia/Dhaka",
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                state.day?.let { Text(dateFormat.format(it), style = MaterialTheme.typography.titleLarge) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = model::today) { Text("Today") }
                OutlinedButton(onClick = { picking = true }) { Text("Choose date") }
            }
            if (state.sample) Text("These six sample sales are stored separately and never uploaded.")
            val sales = state.sales
            val error = state.error
            when {
                error != null -> {
                    Text(error, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = model::retry) { Text("Retry") }
                }
                sales == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                else -> SalesTotals(sales)
            }
            if (!state.sample) OutlinedButton(onClick = model::sample, modifier = Modifier.fillMaxWidth()) {
                Text("View Appendix B sample · 20 Nov 2026")
            }
        }
    }
    if (picking) {
        // Material date picker represents a calendar date using midnight UTC.
        val date = rememberDatePickerState(
            initialSelectedDateMillis = state.day?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(enabled = date.selectedDateMillis != null, onClick = {
                    date.selectedDateMillis?.let {
                        model.choose(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    picking = false
                }) { Text("View sales") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } }
        ) { DatePicker(date) }
    }
}

@Composable
private fun SalesTotals(sales: DailySales) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Total payable", style = MaterialTheme.typography.labelLarge)
            Text(formatBdt(sales.payablePoisha), style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold)
            Text(when (sales.orderCount) {
                0L -> "No paid orders for this day"
                1L -> "1 paid order"
                else -> "${sales.orderCount} paid orders"
            })
        }
    }
    SaleMetric("Cash", formatBdt(sales.cashPoisha))
    SaleMetric("Card", formatBdt(sales.cardPoisha))
    HorizontalDivider()
    SaleMetric("Top item", sales.topItem?.let { "$it · ${sales.topUnits} sold" } ?: "—")
    SaleMetric("Unsynced orders", sales.unsynced.toString())
}

@Composable
private fun SaleMetric(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(1f))
        Text(value, fontWeight = FontWeight.SemiBold)
    }
}

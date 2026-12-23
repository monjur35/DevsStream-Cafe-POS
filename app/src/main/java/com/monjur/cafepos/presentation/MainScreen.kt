package com.monjur.cafepos.presentation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.monjur.cafepos.R
import com.monjur.cafepos.domain.catalog.Catalog
import com.monjur.cafepos.domain.catalog.RefreshResult

@Composable
fun MainScreen(status: ConnectionStatus, state: CashierState, viewModel: CatalogViewModel) {
    var orderOpen by rememberSaveable { mutableStateOf(false) }
    BackHandler(orderOpen) { orderOpen = false }
    LifecycleResumeEffect(viewModel) {
        viewModel.checkTime()
        onPauseOrDispose { }
    }
    val menu = state.menu
    val count = state.lines.sumOf { it.quantity.toLong() }
    val total = state.quote?.let { formatBdt(it.payablePoisha) }
    Scaffold(
        modifier = Modifier.imePadding(),
        bottomBar = {
            if (count > 0) Surface(tonalElevation = 3.dp) {
                Button(
                    onClick = { if (orderOpen) viewModel.review() else orderOpen = true },
                    enabled = !orderOpen || (total != null && !state.refreshing && !state.saving && state.storageError == null),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.navigationBarsPadding().padding(12.dp).fillMaxWidth().heightIn(min = 56.dp)
                ) {
                    Text(if (orderOpen) "Review total" else "View order ($count)")
                    Spacer(Modifier.weight(1f))
                    Text(total ?: if (state.checking) "Checking…" else "Total unavailable")
                }
            }
        }
    ) { padding ->
        Column(Modifier.padding(padding).padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (orderOpen) TextButton(onClick = { orderOpen = false }) { Text("‹ Menu") }
                Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                    Text(if (orderOpen) "Order" else "Cafe POS",
                        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    val connection = stringResource(when (status) {
                        ConnectionStatus.ONLINE -> R.string.network_online
                        ConnectionStatus.OFFLINE -> R.string.network_offline
                        ConnectionStatus.CHECKING -> R.string.network_checking
                    })
                    Text(listOfNotNull(connection, menu?.let { "Menu v${it.version}" }).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = viewModel::refresh, enabled = !state.refreshing) {
                    Text(if (state.refreshing) "Refreshing…" else if (state.result == RefreshResult.UPDATED && state.storageError == null) "Refresh" else "Retry")
                }
            }
            state.storageError?.let { Notice(it) }
            if (state.saving) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (menu == null) {
                if (state.refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
                return@Column
            }
            val message = when (state.result) {
                RefreshResult.REQUEST_FAILED -> R.string.refresh_failed
                RefreshResult.INVALID_RESPONSE -> R.string.invalid_menu
                RefreshResult.STORAGE_FAILED -> R.string.storage_failed
                else -> null
            }
            if (message != null) Notice(stringResource(message))
            if (!state.checking && state.time == null) Notice(stringResource(R.string.time_unavailable))
            if (orderOpen) OrderPanel(state, menu, viewModel)
            else MenuGrid(menu) { viewModel.open(it) }
        }
    }
    if (menu != null) state.draft?.let { ItemDialog(menu, it, viewModel) }
    if (state.reviewing && state.quote != null) {
        val quote = state.quote
        AlertDialog(
            onDismissRequest = viewModel::dismissReview,
            title = { Text(if (state.previousTotal != null) "Total changed" else "Order review") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.previousTotal?.let { Text("Previous total  ${formatBdt(it)}") }
                    Text(formatBdt(quote.payablePoisha), style = MaterialTheme.typography.headlineMedium)
                    Text("Checked at ${quote.serverTime.dhakaTime.toLocalTime().withNano(0)} · Dhaka")
                    Text("No payment has been taken.")
                }
            },
            confirmButton = { TextButton(onClick = viewModel::dismissReview) { Text("Back to order") } }
        )
    }
}

@Composable
internal fun Notice(message: String) {
    Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(vertical = 4.dp))
}

@Composable
private fun MenuGrid(menu: Catalog, open: (String) -> Unit) {
    var filter by rememberSaveable(menu.version) { mutableStateOf<String?>(null) }
    val categories = menu.products.values.map { it.categoryId }.distinct()
    val active = filter?.takeIf { it in categories }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (category in listOf(null) + categories) {
            FilterChip(selected = category == active, onClick = { filter = category },
                label = { Text(category?.lowercase()?.replaceFirstChar { it.titlecase() } ?: "All") })
        }
    }
    val products = menu.products.entries.filter { active == null || it.value.categoryId == active }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(152.dp),
        contentPadding = PaddingValues(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(products, key = { it.key }) { (id, product) ->
            OutlinedCard(onClick = { open(id) }, shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().heightIn(min = 124.dp).padding(14.dp)) {
                    Text(product.categoryId, style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary)
                    Text(product.name, style = MaterialTheme.typography.titleMedium, minLines = 2,
                        fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(vertical = 6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(formatBdt(product.basePoisha), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                        Text("+", Modifier.background(MaterialTheme.colorScheme.primaryContainer,
                            RoundedCornerShape(10.dp)).padding(horizontal = 9.dp, vertical = 3.dp),
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }
        }
    }
}

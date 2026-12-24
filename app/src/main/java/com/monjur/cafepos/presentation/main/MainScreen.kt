package com.monjur.cafepos.presentation.main

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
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
import com.monjur.cafepos.domain.catalog.RefreshResult
import com.monjur.cafepos.presentation.cart.OrderPanel
import com.monjur.cafepos.presentation.catalog.CatalogViewModel
import com.monjur.cafepos.presentation.catalog.ItemDialog
import com.monjur.cafepos.presentation.catalog.MenuGrid
import com.monjur.cafepos.presentation.catalog.state.CashierState
import com.monjur.cafepos.presentation.checkout.CheckoutDialog
import com.monjur.cafepos.presentation.checkout.ReceiptDialog
import com.monjur.cafepos.presentation.common.components.Notice
import com.monjur.cafepos.presentation.common.formatter.formatBdt

@Composable
fun MainScreen(
    status: ConnectionStatus,
    state: CashierState,
    viewModel: CatalogViewModel,
    onSales: (() -> Unit)? = null,
    uploads: @Composable () -> Unit = {}
) {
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
                if (!orderOpen && onSales != null) {
                    TextButton(onClick = onSales) { Text("Sales") }
                }
                TextButton(onClick = viewModel::refresh, enabled = !state.refreshing) {
                    Text(if (state.refreshing) "Refreshing…" else if (state.result == RefreshResult.UPDATED && state.storageError == null) "Refresh" else "Retry")
                }
            }
            uploads()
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
    if (state.reviewing) {
        CheckoutDialog(
            state, viewModel.checkout::select, viewModel::enterAmount,
            viewModel.checkout::confirm, viewModel::dismissReview, viewModel::refreshPaymentTime
        )
    }
    state.paid?.let { paid ->
        ReceiptDialog(paid) {
            orderOpen = false
            viewModel.newOrder()
        }
    }
}

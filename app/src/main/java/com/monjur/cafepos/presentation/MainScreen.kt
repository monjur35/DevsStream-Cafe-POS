package com.monjur.cafepos.presentation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.monjur.cafepos.R
import com.monjur.cafepos.domain.catalog.RefreshResult
import com.monjur.cafepos.ui.theme.CafePOSTheme

@Composable
fun MainScreen(status: ConnectionStatus, menu: CatalogStatus?, onRefresh: () -> Unit) {
    val label = when (status) {
        ConnectionStatus.CHECKING -> R.string.network_checking
        ConnectionStatus.ONLINE -> R.string.network_online
        ConnectionStatus.OFFLINE -> R.string.network_offline
    }
    Scaffold { padding ->
        Column(Modifier.padding(padding).padding(24.dp)) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
            Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
            if (menu != null) {
                Text(stringResource(R.string.catalog_version, menu.version))
                if (!menu.timeAvailable) Text(stringResource(R.string.time_unavailable))
                val message = when (menu.result) {
                    RefreshResult.REQUEST_FAILED -> R.string.refresh_failed
                    RefreshResult.INVALID_RESPONSE -> R.string.invalid_menu
                    RefreshResult.STORAGE_FAILED -> R.string.storage_failed
                    else -> null
                }
                if (message != null) Text(stringResource(message))
                Button(onClick = onRefresh, enabled = !menu.refreshing) {
                    Text(stringResource(if (menu.refreshing) R.string.refreshing else R.string.refresh))
                }
            }
        }
    }
}

@Preview
@Composable
private fun MainScreenPreview() {
    CafePOSTheme { MainScreen(ConnectionStatus.OFFLINE, CatalogStatus(1, true, false)) {} }
}

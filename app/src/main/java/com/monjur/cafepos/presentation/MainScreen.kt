package com.monjur.cafepos.presentation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.monjur.cafepos.R
import com.monjur.cafepos.ui.theme.CafePOSTheme

@Composable
fun MainScreen(status: ConnectionStatus) {
    val label = when (status) {
        ConnectionStatus.CHECKING -> R.string.network_checking
        ConnectionStatus.ONLINE -> R.string.network_online
        ConnectionStatus.OFFLINE -> R.string.network_offline
    }
    Scaffold { padding ->
        Column(Modifier.padding(padding).padding(24.dp)) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
            Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Preview
@Composable
private fun MainScreenPreview() {
    CafePOSTheme { MainScreen(ConnectionStatus.OFFLINE) }
}

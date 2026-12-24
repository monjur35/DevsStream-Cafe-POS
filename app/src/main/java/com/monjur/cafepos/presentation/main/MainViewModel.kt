package com.monjur.cafepos.presentation.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.monjur.cafepos.domain.NetworkMonitor
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

enum class ConnectionStatus {
    CHECKING,
    ONLINE,
    OFFLINE
}

@HiltViewModel
class MainViewModel @Inject constructor(monitor: NetworkMonitor) : ViewModel() {

    val connectionStatus: StateFlow<ConnectionStatus> = monitor.isOnline
        .map { online ->
            if (online) ConnectionStatus.ONLINE
            else ConnectionStatus.OFFLINE
        }
        .stateIn(

            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(
                stopTimeoutMillis = 5_000,
                replayExpirationMillis = 0
            ),
            initialValue = ConnectionStatus.CHECKING
        )
}

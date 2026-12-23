package com.monjur.cafepos.domain

import kotlinx.coroutines.flow.Flow

interface NetworkMonitor {
    val isOnline: Flow<Boolean> // for internet connection
}

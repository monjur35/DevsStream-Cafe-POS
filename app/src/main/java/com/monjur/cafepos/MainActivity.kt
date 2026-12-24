package com.monjur.cafepos

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.monjur.cafepos.presentation.catalog.CatalogViewModel
import com.monjur.cafepos.presentation.main.MainScreen
import com.monjur.cafepos.presentation.main.MainViewModel
import com.monjur.cafepos.presentation.report.SalesScreen
import com.monjur.cafepos.presentation.report.SalesViewModel
import com.monjur.cafepos.presentation.sync.UploadStatus
import com.monjur.cafepos.presentation.sync.UploadsViewModel
import com.monjur.cafepos.ui.theme.CafePOSTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    private val sales: SalesViewModel by viewModels()
    private val uploads: UploadsViewModel by viewModels()
    private val catalog: CatalogViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CafePOSTheme {
                var showSales by rememberSaveable { mutableStateOf(false) }
                if (showSales) {
                    SalesScreen(sales) { showSales = false }
                    return@CafePOSTheme
                }
                val status by viewModel.connectionStatus.collectAsStateWithLifecycle()
                val menu by catalog.status.collectAsStateWithLifecycle()
                val pending by uploads.outstanding.collectAsStateWithLifecycle()
                val error by uploads.error.collectAsStateWithLifecycle()
                MainScreen(status, menu, catalog, onSales = { showSales = true }) {
                    UploadStatus(pending, error, uploads::retry)
                }
            }
        }
    }
}

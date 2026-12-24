package com.monjur.cafepos

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.monjur.cafepos.presentation.CatalogViewModel
import com.monjur.cafepos.presentation.MainScreen
import com.monjur.cafepos.presentation.MainViewModel
import com.monjur.cafepos.presentation.UploadStatus
import com.monjur.cafepos.presentation.UploadsViewModel
import com.monjur.cafepos.ui.theme.CafePOSTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    private val uploads: UploadsViewModel by viewModels()
    private val catalog: CatalogViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CafePOSTheme {
                val status by viewModel.connectionStatus.collectAsStateWithLifecycle()
                val menu by catalog.status.collectAsStateWithLifecycle()
                val pending by uploads.outstanding.collectAsStateWithLifecycle()
                val error by uploads.error.collectAsStateWithLifecycle()
                MainScreen(status, menu, catalog) {
                    UploadStatus(pending, error, uploads::retry)
                }
            }
        }
    }
}

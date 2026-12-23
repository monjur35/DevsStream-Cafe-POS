package com.monjur.cafepos.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.monjur.cafepos.domain.catalog.CatalogRepository
import com.monjur.cafepos.domain.catalog.RefreshResult
import com.monjur.cafepos.domain.time.BusinessClock
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class CatalogStatus(
    val version: Int,
    val timeAvailable: Boolean,
    val refreshing: Boolean,
    val result: RefreshResult? = null
)

@HiltViewModel
class CatalogViewModel @Inject constructor(
    private val catalog: CatalogRepository,
    private val clock: BusinessClock
) : ViewModel() {
    private val state = MutableStateFlow<CatalogStatus?>(null)
    val status = state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        if (state.value?.refreshing == true) return
        viewModelScope.launch {
            state.value = CatalogStatus(catalog.current().version, clock.now() != null, true)
            val result = catalog.refresh()
            state.value = CatalogStatus(catalog.current().version, clock.now() != null, false, result)
        }
    }
}

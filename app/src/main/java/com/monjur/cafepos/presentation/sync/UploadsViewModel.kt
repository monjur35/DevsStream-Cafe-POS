package com.monjur.cafepos.presentation.sync

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.monjur.cafepos.domain.sync.UploadQueue
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@HiltViewModel
class UploadsViewModel @Inject constructor(private val queue: UploadQueue) : ViewModel() {
    private val message = MutableStateFlow<String?>(null)
    val error = message.asStateFlow()
    val outstanding = queue.outstanding().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    fun retry(id: String) {
        viewModelScope.launch {
            message.value = try {
                queue.retryFailed(id)
                null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                "Could not queue the upload. Check storage and try again."
            }
        }
    }
}

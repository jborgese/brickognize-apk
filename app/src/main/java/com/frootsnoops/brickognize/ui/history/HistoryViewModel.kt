package com.frootsnoops.brickognize.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.frootsnoops.brickognize.domain.model.ScanHistoryItem
import com.frootsnoops.brickognize.domain.model.UserError
import com.frootsnoops.brickognize.domain.model.toUserError
import com.frootsnoops.brickognize.domain.usecase.GetScanHistoryUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

data class HistoryUiState(
    val historyItems: List<ScanHistoryItem> = emptyList(),
    val isLoading: Boolean = false,
    val error: UserError? = null
)

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val getScanHistoryUseCase: GetScanHistoryUseCase
) : ViewModel() {
    
    private val _uiState = MutableStateFlow(HistoryUiState(isLoading = true))
    val uiState: StateFlow<HistoryUiState> = _uiState.asStateFlow()
    
    init {
        loadHistory()
    }
    
    private fun loadHistory() {
        viewModelScope.launch {
            getScanHistoryUseCase(limit = 50)
                .catch { e ->
                    Timber.e(e, "Failed to load scan history")
                    _uiState.value = HistoryUiState(error = e.toUserError())
                }
                .collect { items ->
                    _uiState.value = HistoryUiState(
                        historyItems = items,
                        isLoading = false
                    )
                }
        }
    }
    
    fun refresh() {
        loadHistory()
    }
}

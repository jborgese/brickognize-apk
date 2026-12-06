package com.frootsnoops.brickognize.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.frootsnoops.brickognize.data.repository.PartRepository
import com.frootsnoops.brickognize.domain.model.BrickItem
import com.frootsnoops.brickognize.domain.model.UserError
import com.frootsnoops.brickognize.domain.model.toUserError
import com.frootsnoops.brickognize.domain.usecase.DeletePartUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

private const val SEARCH_DEBOUNCE_MILLIS = 300L

data class SearchUiState(
    val query: String = "",
    val results: List<BrickItem> = emptyList(),
    val resultsQuery: String = "",
    val error: UserError? = null
) {
    val isSearching: Boolean get() = query.trim() != resultsQuery
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val partRepository: PartRepository,
    private val deletePartUseCase: DeletePartUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private val query = MutableStateFlow("")

    init {
        viewModelScope.launch {
            query
                .debounce(SEARCH_DEBOUNCE_MILLIS)
                .map { it.trim() }
                .flatMapLatest(::resultsFor)
                .collect { (resultsQuery, results) ->
                    _uiState.update { it.copy(results = results, resultsQuery = resultsQuery) }
                }
        }
    }

    private fun resultsFor(trimmedQuery: String): Flow<Pair<String, List<BrickItem>>> =
        if (trimmedQuery.isEmpty()) {
            flowOf(trimmedQuery to emptyList())
        } else {
            partRepository.searchPartsFlow(trimmedQuery).map { trimmedQuery to it }
        }

    fun onQueryChange(newQuery: String) {
        _uiState.update { it.copy(query = newQuery) }
        query.value = newQuery
    }

    fun deletePart(partId: String) {
        viewModelScope.launch {
            try {
                Timber.i("Deleting part from search: $partId")
                deletePartUseCase(partId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to delete part: $partId")
                _uiState.update { it.copy(error = e.toUserError()) }
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }
}

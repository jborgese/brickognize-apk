package com.frootsnoops.brickognize.ui.bins

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.frootsnoops.brickognize.data.repository.BinLocationRepository
import com.frootsnoops.brickognize.domain.model.BinLocation
import com.frootsnoops.brickognize.domain.model.BrickItem
import com.frootsnoops.brickognize.domain.model.ImportSummary
import com.frootsnoops.brickognize.domain.model.Result
import com.frootsnoops.brickognize.domain.model.UserError
import com.frootsnoops.brickognize.domain.model.toUserError
import com.frootsnoops.brickognize.domain.usecase.DeleteBinLocationUseCase
import com.frootsnoops.brickognize.domain.usecase.ExportBinLocationsUseCase
import com.frootsnoops.brickognize.domain.usecase.DeletePartUseCase
import com.frootsnoops.brickognize.domain.usecase.GetAllBinLocationsUseCase
import com.frootsnoops.brickognize.domain.usecase.GetPartsByBinUseCase
import com.frootsnoops.brickognize.domain.usecase.ImportBinLocationsUseCase
import com.frootsnoops.brickognize.util.BackupFileReader
import com.frootsnoops.brickognize.util.ExportFileWriter
import dagger.hilt.android.lifecycle.HiltViewModel
import timber.log.Timber
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class BinWithCount(
    val binLocation: BinLocation,
    val partCount: Int,
    val previewParts: List<BrickItem> = emptyList()
)

data class BinsUiState(
    val bins: List<BinWithCount> = emptyList(),
    val binLastModifiedAt: Map<Long, Long> = emptyMap(),
    val selectedBin: BinLocation? = null,
    val partsInSelectedBin: List<BrickItem> = emptyList(),
    val isLoadingBinParts: Boolean = false,
    val isLoading: Boolean = false,
    val exportMessage: String? = null,
    val exportFileUri: Uri? = null,
    val importMessage: String? = null,
    val error: UserError? = null
)

@HiltViewModel
class BinsViewModel @Inject constructor(
    private val getAllBinLocationsUseCase: GetAllBinLocationsUseCase,
    private val getPartsByBinUseCase: GetPartsByBinUseCase,
    private val binLocationRepository: BinLocationRepository,
    private val exportBinLocationsUseCase: ExportBinLocationsUseCase,
    private val importBinLocationsUseCase: ImportBinLocationsUseCase,
    private val deletePartUseCase: DeletePartUseCase,
    private val deleteBinLocationUseCase: DeleteBinLocationUseCase,
    private val exportFileWriter: ExportFileWriter,
    private val backupFileReader: BackupFileReader
) : ViewModel() {
    
    private val _uiState = MutableStateFlow(BinsUiState(isLoading = true))
    val uiState: StateFlow<BinsUiState> = _uiState.asStateFlow()
    private var binsJob: Job? = null
    private var selectionJob: Job? = null
    
    init {
        loadBins()
    }
    
    private fun loadBins() {
        binsJob?.cancel()
        _uiState.update { it.copy(isLoading = true) }
        binsJob = viewModelScope.launch {
            getAllBinLocationsUseCase()
                .combine(binLocationRepository.getBinLatestPartUpdatesFlow()) { bins, latestPartUpdates ->
                    val binLastModifiedAt = bins.associate { bin ->
                        val latestPartUpdate = latestPartUpdates[bin.id] ?: 0L
                        bin.id to maxOf(bin.createdAt, latestPartUpdate)
                    }
                    bins to binLastModifiedAt
                }
                .collect { (bins, binLastModifiedAt) ->
                    // Get part counts and preview parts for each bin
                    val binsWithCounts = bins.map { bin ->
                        val count = binLocationRepository.getPartCountForBin(bin.id)
                        val parts = try {
                            // Get the first emission (current value) instead of collecting continuously
                            getPartsByBinUseCase(bin.id).first().take(5)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Timber.e(e, "Failed to load preview parts for bin ${bin.id}")
                            emptyList()
                        }
                        BinWithCount(bin, count, parts)
                    }

                    _uiState.update {
                        it.copy(
                            bins = binsWithCounts,
                            binLastModifiedAt = binLastModifiedAt,
                            isLoading = false
                        )
                    }
                    Timber.d("Loaded ${binsWithCounts.size} bins with modification metadata")
                }
        }
    }
    
    fun selectBin(binLocation: BinLocation) {
        _uiState.update {
            it.copy(selectedBin = binLocation, partsInSelectedBin = emptyList(), isLoadingBinParts = true)
        }
        
        selectionJob?.cancel()
        selectionJob = viewModelScope.launch {
            getPartsByBinUseCase(binLocation.id).collect { parts ->
                _uiState.update { it.copy(partsInSelectedBin = parts, isLoadingBinParts = false) }
            }
        }
    }
    
    fun clearSelection() {
        selectionJob?.cancel()
        _uiState.update { 
            it.copy(
                selectedBin = null,
                partsInSelectedBin = emptyList(),
                isLoadingBinParts = false
            )
        }
    }
    
    fun refresh() {
        loadBins()
    }
    
    fun exportBinLocations() {
        viewModelScope.launch {
            when (val result = exportBinLocationsUseCase()) {
                is Result.Success -> {
                    Timber.i("Export successful, JSON size: ${result.data.length}")
                    writeExportFile(result.data)
                }
                is Result.Error -> {
                    Timber.e(result.exception, "Export failed: ${result.message}")
                    _uiState.update { it.copy(exportMessage = "Export failed: ${result.message}") }
                }
                is Result.Loading -> {
                    // Not used in this use case
                }
            }
        }
    }
    
    private suspend fun writeExportFile(json: String) {
        try {
            val uri = exportFileWriter.writeBinLocationsExport(json)
            _uiState.update { it.copy(exportMessage = "Export successful", exportFileUri = uri) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.e(e, "Failed to write export file")
            _uiState.update { it.copy(exportMessage = "Export failed: couldn't save the export file") }
        }
    }

    fun clearExportFileUri() {
        _uiState.update { it.copy(exportFileUri = null) }
    }

    fun importBinLocations(uri: Uri) {
        viewModelScope.launch {
            when (val result = importBackupFile(uri)) {
                is Result.Success -> {
                    val summary = result.data
                    Timber.i("Import successful: ${summary.binsImported} bins and ${summary.partsImported} parts imported")
                    _uiState.update { 
                        it.copy(
                            importMessage = "Successfully imported ${summary.binsImported} bin location${if (summary.binsImported != 1) "s" else ""} and ${summary.partsImported} part${if (summary.partsImported != 1) "s" else ""}"
                        ) 
                    }
                    loadBins() // Refresh the list
                }
                is Result.Error -> {
                    Timber.e(result.exception, "Import failed: ${result.message}")
                    _uiState.update { it.copy(error = result.toUserError()) }
                }
                is Result.Loading -> {
                    // Not used in this use case
                }
            }
        }
    }
    
    private suspend fun importBackupFile(uri: Uri): Result<ImportSummary> {
        val json = try {
            backupFileReader.readBinLocationsBackup(uri)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.e(e, "Failed to read import file")
            return Result.Error(e)
        }
        return importBinLocationsUseCase(json)
    }
    
    fun clearExportMessage() {
        _uiState.update { it.copy(exportMessage = null) }
    }
    
    fun clearImportMessage() {
        _uiState.update { it.copy(importMessage = null) }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }
    
    fun deleteBin(binLocation: BinLocation) {
        viewModelScope.launch {
            try {
                Timber.i("Deleting bin: ${binLocation.label} (ID: ${binLocation.id})")
                deleteBinLocationUseCase(binLocation)
                
                // Clear selection if the deleted bin was selected
                if (_uiState.value.selectedBin?.id == binLocation.id) {
                    clearSelection()
                }
                
                // Refresh the bins list
                loadBins()
                Timber.i("Bin deleted successfully: ${binLocation.label}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to delete bin: ${binLocation.label}")
                _uiState.update { it.copy(error = e.toUserError()) }
            }
        }
    }

    fun deletePart(part: BrickItem) {
        viewModelScope.launch {
            try {
                Timber.i("Deleting part: ${part.id} from bin ${part.binLocation?.label}")
                deletePartUseCase(part.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to delete part: ${part.id}")
                _uiState.update { it.copy(error = e.toUserError()) }
            }
        }
    }
}

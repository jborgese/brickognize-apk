package com.frootsnoops.brickognize.ui.bins

import android.net.Uri
import app.cash.turbine.test
import com.frootsnoops.brickognize.data.repository.BinLocationRepository
import com.frootsnoops.brickognize.domain.model.BinLocation
import com.frootsnoops.brickognize.domain.model.BrickItem
import com.frootsnoops.brickognize.domain.model.ImportSummary
import com.frootsnoops.brickognize.domain.model.InvalidBackupException
import com.frootsnoops.brickognize.domain.model.Result
import com.frootsnoops.brickognize.domain.model.UserError
import com.frootsnoops.brickognize.domain.usecase.DeleteBinLocationUseCase
import com.frootsnoops.brickognize.domain.usecase.ExportBinLocationsUseCase
import com.frootsnoops.brickognize.domain.usecase.DeletePartUseCase
import com.frootsnoops.brickognize.domain.usecase.GetAllBinLocationsUseCase
import com.frootsnoops.brickognize.domain.usecase.GetPartsByBinUseCase
import com.frootsnoops.brickognize.domain.usecase.ImportBinLocationsUseCase
import com.frootsnoops.brickognize.util.BackupFileReader
import com.frootsnoops.brickognize.util.ExportFileWriter
import com.google.common.truth.Truth.assertThat
import io.mockk.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.DisplayName
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
@DisplayName("BinsViewModel Tests")
class BinsViewModelTest {

    private lateinit var viewModel: BinsViewModel
    private lateinit var getAllBinLocationsUseCase: GetAllBinLocationsUseCase
    private lateinit var getPartsByBinUseCase: GetPartsByBinUseCase
    private lateinit var binLocationRepository: BinLocationRepository
    private lateinit var exportBinLocationsUseCase: ExportBinLocationsUseCase
    private lateinit var importBinLocationsUseCase: ImportBinLocationsUseCase
    private lateinit var deletePartUseCase: DeletePartUseCase
    private lateinit var deleteBinLocationUseCase: DeleteBinLocationUseCase
    private lateinit var exportFileWriter: ExportFileWriter
    private lateinit var backupFileReader: BackupFileReader
    private val testDispatcher = StandardTestDispatcher()

    private val bin1CreatedAt = 1_000L
    private val bin2CreatedAt = 2_000L
    private val bin1LatestPartUpdatedAt = 3_000L
    private val bin2LatestPartUpdatedAt = 1_500L
    private val bin1 = BinLocation(1L, "A1", "Top shelf", bin1CreatedAt)
    private val bin2 = BinLocation(2L, "B2", "Bottom drawer", bin2CreatedAt)
    private val part1 = BrickItem("p1", "Part 1", "part", imgUrl = "url1")
    private val part2 = BrickItem("p2", "Part 2", "part", imgUrl = "url2")

    @BeforeEach
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        getAllBinLocationsUseCase = mockk()
        getPartsByBinUseCase = mockk()
        binLocationRepository = mockk()
        exportBinLocationsUseCase = mockk()
        importBinLocationsUseCase = mockk()
        deletePartUseCase = mockk(relaxed = true)
        deleteBinLocationUseCase = mockk(relaxed = true)
        exportFileWriter = mockk()
        backupFileReader = mockk()

        every { getAllBinLocationsUseCase() } returns flowOf(listOf(bin1, bin2))
        every { binLocationRepository.getBinLatestPartUpdatesFlow() } returns flowOf(
            mapOf(
                bin1.id to bin1LatestPartUpdatedAt,
                bin2.id to bin2LatestPartUpdatedAt
            )
        )
        coEvery { binLocationRepository.getPartCountForBin(1L) } returns 5
        coEvery { binLocationRepository.getPartCountForBin(2L) } returns 3

        viewModel = BinsViewModel(
            getAllBinLocationsUseCase,
            getPartsByBinUseCase,
            binLocationRepository,
            exportBinLocationsUseCase,
            importBinLocationsUseCase,
            deletePartUseCase,
            deleteBinLocationUseCase,
            exportFileWriter,
            backupFileReader
        )
        testDispatcher.scheduler.advanceUntilIdle()
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
        clearAllMocks()
    }

    @Test
    @DisplayName("Initial state loads bins with counts")
    fun `initial state loads bins with counts`() = runTest {
        viewModel.uiState.test {
            val state = awaitItem()
            assertThat(state.isLoading).isFalse()
            assertThat(state.bins).hasSize(2)
            assertThat(state.bins[0].binLocation).isEqualTo(bin1)
            assertThat(state.bins[0].partCount).isEqualTo(5)
            assertThat(state.bins[1].binLocation).isEqualTo(bin2)
            assertThat(state.bins[1].partCount).isEqualTo(3)
            assertThat(state.binLastModifiedAt[bin1.id]).isEqualTo(bin1LatestPartUpdatedAt)
            assertThat(state.binLastModifiedAt[bin2.id]).isEqualTo(bin2CreatedAt)
        }
    }

    @Test
    @DisplayName("Select bin loads parts for that bin")
    fun `selectBin loads parts for bin`() = runTest {
        every { getPartsByBinUseCase(1L) } returns flowOf(listOf(part1, part2))

        viewModel.selectBin(bin1)
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.uiState.test {
            val state = awaitItem()
            assertThat(state.selectedBin).isEqualTo(bin1)
            assertThat(state.partsInSelectedBin).containsExactly(part1, part2)
        }

        verify { getPartsByBinUseCase(1L) }
    }

    @Test
    @DisplayName("Select bin with no parts returns empty list")
    fun `selectBin with no parts returns empty list`() = runTest {
        every { getPartsByBinUseCase(2L) } returns flowOf(emptyList())

        viewModel.selectBin(bin2)
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.uiState.test {
            val state = awaitItem()
            assertThat(state.selectedBin).isEqualTo(bin2)
            assertThat(state.partsInSelectedBin).isEmpty()
        }
    }

    @Test
    @DisplayName("Clear selection resets selected bin and parts")
    fun `clearSelection resets state`() = runTest {
        every { getPartsByBinUseCase(1L) } returns flowOf(listOf(part1))
        
        viewModel.selectBin(bin1)
        testDispatcher.scheduler.advanceUntilIdle()
        
        viewModel.clearSelection()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.uiState.test {
            val state = awaitItem()
            assertThat(state.selectedBin).isNull()
            assertThat(state.partsInSelectedBin).isEmpty()
        }
    }

    @Test
    @DisplayName("Refresh reloads bins and counts")
    fun `refresh reloads bins`() = runTest {
        val bin3 = BinLocation(3L, "C3", "New bin", System.currentTimeMillis())
        
        // Change what getAllBinLocationsUseCase returns
        every { getAllBinLocationsUseCase() } returns flowOf(listOf(bin1, bin2, bin3))
        coEvery { binLocationRepository.getPartCountForBin(3L) } returns 7

        viewModel.refresh()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.uiState.test {
            val state = awaitItem()
            assertThat(state.bins).hasSize(3)
            assertThat(state.bins[2].binLocation).isEqualTo(bin3)
            assertThat(state.bins[2].partCount).isEqualTo(7)
        }
    }

    @Test
    @DisplayName("Loading state is true initially then false after load")
    fun `loading state transitions correctly`() = runTest {
        // Create new viewModel to catch initial loading state
        val newViewModel = BinsViewModel(
            getAllBinLocationsUseCase,
            getPartsByBinUseCase,
            binLocationRepository,
            exportBinLocationsUseCase,
            importBinLocationsUseCase,
            deletePartUseCase,
            deleteBinLocationUseCase,
            exportFileWriter,
            backupFileReader
        )

        newViewModel.uiState.test {
            val initialState = awaitItem()
            assertThat(initialState.isLoading).isTrue()
            
            testDispatcher.scheduler.advanceUntilIdle()
            
            val loadedState = awaitItem()
            assertThat(loadedState.isLoading).isFalse()
        }
    }

    @Test
    @DisplayName("Selecting different bins updates parts list")
    fun `selecting different bins updates parts`() = runTest {
        val bin1Parts = listOf(part1)
        val bin2Parts = listOf(part2)
        
        every { getPartsByBinUseCase(1L) } returns flowOf(bin1Parts)
        every { getPartsByBinUseCase(2L) } returns flowOf(bin2Parts)

        viewModel.uiState.test {
            // Skip initial loading state
            skipItems(1)
            
            viewModel.selectBin(bin1)
            testDispatcher.scheduler.advanceUntilIdle()

            // First emission: selectedBin is set
            awaitItem()
            // Second emission: parts are loaded
            var state = awaitItem()
            assertThat(state.partsInSelectedBin).isEqualTo(bin1Parts)

            viewModel.selectBin(bin2)
            testDispatcher.scheduler.advanceUntilIdle()

            // First emission: selectedBin is updated
            awaitItem()
            // Second emission: new parts are loaded
            state = awaitItem()
            assertThat(state.partsInSelectedBin).isEqualTo(bin2Parts)
        }
    }

    @Test
    @DisplayName("Empty bins list shows no bins")
    fun `empty bins list shows no bins`() = runTest {
        every { getAllBinLocationsUseCase() } returns flowOf(emptyList())
        
        val emptyViewModel = BinsViewModel(
            getAllBinLocationsUseCase,
            getPartsByBinUseCase,
            binLocationRepository,
            exportBinLocationsUseCase,
            importBinLocationsUseCase,
            deletePartUseCase,
            deleteBinLocationUseCase,
            exportFileWriter,
            backupFileReader
        )
        testDispatcher.scheduler.advanceUntilIdle()

        emptyViewModel.uiState.test {
            val state = awaitItem()
            assertThat(state.bins).isEmpty()
            assertThat(state.binLastModifiedAt).isEmpty()
            assertThat(state.isLoading).isFalse()
        }
    }

    @Test
    @DisplayName("Delete bin invokes use case and clears selection")
    fun `deleteBin deletes selected bin and clears details`() = runTest {
        every { getPartsByBinUseCase(1L) } returns flowOf(listOf(part1))
        viewModel.selectBin(bin1)
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.deleteBin(bin1)
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify(exactly = 1) { deleteBinLocationUseCase(bin1) }
        val state = viewModel.uiState.value
        assertThat(state.selectedBin).isNull()
        assertThat(state.partsInSelectedBin).isEmpty()
    }

    @Test
    @DisplayName("Delete bin failure shows a user error without the exception text")
    fun `deleteBin failure shows user error`() = runTest {
        coEvery { deleteBinLocationUseCase(bin1) } throws RuntimeException("boom")

        viewModel.deleteBin(bin1)
        testDispatcher.scheduler.advanceUntilIdle()

        val error = viewModel.uiState.value.error
        assertThat(error).isInstanceOf(UserError.Unknown::class.java)
        assertThat(error!!.message).doesNotContain("boom")
    }

    @Test
    @DisplayName("Export writes the backup file and exposes its URI for sharing")
    fun `export writes file and exposes its uri`() = runTest {
        val exportUri = mockk<Uri>()
        coEvery { exportBinLocationsUseCase() } returns Result.Success("{\"binLocations\":[]}")
        coEvery { exportFileWriter.writeBinLocationsExport("{\"binLocations\":[]}") } returns exportUri

        viewModel.exportBinLocations()
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.exportFileUri).isEqualTo(exportUri)
    }

    @Test
    @DisplayName("Export failure writes no file and exposes no URI")
    fun `export failure writes no file`() = runTest {
        coEvery { exportBinLocationsUseCase() } returns
            Result.Error(Exception("No bin locations found"), "No bin locations to export")

        viewModel.exportBinLocations()
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify(exactly = 0) { exportFileWriter.writeBinLocationsExport(any()) }
        assertThat(viewModel.uiState.value.exportFileUri).isNull()
    }

    @Test
    @DisplayName("Export file write failure sets an export message and exposes no URI")
    fun `export file write failure sets export message`() = runTest {
        coEvery { exportBinLocationsUseCase() } returns Result.Success("{}")
        coEvery { exportFileWriter.writeBinLocationsExport(any()) } throws IOException("disk full")

        viewModel.exportBinLocations()
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.exportFileUri).isNull()
        assertThat(viewModel.uiState.value.exportMessage).isEqualTo("Export failed: couldn't save the export file")
    }

    @Test
    @DisplayName("Deleted bin no longer appears in bin locations list")
    fun `deleteBin removes bin from bins ui state when data source updates`() = runTest {
        val binsFlow = MutableStateFlow(listOf(bin1, bin2))
        val latestUpdatesFlow = MutableStateFlow(
            mapOf(
                bin1.id to bin1LatestPartUpdatedAt,
                bin2.id to bin2LatestPartUpdatedAt
            )
        )

        every { getAllBinLocationsUseCase() } returns binsFlow
        every { binLocationRepository.getBinLatestPartUpdatesFlow() } returns latestUpdatesFlow
        coEvery { binLocationRepository.getPartCountForBin(bin1.id) } returns 5
        coEvery { binLocationRepository.getPartCountForBin(bin2.id) } returns 3
        coEvery { deleteBinLocationUseCase(bin1) } coAnswers {
            binsFlow.value = listOf(bin2)
            latestUpdatesFlow.value = mapOf(bin2.id to bin2LatestPartUpdatedAt)
            Unit
        }

        val deletingViewModel = BinsViewModel(
            getAllBinLocationsUseCase = getAllBinLocationsUseCase,
            getPartsByBinUseCase = getPartsByBinUseCase,
            binLocationRepository = binLocationRepository,
            exportBinLocationsUseCase = exportBinLocationsUseCase,
            importBinLocationsUseCase = importBinLocationsUseCase,
            deletePartUseCase = deletePartUseCase,
            deleteBinLocationUseCase = deleteBinLocationUseCase,
            exportFileWriter = exportFileWriter,
            backupFileReader = backupFileReader
        )

        testDispatcher.scheduler.advanceUntilIdle()
        assertThat(deletingViewModel.uiState.value.bins.map { it.binLocation.id })
            .containsExactly(bin1.id, bin2.id)

        deletingViewModel.deleteBin(bin1)
        testDispatcher.scheduler.advanceUntilIdle()

        val state = deletingViewModel.uiState.value
        assertThat(state.bins.map { it.binLocation.id }).containsExactly(bin2.id)
        assertThat(state.bins.map { it.binLocation.label }).doesNotContain(bin1.label)
    }

    @Test
    @DisplayName("Cancelled bin delete reports no failure")
    fun `cancelled deleteBin reports no failure`() = runTest {
        coEvery { deleteBinLocationUseCase(bin1) } throws CancellationException("cancelled")

        viewModel.deleteBin(bin1)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.error).isNull()
    }

    @Test
    @DisplayName("Import reads the picked file and reports what it imported")
    fun `import reads picked file and reports summary`() = runTest {
        val uri = mockk<Uri>()
        coEvery { backupFileReader.readBinLocationsBackup(uri) } returns "{}"
        coEvery { importBinLocationsUseCase("{}") } returns
            Result.Success(ImportSummary(binsImported = 2, partsImported = 1))

        viewModel.importBinLocations(uri)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.importMessage)
            .isEqualTo("Successfully imported 2 bin locations and 1 part")
        assertThat(viewModel.uiState.value.error).isNull()
    }

    @Test
    @DisplayName("Import of a file the reader rejects shows an invalid-backup error and imports nothing")
    fun `import of rejected file shows invalid backup error`() = runTest {
        val uri = mockk<Uri>()
        coEvery { backupFileReader.readBinLocationsBackup(uri) } throws InvalidBackupException("too large")

        viewModel.importBinLocations(uri)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.error).isInstanceOf(UserError.InvalidBackup::class.java)
        coVerify(exactly = 0) { importBinLocationsUseCase(any()) }
    }

    @Test
    @DisplayName("Select bin is loading until the bin's parts arrive")
    fun `selectBin is loading until parts arrive`() = runTest {
        val parts = MutableSharedFlow<List<BrickItem>>()
        every { getPartsByBinUseCase(1L) } returns parts

        viewModel.selectBin(bin1)
        testDispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.uiState.value.isLoadingBinParts).isTrue()

        parts.emit(listOf(part1))
        testDispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.uiState.value.isLoadingBinParts).isFalse()
        assertThat(viewModel.uiState.value.partsInSelectedBin).containsExactly(part1)
    }

    @Test
    @DisplayName("Selecting another bin drops the previous bin's parts straight away")
    fun `selecting another bin clears previous parts immediately`() = runTest {
        every { getPartsByBinUseCase(1L) } returns flowOf(listOf(part1))
        every { getPartsByBinUseCase(2L) } returns MutableSharedFlow()

        viewModel.selectBin(bin1)
        testDispatcher.scheduler.advanceUntilIdle()
        viewModel.selectBin(bin2)
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertThat(state.selectedBin).isEqualTo(bin2)
        assertThat(state.partsInSelectedBin).isEmpty()
        assertThat(state.isLoadingBinParts).isTrue()
    }

    @Test
    @DisplayName("Clearing the selection while a bin's parts load stops loading")
    fun `clearSelection while parts load stops loading`() = runTest {
        every { getPartsByBinUseCase(1L) } returns MutableSharedFlow()

        viewModel.selectBin(bin1)
        testDispatcher.scheduler.advanceUntilIdle()
        viewModel.clearSelection()

        assertThat(viewModel.uiState.value.isLoadingBinParts).isFalse()
    }
}

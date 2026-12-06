package com.frootsnoops.brickognize.ui.search

import com.frootsnoops.brickognize.data.repository.PartRepository
import com.frootsnoops.brickognize.domain.model.BrickItem
import com.frootsnoops.brickognize.domain.model.toUserError
import com.frootsnoops.brickognize.domain.usecase.DeletePartUseCase
import com.google.common.truth.Truth.assertThat
import io.mockk.Runs
import io.mockk.clearAllMocks
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
@DisplayName("SearchViewModel Tests")
class SearchViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var partRepository: PartRepository
    private lateinit var deletePartUseCase: DeletePartUseCase
    private lateinit var viewModel: SearchViewModel

    private val brick = BrickItem(id = "3001", name = "Brick 2 x 4", type = "part")

    @BeforeEach
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        partRepository = mockk()
        deletePartUseCase = mockk()
        viewModel = SearchViewModel(partRepository, deletePartUseCase)
        testDispatcher.scheduler.advanceUntilIdle()
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
        clearAllMocks()
    }

    @Test
    fun `starts idle with no results`() = runTest {
        assertThat(viewModel.uiState.value).isEqualTo(SearchUiState())
        assertThat(viewModel.uiState.value.isSearching).isFalse()
    }

    @Test
    fun `is searching until the debounce passes, then shows matching parts`() = runTest {
        every { partRepository.searchPartsFlow("brick") } returns flowOf(listOf(brick))

        viewModel.onQueryChange("brick")

        assertThat(viewModel.uiState.value).isEqualTo(SearchUiState(query = "brick"))
        assertThat(viewModel.uiState.value.isSearching).isTrue()

        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value).isEqualTo(
            SearchUiState(query = "brick", results = listOf(brick), resultsQuery = "brick")
        )
        assertThat(viewModel.uiState.value.isSearching).isFalse()
    }

    @Test
    fun `waits for typing to pause before searching`() = runTest {
        every { partRepository.searchPartsFlow("b") } returns flowOf(emptyList())
        every { partRepository.searchPartsFlow("br") } returns flowOf(listOf(brick))

        viewModel.onQueryChange("b")
        testDispatcher.scheduler.advanceTimeBy(100)
        viewModel.onQueryChange("br")
        testDispatcher.scheduler.advanceUntilIdle()

        verify(exactly = 0) { partRepository.searchPartsFlow("b") }
        verify(exactly = 1) { partRepository.searchPartsFlow("br") }
    }

    @Test
    fun `ignores results that arrive for a query the user has typed past`() = runTest {
        val plate = BrickItem(id = "3024", name = "Plate 1 x 1", type = "part")
        val brickResults = MutableSharedFlow<List<BrickItem>>()
        every { partRepository.searchPartsFlow("brick") } returns brickResults
        every { partRepository.searchPartsFlow("plate") } returns flowOf(listOf(plate))
        viewModel.onQueryChange("brick")
        testDispatcher.scheduler.advanceUntilIdle()
        viewModel.onQueryChange("plate")
        testDispatcher.scheduler.advanceUntilIdle()

        brickResults.emit(listOf(brick))
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value).isEqualTo(
            SearchUiState(query = "plate", results = listOf(plate), resultsQuery = "plate")
        )
    }

    @Test
    fun `searches with the trimmed query`() = runTest {
        every { partRepository.searchPartsFlow("brick") } returns flowOf(listOf(brick))

        viewModel.onQueryChange("  brick ")
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.results).isEqualTo(listOf(brick))
        assertThat(viewModel.uiState.value.isSearching).isFalse()
    }

    @Test
    fun `stops searching with no results when nothing matches`() = runTest {
        every { partRepository.searchPartsFlow("zzz") } returns flowOf(emptyList())

        viewModel.onQueryChange("zzz")
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.results).isEmpty()
        assertThat(viewModel.uiState.value.isSearching).isFalse()
    }

    @Test
    fun `clearing the query returns to idle without searching for a blank query`() = runTest {
        every { partRepository.searchPartsFlow("brick") } returns flowOf(listOf(brick))
        viewModel.onQueryChange("brick")
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onQueryChange("")
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value).isEqualTo(SearchUiState())
        verify(exactly = 0) { partRepository.searchPartsFlow("") }
    }

    @Test
    fun `deletes a part through the delete use case`() = runTest {
        coEvery { deletePartUseCase("3001") } just Runs

        viewModel.deletePart("3001")
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify { deletePartUseCase("3001") }
        assertThat(viewModel.uiState.value.error).isNull()
    }

    @Test
    fun `shows an error when deleting a part fails`() = runTest {
        val failure = IllegalStateException("database is locked")
        coEvery { deletePartUseCase("3001") } throws failure

        viewModel.deletePart("3001")
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.error).isEqualTo(failure.toUserError())
    }

    @Test
    fun `clearError removes the error`() = runTest {
        coEvery { deletePartUseCase("3001") } throws IllegalStateException("database is locked")
        viewModel.deletePart("3001")
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.clearError()

        assertThat(viewModel.uiState.value.error).isNull()
    }
}

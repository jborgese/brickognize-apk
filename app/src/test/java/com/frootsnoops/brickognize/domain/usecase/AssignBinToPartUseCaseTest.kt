package com.frootsnoops.brickognize.domain.usecase

import com.frootsnoops.brickognize.data.repository.BinLocationRepository
import com.frootsnoops.brickognize.data.repository.PartRepository
import com.frootsnoops.brickognize.domain.model.Result
import com.google.common.truth.Truth.assertThat
import io.mockk.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.assertThrows

@DisplayName("AssignBinToPartUseCase Tests")
class AssignBinToPartUseCaseTest {

    private lateinit var useCase: AssignBinToPartUseCase
    private lateinit var partRepository: PartRepository
    private lateinit var binLocationRepository: BinLocationRepository

    @BeforeEach
    fun setup() {
        partRepository = mockk()
        binLocationRepository = mockk()
        useCase = AssignBinToPartUseCase(partRepository, binLocationRepository)
    }

    @AfterEach
    fun tearDown() {
        clearAllMocks()
    }

    @Test
    @DisplayName("Assigning existing bin to part succeeds")
    fun `assign existing bin to part succeeds`() = runTest {
        val partId = "part-123"
        val binId = 1L
        
        coEvery { partRepository.updatePartBinLocations(partId, listOf(binId), any()) } just Runs

        val result = useCase(partId = partId, binIds = listOf(binId))

        assertThat(result).isInstanceOf(Result.Success::class.java)
        coVerify { partRepository.updatePartBinLocations(partId, listOf(binId), any()) }
        coVerify(exactly = 0) { partRepository.updatePartBinLocationsWithNewBin(any(), any(), any(), any()) }
    }

    @Test
    @DisplayName("Assigning multiple bins to part succeeds")
    fun `assign multiple bins to part succeeds`() = runTest {
        val partId = "part-123"
        val binIds = listOf(1L, 2L, 2L)

        coEvery { partRepository.updatePartBinLocations(partId, listOf(1L, 2L), any()) } just Runs

        val result = useCase(partId = partId, binIds = binIds)

        assertThat(result).isInstanceOf(Result.Success::class.java)
        coVerify { partRepository.updatePartBinLocations(partId, listOf(1L, 2L), any()) }
    }

    @Test
    @DisplayName("Creating new bin and assigning to part succeeds")
    fun `create new bin and assign to part succeeds`() = runTest {
        val partId = "part-123"
        val newBinLabel = "A1"
        val newBinDescription = "Top shelf"
        
        coEvery { binLocationRepository.getAllBinLocations() } returns emptyList()
        coEvery {
            partRepository.updatePartBinLocationsWithNewBin(partId, emptyList(), newBinLabel, newBinDescription)
        } just Runs

        val result = useCase(
            partId = partId,
            binIds = emptyList(),
            newBinLabel = newBinLabel,
            newBinDescription = newBinDescription
        )

        assertThat(result).isInstanceOf(Result.Success::class.java)
        coVerify { partRepository.updatePartBinLocationsWithNewBin(partId, emptyList(), newBinLabel, newBinDescription) }
    }

    @Test
    @DisplayName("Creating new bin keeps the part's other bins")
    fun `create new bin keeps the part's other bins`() = runTest {
        coEvery { binLocationRepository.getAllBinLocations() } returns emptyList()
        coEvery { partRepository.updatePartBinLocationsWithNewBin("part-123", listOf(1L, 2L), "C3", null) } just Runs

        val result = useCase(partId = "part-123", binIds = listOf(1L, 1L, 2L), newBinLabel = "C3")

        assertThat(result).isInstanceOf(Result.Success::class.java)
        coVerify { partRepository.updatePartBinLocationsWithNewBin("part-123", listOf(1L, 2L), "C3", null) }
    }

    @Test
    @DisplayName("Clearing bin assignment succeeds")
    fun `clear bin assignment succeeds`() = runTest {
        val partId = "part-123"
        
        coEvery { partRepository.updatePartBinLocations(partId, emptyList(), any()) } just Runs

        val result = useCase(partId = partId, binIds = emptyList(), newBinLabel = null)

        assertThat(result).isInstanceOf(Result.Success::class.java)
        coVerify { partRepository.updatePartBinLocations(partId, emptyList(), any()) }
        coVerify(exactly = 0) { partRepository.updatePartBinLocationsWithNewBin(any(), any(), any(), any()) }
    }

    @Test
    @DisplayName("Repository exception returns error result")
    fun `repository exception returns error result`() = runTest {
        val partId = "part-123"
        val binId = 1L
        
        coEvery { 
            partRepository.updatePartBinLocations(partId, listOf(binId), any()) 
        } throws Exception("Database error")

        val result = useCase(partId = partId, binIds = listOf(binId))

        assertThat(result).isInstanceOf(Result.Error::class.java)
        val errorResult = result as Result.Error
        assertThat(errorResult.message).contains("Failed to assign bin to part")
    }

    @Test
    @DisplayName("Creating bin with empty label fails")
    fun `creating bin without label clears assignment`() = runTest {
        val partId = "part-123"
        
        coEvery { partRepository.updatePartBinLocations(partId, emptyList(), any()) } just Runs

        val result = useCase(partId = partId, binIds = emptyList(), newBinLabel = null)

        assertThat(result).isInstanceOf(Result.Success::class.java)
        coVerify { partRepository.updatePartBinLocations(partId, emptyList(), any()) }
    }

    @Test
    @DisplayName("Creating new bin without description succeeds")
    fun `create new bin without description succeeds`() = runTest {
        val partId = "part-123"
        val newBinLabel = "B2"
        
        coEvery { binLocationRepository.getAllBinLocations() } returns emptyList()
        coEvery { partRepository.updatePartBinLocationsWithNewBin(partId, emptyList(), newBinLabel, null) } just Runs

        val result = useCase(
            partId = partId,
            binIds = emptyList(),
            newBinLabel = newBinLabel,
            newBinDescription = null
        )

        assertThat(result).isInstanceOf(Result.Success::class.java)
        coVerify { partRepository.updatePartBinLocationsWithNewBin(partId, emptyList(), newBinLabel, null) }
    }

    @Test
    @DisplayName("Cancellation propagates instead of becoming an error result")
    fun `cancellation propagates instead of becoming an error result`() = runTest {
        coEvery { partRepository.updatePartBinLocations("part-123", listOf(1L), any()) } throws
            CancellationException("cancelled")

        assertThrows<CancellationException> { useCase(partId = "part-123", binIds = listOf(1L)) }
    }
}

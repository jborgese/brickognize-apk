package com.frootsnoops.brickognize.domain.usecase

import com.frootsnoops.brickognize.data.local.entity.PartEntity
import com.frootsnoops.brickognize.data.repository.BinLocationRepository
import com.frootsnoops.brickognize.data.repository.PartRepository
import com.frootsnoops.brickognize.domain.model.BinLocation
import com.frootsnoops.brickognize.domain.model.ImportSummary
import com.frootsnoops.brickognize.domain.model.InvalidBackupException
import com.frootsnoops.brickognize.domain.model.Result
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import java.io.File

class ImportBinLocationsUseCaseTest {
    
    private lateinit var repository: BinLocationRepository
    private lateinit var partRepository: PartRepository
    private lateinit var useCase: ImportBinLocationsUseCase
    
    @BeforeEach
    fun setup() {
        repository = mockk()
        partRepository = mockk()
        useCase = ImportBinLocationsUseCase(repository, partRepository)
    }
    
    @Test
    fun `import with valid JSON creates new bins`() = runTest {
        // Given
        val jsonString = """
            {
                "version": 1,
                "exportedAt": 1234567890,
                "binLocations": [
                    {
                        "label": "New Bin",
                        "description": "Test bin",
                        "createdAt": 1000
                    }
                ]
            }
        """.trimIndent()
        
        coEvery { repository.getAllBinLocations() } returns emptyList()
        coEvery { repository.createBinLocation(any(), any()) } returns 1L
        
        // When
        val result = useCase(jsonString)
        
        // Then
        assertTrue(result is Result.Success)
        val summary = (result as Result.Success).data
        assertEquals(1, summary.binsImported)
        coVerify { repository.createBinLocation("New Bin", "Test bin") }
    }
    
    @Test
    fun `import skips duplicate bins`() = runTest {
        // Given
        val jsonString = """
            {
                "version": 1,
                "exportedAt": 1234567890,
                "binLocations": [
                    {
                        "label": "Existing Bin",
                        "description": "Test",
                        "createdAt": 1000
                    }
                ]
            }
        """.trimIndent()
        
        val existingBin = BinLocation(1, "Existing Bin", "Old description", 500L)
        coEvery { repository.getAllBinLocations() } returns listOf(existingBin)
        
        // When
        val result = useCase(jsonString)
        
        // Then
        assertTrue(result is Result.Success)
        val summary = (result as Result.Success).data
        assertEquals(0, summary.binsImported) // 0 imported (skipped)
        coVerify(exactly = 0) { repository.createBinLocation(any(), any()) }
    }
    
    @Test
    fun `import with empty data returns error`() = runTest {
        // Given
        val jsonString = """
            {
                "version": 1,
                "exportedAt": 1234567890,
                "binLocations": []
            }
        """.trimIndent()
        
        // When
        val result = useCase(jsonString)
        
        // Then
        assertTrue((result as? Result.Error)?.exception is InvalidBackupException)
    }
    
    @Test
    fun `import with invalid JSON returns error`() = runTest {
        // Given
        val jsonString = "{ invalid json }"
        
        // When
        val result = useCase(jsonString)
        
        // Then
        assertTrue((result as? Result.Error)?.exception is InvalidBackupException)
    }

    @Test
    fun `import rethrows cancellation instead of returning an error`() = runTest {
        val jsonString = """{ "exportedAt": 1, "binLocations": [{ "label": "A1", "createdAt": 1000 }] }"""
        coEvery { repository.getAllBinLocations() } returns emptyList()
        coEvery { repository.createBinLocation(any(), any()) } throws CancellationException("cancelled")

        assertThrows<CancellationException> { useCase(jsonString) }
    }

    @Test
    fun `import returns an error when saving parts fails`() = runTest {
        coEvery { repository.getAllBinLocations() } returns emptyList()
        coEvery { repository.createBinLocation("A1", null) } returns 1L
        coEvery { partRepository.upsertParts(any()) } throws IllegalStateException("disk full")

        val result = useCase(backupJson())

        assertTrue((result as? Result.Error)?.exception is IllegalStateException)
    }

    @Test
    fun `import accepts the sample v2 backup with legacy binLabel fields`() = runTest {
        val sampleJson = File("sample_backup_v2.json").readText()
        coEvery { repository.getAllBinLocations() } returns emptyList()
        coEvery { repository.createBinLocation("A1", "Top shelf") } returns 1L
        coEvery { repository.createBinLocation("B2", null) } returns 2L
        coEvery { partRepository.upsertParts(any()) } just Runs
        coEvery { partRepository.updatePartBinLocations(any(), any(), any()) } just Runs

        val result = useCase(sampleJson)

        assertEquals(Result.Success(ImportSummary(binsImported = 2, partsImported = 3)), result)
        coVerify { partRepository.updatePartBinLocations("3001", listOf(1L), 5678L) }
        coVerify { partRepository.updatePartBinLocations("3023", listOf(1L), 6678L) }
        coVerify { partRepository.updatePartBinLocations("3002", emptyList(), 7678L) }
    }

    @Test
    fun `import accepts the backup the rejection cases start from`() = runTest {
        coEvery { repository.getAllBinLocations() } returns emptyList()
        coEvery { repository.createBinLocation("A1", null) } returns 1L
        coEvery { partRepository.upsertParts(any()) } just Runs
        coEvery { partRepository.updatePartBinLocations(any(), any(), any()) } just Runs

        val result = useCase(backupJson())

        assertEquals(Result.Success(ImportSummary(binsImported = 1, partsImported = 1)), result)
    }

    @Test
    fun `import keeps https image URLs and drops other schemes`() = runTest {
        val parts = listOf("https://img/1.png", "http://img/2.png", "file:///data/data/x/databases/brick.db")
            .mapIndexed { index, url ->
                """{ "id": "$index", "name": "Part", "type": "part", "imgUrl": "$url", "createdAt": 1, "updatedAt": 2 }"""
            }
        val savedParts = slot<List<PartEntity>>()
        coEvery { repository.getAllBinLocations() } returns emptyList()
        coEvery { repository.createBinLocation("A1", null) } returns 1L
        coEvery { partRepository.upsertParts(capture(savedParts)) } just Runs
        coEvery { partRepository.updatePartBinLocations(any(), any(), any()) } just Runs

        useCase(backupJson(part = parts.joinToString()))

        assertEquals(listOf("https://img/1.png", null, null), savedParts.captured.map { it.imgUrl })
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidBackups")
    fun `import rejects an invalid backup before writing anything`(case: String, json: String) = runTest {
        val result = useCase(json)

        assertTrue((result as? Result.Error)?.exception is InvalidBackupException, case)
        coVerify(exactly = 0) { repository.createBinLocation(any(), any()) }
        coVerify(exactly = 0) { partRepository.upsertParts(any()) }
    }

    companion object {
        private const val VALID_PART =
            """{ "id": "3001", "name": "Brick 2x4", "type": "part", "createdAt": 1, "updatedAt": 2 }"""

        private fun backupJson(binLabel: String = "\"A1\"", part: String = VALID_PART): String =
            """{ "exportedAt": 1, "binLocations": [{ "label": $binLabel, "createdAt": 1 }], "parts": [$part] }"""

        @JvmStatic
        fun invalidBackups(): List<Arguments> = listOf(
            Arguments.of("blank bin label", backupJson(binLabel = "\"  \"")),
            Arguments.of(
                "part missing its name",
                backupJson(part = """{ "id": "3001", "type": "part", "createdAt": 1, "updatedAt": 2 }""")
            ),
            Arguments.of("blank part id", backupJson(part = VALID_PART.replace("\"3001\"", "\"\""))),
            Arguments.of("blank part name", backupJson(part = VALID_PART.replace("\"Brick 2x4\"", "\" \""))),
            Arguments.of("blank part type", backupJson(part = VALID_PART.replace("\"part\"", "\"\"")))
        )
    }
}

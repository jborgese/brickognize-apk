package com.frootsnoops.brickognize.domain.usecase

import com.frootsnoops.brickognize.data.repository.PartRepository
import com.frootsnoops.brickognize.domain.model.BackupPart
import com.frootsnoops.brickognize.domain.model.BinLocationExport
import com.frootsnoops.brickognize.domain.model.ImportSummary
import com.frootsnoops.brickognize.domain.model.InvalidBackupException
import com.frootsnoops.brickognize.domain.model.Result
import io.mockk.coEvery
import io.mockk.coVerify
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
    
    private lateinit var partRepository: PartRepository
    private lateinit var useCase: ImportBinLocationsUseCase
    
    @BeforeEach
    fun setup() {
        partRepository = mockk()
        useCase = ImportBinLocationsUseCase(partRepository)
    }
    
    @Test
    fun `import passes the backup's bins to the repository`() = runTest {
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
        
        coEvery { partRepository.importBackup(any(), any()) } returns ImportSummary(binsImported = 1, partsImported = 0)
        
        // When
        val result = useCase(jsonString)
        
        // Then
        assertEquals(Result.Success(ImportSummary(binsImported = 1, partsImported = 0)), result)
        coVerify { partRepository.importBackup(listOf(BinLocationExport("New Bin", "Test bin", 1000)), emptyList()) }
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
        coEvery { partRepository.importBackup(any(), any()) } throws CancellationException("cancelled")

        assertThrows<CancellationException> { useCase(jsonString) }
    }

    @Test
    fun `import returns an error when saving fails`() = runTest {
        coEvery { partRepository.importBackup(any(), any()) } throws IllegalStateException("disk full")

        val result = useCase(backupJson())

        assertTrue((result as? Result.Error)?.exception is IllegalStateException)
    }

    @Test
    fun `import accepts the sample v2 backup with legacy binLabel fields`() = runTest {
        val sampleJson = File("sample_backup_v2.json").readText()
        coEvery { partRepository.importBackup(any(), any()) } returns ImportSummary(binsImported = 2, partsImported = 3)

        val result = useCase(sampleJson)

        assertTrue(result is Result.Success)
        coVerify {
            partRepository.importBackup(
                listOf(BinLocationExport("A1", "Top shelf", 1111), BinLocationExport("B2", null, 2222)),
                listOf(
                    BackupPart("3001", "Brick 2x4", "part", "Bricks", "https://img/3001.png", listOf("A1"), 1234, 5678),
                    BackupPart("3023", "Plate 1x2", "part", "Plates", "https://img/3023.png", listOf("A1"), 2234, 6678),
                    BackupPart("3002", "Brick 2x3", "part", "Bricks", null, emptyList(), 3234, 7678)
                )
            )
        }
    }

    @Test
    fun `import accepts the backup the rejection cases start from`() = runTest {
        coEvery { partRepository.importBackup(any(), any()) } returns ImportSummary(binsImported = 1, partsImported = 1)

        val result = useCase(backupJson())

        assertEquals(Result.Success(ImportSummary(binsImported = 1, partsImported = 1)), result)
    }

    @Test
    fun `import keeps https image URLs and drops other schemes`() = runTest {
        val parts = listOf("https://img/1.png", "http://img/2.png", "file:///data/data/x/databases/brick.db")
            .mapIndexed { index, url ->
                """{ "id": "$index", "name": "Part", "type": "part", "imgUrl": "$url", "createdAt": 1, "updatedAt": 2 }"""
            }
        val savedParts = slot<List<BackupPart>>()
        coEvery { partRepository.importBackup(any(), capture(savedParts)) } returns ImportSummary(binsImported = 1, partsImported = 3)

        useCase(backupJson(part = parts.joinToString()))

        assertEquals(listOf("https://img/1.png", null, null), savedParts.captured.map { it.imgUrl })
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidBackups")
    fun `import rejects an invalid backup before writing anything`(case: String, json: String) = runTest {
        val result = useCase(json)

        assertTrue((result as? Result.Error)?.exception is InvalidBackupException, case)
        coVerify(exactly = 0) { partRepository.importBackup(any(), any()) }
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

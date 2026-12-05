package com.frootsnoops.brickognize.domain.usecase

import android.database.sqlite.SQLiteFullException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.frootsnoops.brickognize.data.local.BrickDatabase
import com.frootsnoops.brickognize.data.local.dao.PartDao
import com.frootsnoops.brickognize.data.local.entity.BinLocationEntity
import com.frootsnoops.brickognize.data.local.entity.PartEntity
import com.frootsnoops.brickognize.data.local.entity.ScanCandidateEntity
import com.frootsnoops.brickognize.data.local.entity.ScanEntity
import com.frootsnoops.brickognize.data.repository.PartRepository
import com.frootsnoops.brickognize.domain.model.ImportSummary
import com.frootsnoops.brickognize.domain.model.Result
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ImportBinLocationsUseCaseIntegrationTest {

    private lateinit var database: BrickDatabase
    private lateinit var importBinLocations: ImportBinLocationsUseCase

    private val backupJson = """
        {
          "exportedAt": 1700000000000,
          "binLocations": [{ "label": "A1", "createdAt": 1000 }],
          "parts": [{
            "id": "3001",
            "name": "Brick 2 x 4",
            "type": "part",
            "category": "Bricks",
            "binLabels": ["A1"],
            "createdAt": 1000,
            "updatedAt": 2000
          }]
        }
    """.trimIndent()

    @Before
    fun setup() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            BrickDatabase::class.java
        ).allowMainThreadQueries().build()

        importBinLocations = ImportBinLocationsUseCase(
            PartRepository(database, database.partDao(), database.binLocationDao())
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun import_partAlreadyInScanHistory_keepsScanCandidates() = runTest {
        database.partDao().insertPartIfAbsent(PartEntity(id = "3001", name = "Brick 2x4", type = "part"))
        val scanId = database.scanDao().insertScanWithCandidates(
            ScanEntity(topItemId = "3001"),
            listOf(ScanCandidateEntity(scanId = 0, itemId = "3001", rank = 0, score = 0.95))
        )

        val result = importBinLocations(backupJson)

        assertThat(result).isInstanceOf(Result.Success::class.java)
        assertThat(database.scanDao().getScanWithCandidates(scanId)?.candidates)
            .containsExactly(ScanCandidateEntity(scanId = scanId, itemId = "3001", rank = 0, score = 0.95))
    }

    @Test
    fun import_existingPart_updatesItFromBackup() = runTest {
        database.partDao().insertPartIfAbsent(PartEntity(id = "3001", name = "Brick 2x4", type = "part"))

        importBinLocations(backupJson)

        val part = database.partDao().getPartById("3001")
        assertThat(part?.name).isEqualTo("Brick 2 x 4")
        assertThat(part?.category).isEqualTo("Bricks")
        assertThat(database.partDao().getBinLocationsForPart("3001").map { it.label }).containsExactly("A1")
    }

    @Test
    fun import_binLabelExistsInOtherCase_assignsPartToExistingBin() = runTest {
        val existingBinId = database.binLocationDao().insertBinLocation(BinLocationEntity(label = "a1"))

        val result = importBinLocations(backupJson)

        assertThat(result).isEqualTo(Result.Success(ImportSummary(binsImported = 0, partsImported = 1)))
        assertThat(database.partDao().getBinLocationsForPart("3001").map { it.id }).containsExactly(existingBinId)
    }

    @Test
    fun import_assignmentWriteFails_leavesDatabaseUnchanged() = runTest {
        val failingPartDao = object : PartDao by database.partDao() {
            override suspend fun replacePartBinAssignments(id: String, binLocationIds: List<Long>, updatedAt: Long) {
                throw SQLiteFullException("disk full")
            }
        }
        val importWithFailingDao = ImportBinLocationsUseCase(
            PartRepository(database, failingPartDao, database.binLocationDao())
        )

        val result = importWithFailingDao(backupJson)

        assertThat(result).isInstanceOf(Result.Error::class.java)
        assertThat(database.binLocationDao().getAllBinLocations()).isEmpty()
        assertThat(database.partDao().getAllParts()).isEmpty()
    }
}

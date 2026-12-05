package com.frootsnoops.brickognize.data.repository

import android.database.sqlite.SQLiteFullException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.frootsnoops.brickognize.data.local.BrickDatabase
import com.frootsnoops.brickognize.data.local.dao.ScanDao
import com.frootsnoops.brickognize.data.local.entity.ScanCandidateEntity
import com.frootsnoops.brickognize.data.local.entity.ScanEntity
import com.frootsnoops.brickognize.data.remote.api.BrickognizeApi
import com.frootsnoops.brickognize.data.remote.dto.LegacyCandidateItemDto
import com.frootsnoops.brickognize.data.remote.dto.LegacySearchResultsDto
import com.frootsnoops.brickognize.domain.model.RecognitionType
import com.frootsnoops.brickognize.domain.model.Result
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class BrickognizeRepositoryIntegrationTest {

    private lateinit var database: BrickDatabase

    private val imageFile = File("scan.jpg")

    private val api = mockk<BrickognizeApi> {
        coEvery { predictPart(any()) } returns LegacySearchResultsDto(
            listingId = "listing-1",
            items = listOf(
                LegacyCandidateItemDto(
                    id = "3001",
                    name = "Brick 2 x 4",
                    imgUrl = "https://img/3001.png",
                    type = "part",
                    score = 0.95
                )
            )
        )
    }

    @Before
    fun setup() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            BrickDatabase::class.java
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun recognizeImage_apiReturnsItems_savesPartsAndScan() = runTest {
        val repository = BrickognizeRepository(database, api, database.scanDao(), database.partDao(), database.binLocationDao())

        val result = repository.recognizeImage(imageFile, RecognitionType.PARTS)

        assertThat(result).isInstanceOf(Result.Success::class.java)
        assertThat(database.partDao().getAllParts().map { it.id }).containsExactly("3001")
        assertThat(database.scanDao().getScanCount()).isEqualTo(1)
    }

    @Test
    fun recognizeImage_scanWriteFails_leavesDatabaseUnchanged() = runTest {
        val failingScanDao = object : ScanDao by database.scanDao() {
            override suspend fun insertScanWithCandidates(scan: ScanEntity, candidates: List<ScanCandidateEntity>): Long {
                throw SQLiteFullException("disk full")
            }
        }
        val repository = BrickognizeRepository(database, api, failingScanDao, database.partDao(), database.binLocationDao())

        val result = repository.recognizeImage(imageFile, RecognitionType.PARTS)

        assertThat(result).isInstanceOf(Result.Error::class.java)
        assertThat(database.partDao().getAllParts()).isEmpty()
        assertThat(database.scanDao().getScanCount()).isEqualTo(0)
    }
}

package com.frootsnoops.brickognize.domain.usecase

import android.database.sqlite.SQLiteFullException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.frootsnoops.brickognize.data.local.BrickDatabase
import com.frootsnoops.brickognize.data.local.dao.PartDao
import com.frootsnoops.brickognize.data.local.entity.BinLocationEntity
import com.frootsnoops.brickognize.data.local.entity.PartEntity
import com.frootsnoops.brickognize.data.repository.BinLocationRepository
import com.frootsnoops.brickognize.data.repository.PartRepository
import com.frootsnoops.brickognize.domain.model.Result
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AssignBinToPartUseCaseIntegrationTest {

    private lateinit var database: BrickDatabase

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
    fun assign_newBinLabel_assignsPartToExistingAndNewBins() = runTest {
        database.partDao().insertPartIfAbsent(PartEntity(id = "3001", name = "Brick 2 x 4", type = "part"))
        val existingBinId = database.binLocationDao().insertBinLocation(BinLocationEntity(label = "A1"))

        val result = assignBinToPart(database.partDao())(partId = "3001", binIds = listOf(existingBinId), newBinLabel = "B2")

        assertThat(result).isEqualTo(Result.Success(Unit))
        assertThat(database.partDao().getBinLocationsForPart("3001").map { it.label }).containsExactly("A1", "B2")
    }

    @Test
    fun assign_assignmentWriteFails_leavesNoNewBin() = runTest {
        database.partDao().insertPartIfAbsent(PartEntity(id = "3001", name = "Brick 2 x 4", type = "part"))
        val failingPartDao = object : PartDao by database.partDao() {
            override suspend fun replacePartBinAssignments(id: String, binLocationIds: List<Long>, updatedAt: Long) {
                throw SQLiteFullException("disk full")
            }
        }

        val result = assignBinToPart(failingPartDao)(partId = "3001", newBinLabel = "B2")

        assertThat(result).isInstanceOf(Result.Error::class.java)
        assertThat(database.binLocationDao().getAllBinLocations()).isEmpty()
    }

    private fun assignBinToPart(partDao: PartDao) = AssignBinToPartUseCase(
        PartRepository(database, partDao, database.binLocationDao()),
        BinLocationRepository(database.binLocationDao())
    )
}

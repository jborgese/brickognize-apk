package com.frootsnoops.brickognize.data.repository

import androidx.room.withTransaction
import com.frootsnoops.brickognize.data.local.BrickDatabase
import com.frootsnoops.brickognize.data.local.dao.BinLocationDao
import com.frootsnoops.brickognize.data.local.dao.PartDao
import com.frootsnoops.brickognize.data.local.entity.BinLocationEntity
import com.frootsnoops.brickognize.data.local.entity.PartEntity
import com.frootsnoops.brickognize.domain.model.BackupPart
import com.frootsnoops.brickognize.domain.model.BinLocation
import com.frootsnoops.brickognize.domain.model.BinLocationExport
import com.frootsnoops.brickognize.domain.model.BrickItem
import com.frootsnoops.brickognize.domain.model.ImportSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PartRepository @Inject constructor(
    private val database: BrickDatabase,
    private val partDao: PartDao,
    private val binLocationDao: BinLocationDao
) {
    suspend fun getPartById(id: String): BrickItem? {
        val part = partDao.getPartById(id) ?: return null
        val binLocations = partDao.getBinLocationsForPart(id).map { it.toDomainModel() }
        return part.toDomainModel(binLocations)
    }
    
    fun getPartByIdFlow(id: String): Flow<BrickItem?> {
        return partDao.getPartByIdFlow(id).combine(partDao.getBinLocationsForPartFlow(id)) { part, bins ->
            part?.toDomainModel(bins.map { it.toDomainModel() })
        }
    }
    
    fun getPartsByBinLocationFlow(binLocationId: Long): Flow<List<BrickItem>> =
        partDao.getPartsByBinLocationFlow(binLocationId).withBinLocations()

    fun searchPartsFlow(query: String): Flow<List<BrickItem>> =
        partDao.searchPartsFlow(query).withBinLocations()
    
    suspend fun getPartsByBinLocation(binLocationId: Long): List<BrickItem> {
        val parts = partDao.getPartsByBinLocation(binLocationId)
        if (parts.isEmpty()) {
            return emptyList()
        }
        val binEntitiesById = binLocationDao.getAllBinLocations().associateBy { it.id }
        val binIdsByPart = partDao.getAllPartBinAssignments()
            .groupBy { it.partId }
            .mapValues { (_, refs) -> refs.map { it.binLocationId }.distinct() }

        return parts.map { part ->
            val partBinLocations = binIdsByPart[part.id]
                .orEmpty()
                .mapNotNull { binId -> binEntitiesById[binId]?.toDomainModel() }
                .sortedBy { it.label.uppercase() }
            part.toDomainModel(partBinLocations)
        }
    }
    
    suspend fun upsertPart(part: PartEntity) {
        partDao.upsertPart(part)
    }
    
    suspend fun upsertParts(parts: List<PartEntity>) {
        partDao.upsertParts(parts)
    }
    
    suspend fun updatePartBinLocation(partId: String, binLocationId: Long?) {
        updatePartBinLocations(partId, listOfNotNull(binLocationId))
    }

    suspend fun updatePartBinLocations(
        partId: String,
        binLocationIds: List<Long>,
        updatedAt: Long = System.currentTimeMillis()
    ) {
        partDao.replacePartBinAssignments(
            id = partId,
            binLocationIds = binLocationIds,
            updatedAt = updatedAt
        )
    }

    suspend fun updatePartBinLocationsWithNewBin(
        partId: String,
        binLocationIds: List<Long>,
        newBinLabel: String,
        newBinDescription: String?
    ) {
        database.withTransaction {
            val newBinId = binLocationDao.insertBinLocation(
                BinLocationEntity(label = newBinLabel, description = newBinDescription)
            )
            updatePartBinLocations(partId, binLocationIds + newBinId)
        }
    }

    suspend fun deletePart(partId: String) {
        partDao.deletePart(partId)
    }

    suspend fun importBackup(bins: List<BinLocationExport>, parts: List<BackupPart>): ImportSummary =
        database.withTransaction {
            val existingBinIds = binLocationDao.getAllBinLocations().associate { it.label.lowercase() to it.id }
            val createdBinIds = bins
                .distinctBy { it.label.lowercase() }
                .filterNot { it.label.lowercase() in existingBinIds }
                .associate { bin ->
                    bin.label.lowercase() to binLocationDao.insertBinLocation(
                        BinLocationEntity(label = bin.label, description = bin.description)
                    )
                }
            val binIdsByLabel = existingBinIds + createdBinIds
            val partsWithBinIds = parts.map { part ->
                part to part.binLabels.mapNotNull { binIdsByLabel[it.lowercase()] }.distinct()
            }
            partDao.upsertParts(partsWithBinIds.map { (part, binIds) -> part.toEntity(binIds.firstOrNull()) })
            partsWithBinIds.forEach { (part, binIds) ->
                partDao.replacePartBinAssignments(part.id, binIds, part.updatedAt)
            }
            ImportSummary(binsImported = createdBinIds.size, partsImported = parts.size)
        }

    // For export: fetch all part entities as-is
    suspend fun getAllPartEntities(): List<PartEntity> {
        return partDao.getAllParts()
    }

    // For export: map part IDs to all assigned bin IDs
    suspend fun getAllPartBinIds(): Map<String, List<Long>> {
        return partDao.getAllPartBinAssignments()
            .groupBy { it.partId }
            .mapValues { (_, refs) -> refs.map { it.binLocationId }.distinct() }
    }
    
    private fun Flow<List<PartEntity>>.withBinLocations(): Flow<List<BrickItem>> = combine(
        this,
        partDao.getAllPartBinAssignmentsFlow(),
        binLocationDao.getAllBinLocationsFlow()
    ) { parts, assignments, bins ->
        val binEntitiesById = bins.associateBy { it.id }
        val binIdsByPart = assignments
            .groupBy { it.partId }
            .mapValues { (_, refs) -> refs.map { it.binLocationId }.distinct() }
        parts.map { part ->
            val partBinLocations = binIdsByPart[part.id]
                .orEmpty()
                .mapNotNull { binId -> binEntitiesById[binId]?.toDomainModel() }
                .sortedBy { it.label.uppercase() }
            part.toDomainModel(partBinLocations)
        }
    }

    private fun PartEntity.toDomainModel(binLocations: List<BinLocation> = emptyList()) = BrickItem(
        id = id,
        name = name,
        type = type,
        category = category,
        imgUrl = imgUrl,
        score = null, // Score is per-scan, not stored on the part itself
        binLocation = binLocations.firstOrNull(),
        binLocations = binLocations
    )
    
    private fun BackupPart.toEntity(primaryBinId: Long?) = PartEntity(
        id = id,
        name = name,
        type = type,
        category = category,
        imgUrl = imgUrl,
        binLocationId = primaryBinId,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun BinLocationEntity.toDomainModel() = BinLocation(
        id = id,
        label = label,
        description = description,
        createdAt = createdAt
    )
}

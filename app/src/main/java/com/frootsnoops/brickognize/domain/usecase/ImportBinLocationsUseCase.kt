package com.frootsnoops.brickognize.domain.usecase

import com.frootsnoops.brickognize.data.repository.BinLocationRepository
import com.frootsnoops.brickognize.data.repository.PartRepository
import com.frootsnoops.brickognize.data.local.entity.PartEntity
import com.frootsnoops.brickognize.domain.model.BinLocationsBackup
import com.frootsnoops.brickognize.domain.model.ImportSummary
import com.frootsnoops.brickognize.domain.model.InvalidBackupException
import com.frootsnoops.brickognize.domain.model.Result
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import timber.log.Timber
import javax.inject.Inject

/**
 * Use case for importing bin locations from JSON format
 */
class ImportBinLocationsUseCase @Inject constructor(
    private val repository: BinLocationRepository,
    private val partRepository: PartRepository
) {
    private val json = Json { 
        prettyPrint = true
        ignoreUnknownKeys = true
    }
    
    suspend operator fun invoke(jsonString: String, mergeWithExisting: Boolean = true): Result<ImportSummary> {
        return try {
            val backup = decodeBackup(jsonString)
            
            Timber.i("Importing ${backup.binLocations.size} bin locations (version ${backup.version}, merge=$mergeWithExisting)")
            
            // If not merging, we could optionally clear existing bins first
            // For now, we'll always merge to avoid data loss
            
            var importedCount = 0
            val existingBins = repository.getAllBinLocations()
            val labelToBinId = existingBins.associate { it.label.lowercase() to it.id }.toMutableMap()
            
            backup.binLocations.forEach { exportedBin ->
                // Check if bin with same label already exists
                val existingId = labelToBinId[exportedBin.label.lowercase()]
                
                if (existingId == null) {
                    // Create new bin location
                    val newId = repository.createBinLocation(
                        label = exportedBin.label,
                        description = exportedBin.description
                    )
                    labelToBinId[exportedBin.label.lowercase()] = newId
                    importedCount++
                    Timber.d("Imported bin: ${exportedBin.label}")
                } else {
                    Timber.d("Skipped duplicate bin: ${exportedBin.label}")
                }
            }
            
            // Import parts if present (version 2 and above)
            val parts = backup.parts.orEmpty()
            var partsImported = 0
            if (parts.isNotEmpty()) {
                Timber.i("Importing ${parts.size} parts with assignments")
                val droppedImgUrls = parts.count { it.imgUrl != null && !it.imgUrl.isHttpsUrl() }
                if (droppedImgUrls > 0) Timber.w("Dropped $droppedImgUrls non-https image URLs from the backup")
                val assignmentsByPartId = mutableMapOf<String, List<Long>>()
                val entities = parts.map { pe ->
                    val partBinLabels = pe.binLabels
                        ?.takeIf { it.isNotEmpty() }
                        ?: pe.binLabel?.let { listOf(it) }
                        ?: emptyList()
                    val partBinIds = partBinLabels
                        .mapNotNull { labelToBinId[it.lowercase()] }
                        .distinct()
                    assignmentsByPartId[pe.id] = partBinIds
                    PartEntity(
                        id = pe.id,
                        name = pe.name,
                        type = pe.type,
                        category = pe.category,
                        imgUrl = pe.imgUrl?.takeIf { it.isHttpsUrl() },
                        binLocationId = partBinIds.firstOrNull(),
                        createdAt = pe.createdAt,
                        updatedAt = pe.updatedAt
                    )
                }
                try {
                    partRepository.upsertParts(entities)
                    entities.forEach { entity ->
                        val binIds = assignmentsByPartId[entity.id].orEmpty()
                        partRepository.updatePartBinLocations(
                            partId = entity.id,
                            binLocationIds = binIds,
                            updatedAt = entity.updatedAt
                        )
                    }
                    partsImported = entities.size
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.e(e, "Failed to upsert parts during import")
                }
            }

            Timber.i("Successfully imported $importedCount bin locations and $partsImported parts")
            Result.Success(ImportSummary(binsImported = importedCount, partsImported = partsImported))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.e(e, "Failed to import bin locations")
            Result.Error(e, "Failed to import bin locations")
        }
    }

    private fun decodeBackup(jsonString: String): BinLocationsBackup {
        val backup = try {
            json.decodeFromString<BinLocationsBackup>(jsonString)
        } catch (e: SerializationException) {
            throw InvalidBackupException("Backup is not valid JSON or is missing a required field", e)
        }
        backup.firstProblem()?.let { throw InvalidBackupException(it) }
        return backup
    }
}

private fun BinLocationsBackup.firstProblem(): String? {
    val backupParts = parts.orEmpty()
    return when {
        binLocations.isEmpty() ->
            "Backup has no bin locations"
        binLocations.any { it.label.isBlank() } ->
            "Backup has a blank bin label"
        backupParts.any { it.id.isBlank() || it.name.isBlank() || it.type.isBlank() } ->
            "Backup has a part with a blank id, name, or type"
        else -> null
    }
}

private fun String.isHttpsUrl(): Boolean = startsWith("https://", ignoreCase = true)

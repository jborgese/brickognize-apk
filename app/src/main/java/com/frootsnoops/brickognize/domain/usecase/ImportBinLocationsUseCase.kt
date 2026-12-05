package com.frootsnoops.brickognize.domain.usecase

import com.frootsnoops.brickognize.data.repository.PartRepository
import com.frootsnoops.brickognize.domain.model.BackupPart
import com.frootsnoops.brickognize.domain.model.BinLocationsBackup
import com.frootsnoops.brickognize.domain.model.ImportSummary
import com.frootsnoops.brickognize.domain.model.InvalidBackupException
import com.frootsnoops.brickognize.domain.model.PartExport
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
    private val partRepository: PartRepository
) {
    private val json = Json { 
        prettyPrint = true
        ignoreUnknownKeys = true
    }
    
    suspend operator fun invoke(jsonString: String): Result<ImportSummary> {
        return try {
            val backup = decodeBackup(jsonString)
            
            Timber.i("Importing ${backup.binLocations.size} bin locations (version ${backup.version})")
            
            val parts = backup.parts.orEmpty()
            val droppedImgUrls = parts.count { it.imgUrl != null && !it.imgUrl.isHttpsUrl() }
            if (droppedImgUrls > 0) Timber.w("Dropped $droppedImgUrls non-https image URLs from the backup")
            val summary = partRepository.importBackup(backup.binLocations, parts.map { it.toBackupPart() })

            Timber.i("Successfully imported ${summary.binsImported} bin locations and ${summary.partsImported} parts")
            Result.Success(summary)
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

private fun PartExport.toBackupPart() = BackupPart(
    id = id,
    name = name,
    type = type,
    category = category,
    imgUrl = imgUrl?.takeIf { it.isHttpsUrl() },
    binLabels = binLabels?.takeIf { it.isNotEmpty() } ?: listOfNotNull(binLabel),
    createdAt = createdAt,
    updatedAt = updatedAt
)

private fun String.isHttpsUrl(): Boolean = startsWith("https://", ignoreCase = true)

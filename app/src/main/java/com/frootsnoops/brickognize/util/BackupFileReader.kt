package com.frootsnoops.brickognize.util

import android.content.Context
import android.net.Uri
import com.frootsnoops.brickognize.domain.model.InvalidBackupException
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.Source
import okio.buffer
import okio.source
import java.io.InputStream
import javax.inject.Inject

class BackupFileReader @Inject constructor(
    @ApplicationContext private val context: Context
) {

    suspend fun readBinLocationsBackup(uri: Uri): String = withContext(Dispatchers.IO) {
        openBackup(uri).source().use { readBackupText(it) }
    }

    private fun openBackup(uri: Uri): InputStream =
        try {
            context.contentResolver.openInputStream(uri)
        } catch (e: Exception) {
            throw InvalidBackupException("Unable to open the backup file", e)
        } ?: throw InvalidBackupException("Unable to open the backup file")

    companion object {
        internal const val MAX_BACKUP_BYTES = 10L * 1024 * 1024

        internal fun readBackupText(source: Source): String {
            val buffered = source.buffer()
            if (buffered.request(MAX_BACKUP_BYTES + 1)) {
                throw InvalidBackupException("Backup is larger than $MAX_BACKUP_BYTES bytes")
            }
            return buffered.readUtf8()
        }
    }
}

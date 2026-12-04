package com.frootsnoops.brickognize.util

import com.frootsnoops.brickognize.domain.model.InvalidBackupException
import com.google.common.truth.Truth.assertThat
import okio.Buffer
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

@DisplayName("BackupFileReader Tests")
class BackupFileReaderTest {

    @Test
    fun `reads a backup exactly at the size limit`() {
        val limit = BackupFileReader.MAX_BACKUP_BYTES.toInt()

        val text = BackupFileReader.readBackupText(Buffer().write(ByteArray(limit) { ' '.code.toByte() }))

        assertThat(text).hasLength(limit)
    }

    @Test
    fun `rejects a backup one byte over the size limit`() {
        val overLimit = Buffer().write(ByteArray(BackupFileReader.MAX_BACKUP_BYTES.toInt() + 1))

        assertThrows(InvalidBackupException::class.java) { BackupFileReader.readBackupText(overLimit) }
    }
}

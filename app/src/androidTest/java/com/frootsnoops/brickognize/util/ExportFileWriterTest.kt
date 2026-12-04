package com.frootsnoops.brickognize.util

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ExportFileWriterTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    @After
    fun tearDown() {
        File(context.cacheDir, "exports").deleteRecursively()
    }

    @Test
    fun writeBinLocationsExport_returnsFileProviderUriThatReadsBackTheJson() = runTest {
        val json = """{"binLocations":[{"label":"A1","createdAt":1000}]}"""

        val uri = ExportFileWriter(context).writeBinLocationsExport(json)

        assertThat(uri.authority).isEqualTo("${context.packageName}.fileprovider")
        val contents = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        assertThat(contents).isEqualTo(json)
    }
}

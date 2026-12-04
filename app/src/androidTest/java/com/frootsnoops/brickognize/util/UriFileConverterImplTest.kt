package com.frootsnoops.brickognize.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.frootsnoops.brickognize.domain.model.InvalidImageException
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import kotlin.random.Random

/**
 * Runs the real decode / EXIF / scale / JPEG-encode pipeline on a device.
 */
@RunWith(AndroidJUnit4::class)
class UriFileConverterImplTest {

    private lateinit var context: Context
    private lateinit var converter: UriFileConverterImpl
    private lateinit var inputDir: File
    private val outputs = mutableListOf<File>()

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        converter = UriFileConverterImpl(context)
        inputDir = File(context.cacheDir, "converter_test_inputs").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        inputDir.deleteRecursively()
        outputs.forEach { it.delete() }
    }

    @Test
    fun largeJpegWithRotate90IsDownscaledAndUpright() {
        // Red top-left quadrant, blue elsewhere, stored sideways with EXIF orientation 6.
        val source = solidBitmap(4000, 3000, Color.BLUE).also { bmp ->
            Canvas(bmp).drawRect(0f, 0f, 2000f, 1500f, Paint().apply { color = Color.RED })
        }
        val input = writeBitmap(source, "rotated.jpg", Bitmap.CompressFormat.JPEG, 95)
        ExifInterface(input.absolutePath).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }

        val output = convert(input)
        val result = BitmapFactory.decodeFile(output.absolutePath)

        assertThat(result.width).isEqualTo(1200)
        assertThat(result.height).isEqualTo(1600)
        // Rotating 90° clockwise moves the stored top-left quadrant to the upright top-right.
        assertIsRed(result.getPixel(900, 400))
        assertIsBlue(result.getPixel(300, 400))
        assertIsBlue(result.getPixel(900, 1200))
        assertIsJpeg(output)
        assertThat(
            ExifInterface(output.absolutePath)
                .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_UNDEFINED)
        ).isAnyOf(ExifInterface.ORIENTATION_UNDEFINED, ExifInterface.ORIENTATION_NORMAL)
        assertThat(output.length()).isLessThan(1_000_000L)
        assertThat(output.length()).isLessThan(input.length())
        result.recycle()
    }

    @Test
    fun smallJpegIsNotUpscaled() {
        val input = writeBitmap(solidBitmap(1024, 768, Color.GREEN), "small.jpg", Bitmap.CompressFormat.JPEG, 95)

        val output = convert(input)
        val bounds = decodeBounds(output)

        assertThat(bounds.outWidth).isEqualTo(1024)
        assertThat(bounds.outHeight).isEqualTo(768)
        assertIsJpeg(output)
    }

    @Test
    fun transparentPngBecomesJpegOnWhite() {
        val source = Bitmap.createBitmap(2000, 1000, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.TRANSPARENT)
            Canvas(this).drawRect(0f, 0f, 1000f, 1000f, Paint().apply { color = Color.GREEN })
        }
        val input = writeBitmap(source, "alpha.png", Bitmap.CompressFormat.PNG, 100)

        val output = convert(input)
        val result = BitmapFactory.decodeFile(output.absolutePath)

        assertIsJpeg(output)
        assertThat(result.width).isEqualTo(1600)
        assertThat(result.height).isEqualTo(800)
        val transparentArea = result.getPixel(1200, 400)
        assertThat(Color.red(transparentArea)).isAtLeast(240)
        assertThat(Color.green(transparentArea)).isAtLeast(240)
        assertThat(Color.blue(transparentArea)).isAtLeast(240)
        val opaqueArea = result.getPixel(400, 400)
        assertThat(Color.green(opaqueArea)).isAtLeast(200)
        assertThat(Color.red(opaqueArea)).isAtMost(60)
        result.recycle()
    }

    @Test
    fun corruptFileThrowsInvalidImageAndLeavesNoTempFile() {
        val input = File(inputDir, "corrupt.jpg").apply { writeBytes(Random(42).nextBytes(64 * 1024)) }
        val before = tempScanFiles()

        assertThrows(InvalidImageException::class.java) { convert(input) }

        assertThat(tempScanFiles()).isEqualTo(before)
    }

    private fun convert(input: File): File =
        runBlocking { converter.uriToFile(Uri.fromFile(input)) }.also { outputs += it }

    private fun tempScanFiles(): Set<String> =
        context.cacheDir.listFiles { f -> f.name.startsWith("temp_scan_") }?.map { it.name }?.toSet().orEmpty()

    private fun solidBitmap(width: Int, height: Int, color: Int): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }

    private fun writeBitmap(bitmap: Bitmap, name: String, format: Bitmap.CompressFormat, quality: Int): File {
        val file = File(inputDir, name)
        FileOutputStream(file).use { check(bitmap.compress(format, quality, it)) }
        bitmap.recycle()
        return file
    }

    private fun decodeBounds(file: File): BitmapFactory.Options =
        BitmapFactory.Options().apply {
            inJustDecodeBounds = true
            BitmapFactory.decodeFile(file.absolutePath, this)
        }

    private fun assertIsJpeg(file: File) {
        val header = file.inputStream().use { it.readNBytesCompat(2) }
        assertThat(header).isEqualTo(byteArrayOf(0xFF.toByte(), 0xD8.toByte()))
    }

    private fun java.io.InputStream.readNBytesCompat(n: Int): ByteArray {
        val buffer = ByteArray(n)
        var read = 0
        while (read < n) {
            val r = read(buffer, read, n - read)
            if (r < 0) break
            read += r
        }
        return buffer.copyOf(read)
    }

    private fun assertIsRed(pixel: Int) {
        assertThat(Color.red(pixel)).isAtLeast(200)
        assertThat(Color.blue(pixel)).isAtMost(60)
    }

    private fun assertIsBlue(pixel: Int) {
        assertThat(Color.blue(pixel)).isAtLeast(200)
        assertThat(Color.red(pixel)).isAtMost(60)
    }
}

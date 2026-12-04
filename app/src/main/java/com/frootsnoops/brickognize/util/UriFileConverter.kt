package com.frootsnoops.brickognize.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import com.frootsnoops.brickognize.domain.model.InvalidImageException
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

interface UriFileConverter {
    /**
     * Turns an image URI into an upload-ready JPEG in the cache directory: upright,
     * longest side at most [ImageScaling.MAX_UPLOAD_SIDE], quality [ImageScaling.UPLOAD_JPEG_QUALITY].
     *
     * @throws com.frootsnoops.brickognize.domain.model.InvalidImageException if the image can't be decoded.
     */
    suspend fun uriToFile(uri: Uri): File
}

@Singleton
class UriFileConverterImpl @Inject constructor(
    @ApplicationContext private val context: Context
) : UriFileConverter {

    override suspend fun uriToFile(uri: Uri): File = withContext(Dispatchers.IO) {
        val orientation = readExifOrientation(uri)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        openStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw InvalidImageException("Unable to read image bounds (type=${bounds.outMimeType})")
        }

        val outFile = File.createTempFile("temp_scan_", ".jpg", context.cacheDir)
        var decoded: Bitmap? = null
        var output: Bitmap? = null
        try {
            val sampleSize = ImageScaling.calculateInSampleSize(bounds.outWidth, bounds.outHeight)
            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
            }
            val source = openStream(uri).use { BitmapFactory.decodeStream(it, null, decodeOptions) }
                ?: throw InvalidImageException("Unable to decode image (type=${bounds.outMimeType})")
            decoded = source

            val prepared = transformForUpload(source, orientation)
            output = prepared
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                // Ultra HDR photos carry a gainmap that compress() would re-embed.
                prepared.gainmap = null
            }

            val compressed = FileOutputStream(outFile).use { out ->
                prepared.compress(Bitmap.CompressFormat.JPEG, ImageScaling.UPLOAD_JPEG_QUALITY, out)
            }
            if (!compressed) throw InvalidImageException("JPEG encoding failed")

            Timber.i(
                "Prepared upload image: source ${bounds.outWidth}x${bounds.outHeight}, ${sourceByteCount(uri)} bytes " +
                    "(${bounds.outMimeType}, orientation=$orientation, sample=$sampleSize) -> " +
                    "${prepared.width}x${prepared.height} JPEG, ${outFile.length()} bytes"
            )
            outFile
        } catch (t: Throwable) {
            outFile.delete()
            throw if (t is OutOfMemoryError) InvalidImageException("Out of memory while processing image", t) else t
        } finally {
            if (output !== decoded) output?.recycle()
            decoded?.recycle()
        }
    }

    /** Size of the original file for logging, or -1 if the provider doesn't report it. */
    private fun sourceByteCount(uri: Uri): Long =
        runCatching { context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } }
            .getOrNull() ?: -1L

    private fun openStream(uri: Uri): InputStream =
        context.contentResolver.openInputStream(uri)
            ?: throw FileNotFoundException("Unable to open $uri")

    /** Reads the EXIF orientation, preferring a seekable descriptor (needed for HEIF). */
    private fun readExifOrientation(uri: Uri): Int {
        fun ExifInterface.orientation() =
            getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)

        try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                return ExifInterface(pfd.fileDescriptor).orientation()
            }
        } catch (e: Exception) {
            Timber.d(e, "EXIF via file descriptor failed, falling back to stream")
        }
        return try {
            openStream(uri).use { ExifInterface(it).orientation() }
        } catch (e: Exception) {
            Timber.w(e, "Unable to read EXIF orientation, assuming normal")
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    /** Scales [source] to the upload size and applies the EXIF orientation, in one pass. */
    private fun transformForUpload(source: Bitmap, orientation: Int): Bitmap {
        val target = ImageScaling.scaledDimensions(source.width, source.height)
        val transform = ImageScaling.exifTransform(orientation)
        val matrix = Matrix().apply {
            setScale(
                target.width.toFloat() / source.width,
                target.height.toFloat() / source.height
            )
            postRotate(transform.rotationDegrees.toFloat())
            if (transform.flipHorizontal) postScale(-1f, 1f)
        }

        if (!source.hasAlpha()) {
            return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        }

        // JPEG has no alpha: flatten onto white so transparent areas don't turn black.
        val mapped = RectF(0f, 0f, source.width.toFloat(), source.height.toFloat())
        matrix.mapRect(mapped)
        matrix.postTranslate(-mapped.left, -mapped.top)
        val size = ImageScaling.uploadDimensions(source.width, source.height, orientation)
        val flattened = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
        Canvas(flattened).apply {
            drawColor(Color.WHITE)
            drawBitmap(source, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        return flattened
    }
}

package com.frootsnoops.brickognize.util

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pure size and orientation math for preparing scan images for upload.
 *
 * Kept free of Android types so it can be unit tested on the JVM. The Android side
 * (decode, matrix, encode) lives in [UriFileConverterImpl].
 */
object ImageScaling {

    /** Longest side, in pixels, of an image sent to the Brickognize API. */
    const val MAX_UPLOAD_SIDE = 1600

    /** JPEG quality used when re-encoding images for upload. */
    const val UPLOAD_JPEG_QUALITY = 85

    // EXIF orientation values (same numbers as androidx.exifinterface.media.ExifInterface).
    const val ORIENTATION_NORMAL = 1
    const val ORIENTATION_FLIP_HORIZONTAL = 2
    const val ORIENTATION_ROTATE_180 = 3
    const val ORIENTATION_FLIP_VERTICAL = 4
    const val ORIENTATION_TRANSPOSE = 5
    const val ORIENTATION_ROTATE_90 = 6
    const val ORIENTATION_TRANSVERSE = 7
    const val ORIENTATION_ROTATE_270 = 8

    data class Dimensions(val width: Int, val height: Int)

    /**
     * How to turn stored pixels upright: rotate clockwise by [rotationDegrees], then,
     * if [flipHorizontal], mirror left-to-right.
     */
    data class ExifTransform(val rotationDegrees: Int, val flipHorizontal: Boolean) {
        val swapsDimensions: Boolean get() = rotationDegrees == 90 || rotationDegrees == 270
    }

    /**
     * Largest power-of-two sample size that keeps the decoded longest side at or above
     * [maxSide], so the final precise scale only ever shrinks.
     */
    fun calculateInSampleSize(srcWidth: Int, srcHeight: Int, maxSide: Int = MAX_UPLOAD_SIDE): Int {
        require(maxSide > 0) { "maxSide must be positive, was $maxSide" }
        val longest = max(srcWidth, srcHeight)
        var sample = 1
        while (longest / (sample * 2) >= maxSide) {
            sample *= 2
        }
        return sample
    }

    /** Fits [width]×[height] within [maxSide] on the longest side, keeping aspect ratio. Never upscales. */
    fun scaledDimensions(width: Int, height: Int, maxSide: Int = MAX_UPLOAD_SIDE): Dimensions {
        require(width > 0 && height > 0) { "Invalid size ${width}x$height" }
        require(maxSide > 0) { "maxSide must be positive, was $maxSide" }
        val longest = max(width, height)
        if (longest <= maxSide) return Dimensions(width, height)
        val scale = maxSide.toDouble() / longest
        return Dimensions(
            width = (width * scale).roundToInt().coerceIn(1, maxSide),
            height = (height * scale).roundToInt().coerceIn(1, maxSide)
        )
    }

    /** Maps an EXIF orientation tag to rotate-then-flip steps. Unknown values mean no change. */
    fun exifTransform(orientation: Int): ExifTransform = when (orientation) {
        ORIENTATION_FLIP_HORIZONTAL -> ExifTransform(0, true)
        ORIENTATION_ROTATE_180 -> ExifTransform(180, false)
        ORIENTATION_FLIP_VERTICAL -> ExifTransform(180, true)
        ORIENTATION_TRANSPOSE -> ExifTransform(90, true)
        ORIENTATION_ROTATE_90 -> ExifTransform(90, false)
        ORIENTATION_TRANSVERSE -> ExifTransform(270, true)
        ORIENTATION_ROTATE_270 -> ExifTransform(270, false)
        else -> ExifTransform(0, false)
    }

    /** Final upright size of the uploaded image, given the decoded bitmap size and EXIF orientation. */
    fun uploadDimensions(
        decodedWidth: Int,
        decodedHeight: Int,
        orientation: Int,
        maxSide: Int = MAX_UPLOAD_SIDE
    ): Dimensions {
        val scaled = scaledDimensions(decodedWidth, decodedHeight, maxSide)
        return if (exifTransform(orientation).swapsDimensions) {
            Dimensions(scaled.height, scaled.width)
        } else {
            scaled
        }
    }

    /**
     * Applies [exifTransform] to a small grid of rows. A reference model of what the
     * bitmap transform does, used to test the orientation table.
     */
    fun <T> applyExif(rows: List<List<T>>, orientation: Int): List<List<T>> {
        val transform = exifTransform(orientation)
        var grid = rows
        repeat(transform.rotationDegrees / 90) { grid = rotateClockwise(grid) }
        if (transform.flipHorizontal) grid = grid.map { it.reversed() }
        return grid
    }

    private fun <T> rotateClockwise(rows: List<List<T>>): List<List<T>> {
        val height = rows.size
        val width = rows.first().size
        return List(width) { r -> List(height) { c -> rows[height - 1 - c][r] } }
    }
}

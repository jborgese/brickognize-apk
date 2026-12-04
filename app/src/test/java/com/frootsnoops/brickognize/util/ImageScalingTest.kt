package com.frootsnoops.brickognize.util

import com.frootsnoops.brickognize.util.ImageScaling.Dimensions
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource

@DisplayName("ImageScaling Tests")
class ImageScalingTest {

    @Nested
    @DisplayName("scaledDimensions")
    inner class Scaled {

        @Test
        fun `landscape photo fits longest side to 1600`() {
            assertThat(ImageScaling.scaledDimensions(4000, 3000)).isEqualTo(Dimensions(1600, 1200))
        }

        @Test
        fun `portrait photo fits longest side to 1600`() {
            assertThat(ImageScaling.scaledDimensions(3000, 4000)).isEqualTo(Dimensions(1200, 1600))
        }

        @Test
        fun `12MP phone photo keeps aspect ratio`() {
            assertThat(ImageScaling.scaledDimensions(4032, 3024)).isEqualTo(Dimensions(1600, 1200))
        }

        @Test
        fun `already small image is unchanged`() {
            assertThat(ImageScaling.scaledDimensions(1024, 768)).isEqualTo(Dimensions(1024, 768))
        }

        @Test
        fun `image exactly at the limit is unchanged`() {
            assertThat(ImageScaling.scaledDimensions(1600, 900)).isEqualTo(Dimensions(1600, 900))
        }

        @Test
        fun `tiny image is never upscaled`() {
            assertThat(ImageScaling.scaledDimensions(10, 20)).isEqualTo(Dimensions(10, 20))
        }

        @Test
        fun `extreme aspect ratio keeps at least one pixel`() {
            assertThat(ImageScaling.scaledDimensions(10000, 10)).isEqualTo(Dimensions(1600, 2))
            assertThat(ImageScaling.scaledDimensions(100000, 1)).isEqualTo(Dimensions(1600, 1))
        }
    }

    @Nested
    @DisplayName("calculateInSampleSize")
    inner class SampleSize {

        @ParameterizedTest(name = "{0}x{1} -> {2}")
        @CsvSource(
            "4000, 3000, 2",
            "3000, 4000, 2",
            "8160, 6144, 4", // 50MP
            "3200, 2400, 2",
            "3199, 2400, 1",
            "1024, 768, 1",
            "1600, 1200, 1"
        )
        fun `uses largest power of two that keeps the long side at least 1600`(w: Int, h: Int, expected: Int) {
            val sample = ImageScaling.calculateInSampleSize(w, h)
            assertThat(sample).isEqualTo(expected)
            if (maxOf(w, h) >= ImageScaling.MAX_UPLOAD_SIDE) {
                assertThat(maxOf(w, h) / sample).isAtLeast(ImageScaling.MAX_UPLOAD_SIDE)
            }
        }

        @Test
        fun `non-positive max side is rejected`() {
            assertThrows(IllegalArgumentException::class.java) {
                ImageScaling.calculateInSampleSize(4000, 3000, maxSide = 0)
            }
        }
    }

    @Nested
    @DisplayName("EXIF orientation")
    inner class Exif {

        private val grid = listOf(listOf("A", "B"), listOf("C", "D"))

        /** Upright grids from the EXIF spec: where stored row 0 / column 0 must end up. */
        private val expected = mapOf(
            1 to listOf(listOf("A", "B"), listOf("C", "D")),
            2 to listOf(listOf("B", "A"), listOf("D", "C")),
            3 to listOf(listOf("D", "C"), listOf("B", "A")),
            4 to listOf(listOf("C", "D"), listOf("A", "B")),
            5 to listOf(listOf("A", "C"), listOf("B", "D")),
            6 to listOf(listOf("C", "A"), listOf("D", "B")),
            7 to listOf(listOf("D", "B"), listOf("C", "A")),
            8 to listOf(listOf("B", "D"), listOf("A", "C")),
        )

        @ParameterizedTest(name = "orientation {0}")
        @ValueSource(ints = [1, 2, 3, 4, 5, 6, 7, 8])
        fun `transform turns stored pixels upright`(orientation: Int) {
            assertThat(ImageScaling.applyExif(grid, orientation)).isEqualTo(expected.getValue(orientation))
        }

        @Test
        fun `rotate 90 on a non-square grid swaps width and height`() {
            val wide = listOf(listOf(1, 2, 3), listOf(4, 5, 6))
            assertThat(ImageScaling.applyExif(wide, ImageScaling.ORIENTATION_ROTATE_90))
                .isEqualTo(listOf(listOf(4, 1), listOf(5, 2), listOf(6, 3)))
            assertThat(ImageScaling.applyExif(wide, ImageScaling.ORIENTATION_TRANSPOSE))
                .isEqualTo(listOf(listOf(1, 4), listOf(2, 5), listOf(3, 6)))
        }

        @Test
        fun `unknown orientation is treated as normal`() {
            assertThat(ImageScaling.applyExif(grid, 0)).isEqualTo(grid)
            assertThat(ImageScaling.applyExif(grid, 99)).isEqualTo(grid)
        }

        @ParameterizedTest(name = "orientation {0}")
        @ValueSource(ints = [5, 6, 7, 8])
        fun `rotated orientations produce a portrait upload from a landscape sensor image`(orientation: Int) {
            assertThat(ImageScaling.uploadDimensions(4000, 3000, orientation)).isEqualTo(Dimensions(1200, 1600))
        }

        @ParameterizedTest(name = "orientation {0}")
        @ValueSource(ints = [1, 2, 3, 4])
        fun `non-rotated orientations keep landscape`(orientation: Int) {
            assertThat(ImageScaling.uploadDimensions(4000, 3000, orientation)).isEqualTo(Dimensions(1600, 1200))
        }

        @Test
        fun `rotated small image is swapped but not scaled`() {
            assertThat(ImageScaling.uploadDimensions(1024, 768, ImageScaling.ORIENTATION_ROTATE_270))
                .isEqualTo(Dimensions(768, 1024))
        }
    }
}

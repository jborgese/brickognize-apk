package com.frootsnoops.brickognize.ui.preview

import android.content.res.Configuration
import androidx.compose.ui.tooling.preview.Preview
import com.frootsnoops.brickognize.domain.model.BinLocation
import com.frootsnoops.brickognize.domain.model.BrickItem
import com.frootsnoops.brickognize.domain.model.RecognitionResult
import com.frootsnoops.brickognize.domain.model.ScanHistoryItem

@Preview(name = "Light", showBackground = true)
@Preview(
    name = "Dark",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL
)
annotation class LightDarkPreviews

internal object PreviewSamples {
    private const val CREATED_AT = 1_765_000_000_000L

    val binA1 = BinLocation(id = 1L, label = "A1", description = "Top shelf, left", createdAt = CREATED_AT)
    val binA2 = BinLocation(id = 2L, label = "A2", createdAt = CREATED_AT)
    val binB1 = BinLocation(id = 3L, label = "B1", createdAt = CREATED_AT)
    val drawer3 = BinLocation(
        id = 4L,
        label = "Drawer 3",
        description = "Minifigure accessories",
        createdAt = CREATED_AT
    )

    val fishingRod = BrickItem(
        id = "2614",
        name = "Minifigure, Utensil Fishing Rod",
        type = "part",
        score = 0.93,
        binLocations = listOf(drawer3)
    )
    val brick2x4 = BrickItem(id = "3001", name = "Brick 2 x 4", type = "part", score = 0.41, binLocations = listOf(binA1))
    val brick2x2 = BrickItem(id = "3003", name = "Brick 2 x 2", type = "part", binLocations = listOf(binA1))
    val plate1x2 = BrickItem(id = "3023", name = "Plate 1 x 2", type = "part", score = 0.18, binLocations = listOf(binA2, binB1))
    val tile2x2 = BrickItem(id = "3068", name = "Tile 2 x 2", type = "part", score = 0.07)
    val parts = listOf(brick2x4, brick2x2, plate1x2, fishingRod)

    val recognitionResult = RecognitionResult(
        listingId = "preview-listing",
        topCandidate = fishingRod,
        candidates = listOf(fishingRod, brick2x4, plate1x2, tile2x2),
        timestamp = CREATED_AT
    )

    val historyItems = listOf(
        ScanHistoryItem(
            scanId = 2L,
            timestamp = CREATED_AT,
            imagePath = null,
            topItem = fishingRod,
            candidateCount = 4,
            recognitionType = "parts"
        ),
        ScanHistoryItem(
            scanId = 1L,
            timestamp = CREATED_AT - 3_600_000L,
            imagePath = null,
            topItem = tile2x2,
            candidateCount = 1,
            recognitionType = "parts"
        )
    )
}

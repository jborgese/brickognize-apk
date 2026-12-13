package com.frootsnoops.brickognize.ui.search

import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.frootsnoops.brickognize.domain.model.BinLocation
import com.frootsnoops.brickognize.domain.model.BrickItem
import com.frootsnoops.brickognize.domain.model.UserError
import com.frootsnoops.brickognize.ui.theme.BrickognizeTheme
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SearchScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun searchScreen_blankQuery_showsHint() {
        setScreen(SearchUiState(query = "   "))

        composeTestRule.onNodeWithText("Search by part number or name").assertIsDisplayed()
    }

    @Test
    fun searchScreen_searchFoundNothing_showsNoPartsFoundForTrimmedQuery() {
        setScreen(SearchUiState(query = " zzz ", resultsQuery = "zzz"))

        composeTestRule.onNodeWithText("No parts found for \"zzz\"").assertIsDisplayed()
    }

    @Test
    fun searchScreen_searchPending_hidesNoPartsFound() {
        setScreen(SearchUiState(query = "zzz"))

        composeTestRule.onNodeWithText("No parts found for \"zzz\"").assertDoesNotExist()
    }

    @Test
    fun searchScreen_firstSearchPending_showsProgress() {
        setScreen(SearchUiState(query = "zzz"))

        composeTestRule.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertIsDisplayed()
    }

    @Test
    fun searchScreen_results_showPartAndItsBins() {
        val part = BrickItem(
            id = "3001",
            name = "Brick 2 x 4",
            type = "part",
            binLocations = listOf(
                BinLocation(id = 1, label = "A1", createdAt = 0),
                BinLocation(id = 2, label = "B2", createdAt = 0)
            )
        )

        setScreen(SearchUiState(query = "brick", results = listOf(part), resultsQuery = "brick"))

        composeTestRule.onNodeWithText("Brick 2 x 4").assertIsDisplayed()
        composeTestRule.onNodeWithText("A1, B2").assertIsDisplayed()
    }

    @Test
    fun searchScreen_longPressAndConfirmDelete_deletesPart() {
        val part = BrickItem(id = "3001", name = "Brick 2 x 4", type = "part")
        val viewModel = setScreen(SearchUiState(query = "brick", results = listOf(part), resultsQuery = "brick"))

        composeTestRule.onNodeWithText("Brick 2 x 4").performTouchInput { longClick() }
        composeTestRule.onNodeWithText("Delete").performClick()

        verify { viewModel.deletePart("3001") }
    }

    @Test
    fun searchScreen_error_showsErrorCardAndDismissClearsIt() {
        val error = UserError.Unknown(message = "An unexpected error occurred. Please try again.")
        val viewModel = setScreen(SearchUiState(query = "brick", resultsQuery = "brick", error = error))

        composeTestRule.onNodeWithText(error.message).assertIsDisplayed()
        composeTestRule.onNodeWithText("Dismiss").performClick()

        verify { viewModel.clearError() }
    }

    @Test
    fun searchScreen_clearButton_clearsQuery() {
        val viewModel = setScreen(SearchUiState(query = "brick", resultsQuery = "brick"))

        composeTestRule.onNodeWithContentDescription("Clear").performClick()

        verify { viewModel.onQueryChange("") }
    }

    private fun setScreen(state: SearchUiState): SearchViewModel {
        val viewModel: SearchViewModel = mockk(relaxed = true)
        every { viewModel.uiState } returns MutableStateFlow(state)
        composeTestRule.setContent {
            BrickognizeTheme {
                SearchScreen(onNavigateBack = {}, viewModel = viewModel)
            }
        }
        return viewModel
    }
}

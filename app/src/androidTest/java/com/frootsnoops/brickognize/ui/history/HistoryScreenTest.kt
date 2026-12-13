package com.frootsnoops.brickognize.ui.history

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.frootsnoops.brickognize.domain.model.BrickItem
import com.frootsnoops.brickognize.domain.model.ScanHistoryItem
import com.frootsnoops.brickognize.ui.theme.BrickognizeTheme
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import com.frootsnoops.brickognize.domain.model.UserError

@RunWith(AndroidJUnit4::class)
class HistoryScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun historyScreen_displaysTitle() {
        val mockViewModel = createMockViewModel()

        composeTestRule.setContent {
            BrickognizeTheme {
                HistoryScreen(
                    onNavigateBack = {},
                    viewModel = mockViewModel
                )
            }
        }

        composeTestRule.onNodeWithText("Scan History").assertExists()
    }

    @Test
    fun historyScreen_backButton_triggersNavigation() {
        var backClicked = false
        val mockViewModel = createMockViewModel()

        composeTestRule.setContent {
            BrickognizeTheme {
                HistoryScreen(
                    onNavigateBack = { backClicked = true },
                    viewModel = mockViewModel
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("Back").performClick()

        assert(backClicked)
    }

    @Test
    fun historyItemCard_topItemWithoutBin_doesNotShowUnknownItem() {
        val item = historyItem(
            topItem = BrickItem(
                id = "2614",
                name = "Minifigure, Utensil Fishing Rod / Pole, 12L",
                type = "part"
            )
        )

        composeTestRule.setContent {
            BrickognizeTheme {
                HistoryItemCard(item = item)
            }
        }

        composeTestRule.onNodeWithText("Minifigure, Utensil Fishing Rod / Pole, 12L").assertIsDisplayed()
        composeTestRule.onNodeWithText("ID: 2614").assertIsDisplayed()
        composeTestRule.onNodeWithText("Unknown item").assertDoesNotExist()
    }

    @Test
    fun historyItemCard_noTopItem_showsUnknownItem() {
        composeTestRule.setContent {
            BrickognizeTheme {
                HistoryItemCard(item = historyItem(topItem = null))
            }
        }

        composeTestRule.onNodeWithText("Unknown item").assertIsDisplayed()
    }

    @Test
    fun historyScreen_loadError_showsErrorInsteadOfEmptyHistory() {
        val error = UserError.Storage(message = "Couldn't read your scan history.")
        val mockViewModel = createMockViewModel(HistoryUiState(error = error))

        composeTestRule.setContent {
            BrickognizeTheme {
                HistoryScreen(onNavigateBack = {}, viewModel = mockViewModel)
            }
        }

        composeTestRule.onNodeWithText(error.message).assertIsDisplayed()
        composeTestRule.onNodeWithText("No scan history yet").assertDoesNotExist()
    }

    private fun historyItem(topItem: BrickItem?) = ScanHistoryItem(
        scanId = 1L,
        timestamp = System.currentTimeMillis(),
        imagePath = null,
        topItem = topItem,
        candidateCount = 3,
        recognitionType = "parts"
    )

    private fun createMockViewModel(state: HistoryUiState = HistoryUiState()): HistoryViewModel {
        val mockViewModel: HistoryViewModel = mockk(relaxed = true)
        every { mockViewModel.uiState } returns MutableStateFlow(state)
        return mockViewModel
    }
}

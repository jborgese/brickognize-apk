package com.frootsnoops.brickognize.ui.scan

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.frootsnoops.brickognize.domain.model.RecognitionType
import com.frootsnoops.brickognize.ui.theme.BrickognizeTheme
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScanScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun scanScreen_displaysTitle() {
        val mockViewModel = createMockViewModel()

        composeTestRule.setContent {
            BrickognizeTheme {
                ScanScreen(
                    onNavigateBack = {},
                    onNavigateToResults = {},
                    viewModel = mockViewModel
                )
            }
        }

        composeTestRule.onNodeWithText("Scan PARTS").assertExists()
    }

    @Test
    fun scanScreen_backButton_triggersNavigation() {
        var backClicked = false
        val mockViewModel = createMockViewModel()

        composeTestRule.setContent {
            BrickognizeTheme {
                ScanScreen(
                    onNavigateBack = { backClicked = true },
                    onNavigateToResults = {},
                    viewModel = mockViewModel
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("Back").performClick()

        assert(backClicked)
    }

    private fun createMockViewModel(): ScanViewModel {
        val mockViewModel: ScanViewModel = mockk(relaxed = true)
        every { mockViewModel.uiState } returns MutableStateFlow(ScanUiState.Idle)
        every { mockViewModel.recognitionType } returns MutableStateFlow(RecognitionType.PARTS)
        every { mockViewModel.autoLaunchCamera } returns MutableStateFlow(false)
        return mockViewModel
    }
}

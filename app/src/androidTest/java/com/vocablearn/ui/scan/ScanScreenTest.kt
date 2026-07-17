package com.vocablearn.ui.scan

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vocablearn.data.local.DeckEntity
import com.vocablearn.data.repository.CustomWordDraft
import com.vocablearn.ui.theme.VocabQuestTheme
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScanScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun reviewPhaseShowsRequiredMeaningAndLearnerDeckChoice() {
        val state = MutableStateFlow(
            ScanUiState(
                phase = ScanPhase.REVIEW,
                cameraPermissionGranted = true,
                drafts = listOf(CustomWordDraft(text = "comet", definition = "")),
                ownedDecks = listOf(DeckEntity(id = 4L, name = "My Scans", ownerUserId = USER_ID)),
            ),
        )
        val viewModel = mockk<ScanViewModel>(relaxed = true)
        every { viewModel.state } returns state

        composeRule.setContent {
            VocabQuestTheme {
                ScanScreen(
                    userId = USER_ID,
                    contentPadding = PaddingValues(),
                    onDone = {},
                    viewModel = viewModel,
                )
            }
        }

        composeRule.onNodeWithText("Finish your cards").assertIsDisplayed()
        composeRule.onNodeWithText("Definition *").assertIsDisplayed()
        composeRule.onNodeWithText("My Scans").assertIsDisplayed()
        composeRule.onNodeWithText("Save cards").assertIsDisplayed()
    }

    private companion object {
        const val USER_ID = 7L
    }
}

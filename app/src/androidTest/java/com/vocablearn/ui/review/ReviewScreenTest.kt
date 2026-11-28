package com.vocablearn.ui.review

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vocablearn.R
import com.vocablearn.ui.theme.VocabQuestTheme
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReviewScreenTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun donePhaseShowsCaughtUpMessage() {
        val emptyMessage = composeRule.activity.getString(R.string.review_empty)
        val state = MutableStateFlow(
            ReviewUiState(
                loading = false,
                phase = ReviewPhase.DONE,
                finishedMessage = emptyMessage,
                total = 0,
            ),
        )
        val viewModel = mockk<ReviewViewModel>(relaxed = true)
        every { viewModel.state } returns state
        every { viewModel.questComboCelebration } returns emptyFlow()

        composeRule.setContent {
            VocabQuestTheme {
                ReviewScreen(
                    userId = USER_ID,
                    contentPadding = PaddingValues(),
                    onDone = {},
                    viewModel = viewModel,
                )
            }
        }

        composeRule.onNodeWithText(emptyMessage).assertIsDisplayed()
    }

    private companion object {
        const val USER_ID = 7L
    }
}

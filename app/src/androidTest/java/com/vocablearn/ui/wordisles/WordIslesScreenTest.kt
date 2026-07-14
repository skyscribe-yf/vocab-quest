package com.vocablearn.ui.wordisles

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vocablearn.data.repository.SessionResult
import com.vocablearn.data.repository.TrailPhase
import com.vocablearn.data.repository.TrailSession
import com.vocablearn.data.repository.TrailUnavailableReason
import com.vocablearn.ui.theme.VocabQuestTheme
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WordIslesScreenTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun insufficientCardsUnavailableStateRoutesToLearnAndReview() {
        val state = MutableStateFlow(
            WordIslesUiState(
                phase = WordIslesPhase.UNAVAILABLE,
                unavailableReason = TrailUnavailableReason.NOT_ENOUGH_CARDS,
            ),
        )
        val viewModel = viewModel(state)
        var learnCalls = 0
        var reviewCalls = 0

        composeRule.setContent {
            VocabQuestTheme {
                WordIslesScreen(
                    userId = USER_ID,
                    contentPadding = PaddingValues(),
                    onBackHome = {},
                    onLearn = { learnCalls += 1 },
                    onReview = { reviewCalls += 1 },
                    viewModel = viewModel,
                )
            }
        }

        composeRule.onNodeWithContentDescription("Learn more words").performClick()
        composeRule.onNodeWithContentDescription("Review saved words").performClick()

        composeRule.runOnIdle {
            assertEquals(1, learnCalls)
            assertEquals(1, reviewCalls)
        }
    }

    @Test
    fun resumeAndAbandonConfirmationActionsReachTheViewModel() {
        val state = MutableStateFlow(
            WordIslesUiState(
                phase = WordIslesPhase.MAP,
                activeTrail = resumableTrail(),
            ),
        )
        val viewModel = viewModel(state)
        every { viewModel.requestAbandon() } answers {
            state.value = state.value.copy(showAbandonConfirmation = true)
        }

        composeRule.setContent {
            VocabQuestTheme {
                WordIslesScreen(
                    userId = USER_ID,
                    contentPadding = PaddingValues(),
                    onBackHome = {},
                    onLearn = {},
                    onReview = {},
                    viewModel = viewModel,
                )
            }
        }

        composeRule.onNodeWithContentDescription("Resume Definition Dock, question 1 of 5").performClick()
        composeRule.onNodeWithContentDescription("Abandon the current Word Isles trail").performClick()
        composeRule.onNodeWithContentDescription("Confirm abandon trail").performClick()

        verify(exactly = 1) { viewModel.resumeTrail() }
        verify(exactly = 1) { viewModel.requestAbandon() }
        verify(exactly = 1) { viewModel.confirmAbandon() }
    }

    @Test
    fun resultStateRendersStarsTrailXpBonusAndNewLandmarks() {
        val state = MutableStateFlow(
            WordIslesUiState(
                phase = WordIslesPhase.RESULTS,
                resultStars = 2,
                resultTrailXp = 40L,
                newlyRestoredLandmarks = listOf("Clue Lighthouse"),
                sessionResult = SessionResult(bonusXp = 15L, unlockedBadge = null),
            ),
        )

        composeRule.setContent {
            VocabQuestTheme {
                WordIslesScreen(
                    userId = USER_ID,
                    contentPadding = PaddingValues(),
                    onBackHome = {},
                    onLearn = {},
                    onReview = {},
                    viewModel = viewModel(state),
                )
            }
        }

        composeRule.onNodeWithText("You earned 2 stars.").assertExists()
        composeRule.onNodeWithText("Trail XP: +40").assertExists()
        composeRule.onNodeWithText("Session bonus: +15 XP").assertExists()
        composeRule.onNodeWithText("Landmarks restored: Clue Lighthouse").assertExists()
    }

    @Test
    fun longResultDetailsKeepBackHomeReachableByScrolling() {
        val state = MutableStateFlow(
            WordIslesUiState(
                phase = WordIslesPhase.RESULTS,
                resultStars = 3,
                resultTrailXp = 40L,
                newlyRestoredLandmarks = List(40) {
                    "A very long restored landmark name that needs more than one line"
                },
                sessionResult = SessionResult(bonusXp = 15L, unlockedBadge = null),
            ),
        )

        composeRule.setContent {
            VocabQuestTheme {
                WordIslesScreen(
                    userId = USER_ID,
                    contentPadding = PaddingValues(),
                    onBackHome = {},
                    onLearn = {},
                    onReview = {},
                    viewModel = viewModel(state),
                )
            }
        }

        composeRule
            .onNodeWithContentDescription("Back home")
            .performScrollTo()
            .assertIsDisplayed()
    }

    private fun viewModel(state: MutableStateFlow<WordIslesUiState>): WordIslesViewModel {
        val viewModel = mockk<WordIslesViewModel>(relaxed = true)
        every { viewModel.state } returns state
        return viewModel
    }

    private fun resumableTrail() = TrailSession(
        islandId = "definition_dock",
        currentPosition = 0,
        correctCount = 0,
        xpThisTrail = 0L,
        allCorrect = true,
        phase = TrailPhase.QUESTION,
        createdAt = 1L,
        updatedAt = 1L,
        steps = emptyList(),
    )

    private companion object {
        const val USER_ID = 7L
    }
}

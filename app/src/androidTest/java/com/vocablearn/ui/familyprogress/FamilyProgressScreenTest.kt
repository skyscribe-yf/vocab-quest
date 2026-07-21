package com.vocablearn.ui.familyprogress

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vocablearn.data.repository.DailyActivity
import com.vocablearn.data.repository.FamilyProgressSnapshot
import com.vocablearn.data.repository.LearnerWeeklyProgress
import com.vocablearn.ui.theme.VocabQuestTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FamilyProgressScreenTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun emptyStateShowsAddLearnerMessage() {
        val state = MutableStateFlow(
            FamilyProgressUiState(
                loading = false,
                snapshot = FamilyProgressSnapshot(
                    weekStartEpochDay = 100,
                    weekEndEpochDay = 106,
                    learners = emptyList(),
                ),
            ),
        )

        composeRule.setContent {
            VocabQuestTheme {
                FamilyProgressContent(
                    state = state.value,
                    contentPadding = PaddingValues(),
                    onBack = {},
                    onRetry = {},
                )
            }
        }

        composeRule.onNodeWithText("Add a learner to see family progress").assertIsDisplayed()
        composeRule.onNodeWithText("Family progress").assertIsDisplayed()
    }

    @Test
    fun populatedStateExposesAccessibleDayActivity() {
        val learner = LearnerWeeklyProgress(
            userId = 1L,
            name = "Ada",
            avatarSeed = "fox",
            streakDays = 2,
            reviewCount = 4,
            correctCount = 3,
            activeDays = 1,
            newWords = 1,
            learned = 8,
            mastered = 3,
            dueNow = 1,
            days = listOf(
                DailyActivity(100, "Mon", 0, 0),
                DailyActivity(101, "Tue", 0, 0),
                DailyActivity(102, "Wed", 0, 0),
                DailyActivity(103, "Thu", 0, 0),
                DailyActivity(104, "Fri", 0, 0),
                DailyActivity(105, "Sat", 0, 0),
                DailyActivity(106, "Sun", 4, 3),
            ),
        )
        composeRule.setContent {
            VocabQuestTheme {
                FamilyProgressContent(
                    state = FamilyProgressUiState(
                        loading = false,
                        snapshot = FamilyProgressSnapshot(100, 106, listOf(learner)),
                    ),
                    contentPadding = PaddingValues(),
                    onBack = {},
                    onRetry = {},
                )
            }
        }

        composeRule.onNodeWithText("Ada").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Sun: 4 reviews, 75 percent correct")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Mon: no reviews").assertIsDisplayed()
    }

    @Test
    fun retryActionInvokesCallback() {
        var retries = 0
        composeRule.setContent {
            VocabQuestTheme {
                FamilyProgressContent(
                    state = FamilyProgressUiState(
                        loading = false,
                        error = "Couldn't load family progress.",
                    ),
                    contentPadding = PaddingValues(),
                    onBack = {},
                    onRetry = { retries += 1 },
                )
            }
        }

        composeRule.onNodeWithContentDescription("Retry loading family progress").performClick()
        composeRule.runOnIdle { assertEquals(1, retries) }
    }
}

package com.vocablearn.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vocablearn.R
import com.vocablearn.data.local.UserEntity
import com.vocablearn.domain.Badge
import com.vocablearn.domain.NextStep
import com.vocablearn.domain.reward.ChestLoot
import com.vocablearn.ui.theme.VocabQuestTheme
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeScreenTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun showsDailyChestAndNextStepFromState() {
        val state = MutableStateFlow(
            HomeUiState(
                loading = false,
                user = UserEntity(id = USER_ID, name = "Ada", avatarSeed = "fox"),
                nextStep = NextStep(
                    action = NextStep.Action.REVIEW_DUE,
                    title = "",
                    detail = "",
                    count = 3,
                    priority = 0,
                ),
                dailyChestAvailable = true,
            ),
        )
        val viewModel = mockk<HomeViewModel>(relaxed = true)
        every { viewModel.state } returns state
        every { viewModel.levelUp } returns MutableSharedFlow()
        every { viewModel.badgeUnlocked } returns MutableSharedFlow<Badge>()
        every { viewModel.chestLoot } returns MutableSharedFlow<ChestLoot>()
        every { viewModel.nextQuestRefreshDelayMillis() } returns 60_000L

        composeRule.setContent {
            VocabQuestTheme {
                HomeScreen(
                    userId = USER_ID,
                    contentPadding = PaddingValues(),
                    onLearn = {},
                    onReview = {},
                    onWordIsles = {},
                    onSpellCheck = {},
                    onFamilyPlay = {},
                    onExplore = {},
                    onOpenWord = {},
                    viewModel = viewModel,
                )
            }
        }

        val activity = composeRule.activity
        composeRule.onNodeWithText(activity.getString(R.string.daily_chest_title)).assertIsDisplayed()
        composeRule.onNodeWithText(activity.getString(R.string.next_review_title_other, 3))
            .assertIsDisplayed()
        composeRule.onNodeWithText(activity.getString(R.string.home_hi, "Ada")).assertIsDisplayed()
    }

    private companion object {
        const val USER_ID = 7L
    }
}

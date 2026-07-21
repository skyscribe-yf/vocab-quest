package com.vocablearn.ui.rewards

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vocablearn.R
import com.vocablearn.domain.reward.BoostType
import com.vocablearn.ui.theme.VocabQuestTheme
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RewardsScreenTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun showsBalanceAndBoostSection() {
        val state = MutableStateFlow(
            RewardsUiState(
                loading = false,
                balance = 42,
                boosts = mapOf(BoostType.HINT_TOKEN to 1),
            ),
        )
        val viewModel = mockk<RewardsViewModel>(relaxed = true)
        every { viewModel.state } returns state

        composeRule.setContent {
            VocabQuestTheme {
                RewardsScreen(
                    userId = USER_ID,
                    contentPadding = PaddingValues(),
                    onBack = {},
                    viewModel = viewModel,
                )
            }
        }

        val activity = composeRule.activity
        composeRule.onNodeWithText(activity.getString(R.string.rewards_shop)).assertIsDisplayed()
        composeRule.onNodeWithText(activity.getString(R.string.stars_balance, 42)).assertIsDisplayed()
        composeRule.onNodeWithText(activity.getString(R.string.section_boost_packs)).assertIsDisplayed()
    }

    private companion object {
        const val USER_ID = 7L
    }
}

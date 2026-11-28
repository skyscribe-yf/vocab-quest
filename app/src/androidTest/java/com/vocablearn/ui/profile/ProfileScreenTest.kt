package com.vocablearn.ui.profile

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vocablearn.R
import com.vocablearn.data.local.UserEntity
import com.vocablearn.ui.theme.VocabQuestTheme
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProfileScreenTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun familyProgressActionInvokesNavigation() {
        val state = MutableStateFlow(
            ProfileUiState(
                loading = false,
                user = UserEntity(id = USER_ID, name = "Ada", avatarSeed = "fox"),
            ),
        )
        val viewModel = mockk<ProfileViewModel>(relaxed = true)
        every { viewModel.state } returns state
        var familyProgressCalls = 0

        composeRule.setContent {
            VocabQuestTheme {
                ProfileScreen(
                    userId = USER_ID,
                    contentPadding = PaddingValues(),
                    onSignOut = {},
                    onOpenRewards = {},
                    onFamilyProgress = { familyProgressCalls += 1 },
                    viewModel = viewModel,
                )
            }
        }

        val openFamily = composeRule.activity.getString(R.string.cd_open_family_progress)
        // LazyColumn only composes visible rows — scroll the list until the node exists.
        composeRule
            .onNode(hasScrollToNodeAction())
            .performScrollToNode(hasContentDescription(openFamily))
        composeRule.waitForIdle()
        composeRule
            .onNodeWithContentDescription(openFamily)
            .assertHasClickAction()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.runOnIdle { assertEquals(1, familyProgressCalls) }
    }

    @Test
    fun beginnersGuideOverlayShowsWhenWanted() {
        val state = MutableStateFlow(
            ProfileUiState(
                loading = false,
                user = UserEntity(id = USER_ID, name = "Ada", avatarSeed = "fox"),
                settingsGuideWanted = true,
            ),
        )
        val viewModel = mockk<ProfileViewModel>(relaxed = true)
        every { viewModel.state } returns state

        composeRule.setContent {
            VocabQuestTheme {
                ProfileScreen(
                    userId = USER_ID,
                    contentPadding = PaddingValues(),
                    onSignOut = {},
                    onOpenRewards = {},
                    onFamilyProgress = {},
                    viewModel = viewModel,
                )
            }
        }

        val overlay = composeRule.activity.getString(R.string.cd_settings_guide_overlay)
        composeRule.onNodeWithContentDescription(overlay).assertExists()
    }

    private companion object {
        const val USER_ID = 7L
    }
}

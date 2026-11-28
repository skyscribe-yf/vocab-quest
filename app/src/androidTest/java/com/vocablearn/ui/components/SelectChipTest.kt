package com.vocablearn.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vocablearn.ui.theme.VocabQuestTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The one selectable chip in the app. Its contract: a real selected state for screen readers,
 * a 48dp touch target, an optional content-description override, and a disabled state that
 * does not fire.
 */
@RunWith(AndroidJUnit4::class)
class SelectChipTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun selectedChipReportsSelectedState() {
        composeRule.setContent {
            VocabQuestTheme { SelectChip(selected = true, onClick = {}, label = "Grade 7") }
        }

        composeRule.onNodeWithText("Grade 7").assertIsSelected()
    }

    @Test
    fun unselectedChipReportsUnselectedStateAndFiresClick() {
        var clicks = 0
        composeRule.setContent {
            VocabQuestTheme { SelectChip(selected = false, onClick = { clicks++ }, label = "Grade 8") }
        }

        composeRule.onNodeWithText("Grade 8").assertIsNotSelected().performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun chipMeetsMinimumTouchTarget() {
        composeRule.setContent {
            VocabQuestTheme { SelectChip(selected = false, onClick = {}, label = "Short") }
        }

        composeRule.onNodeWithText("Short").assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun contentDescriptionOverrideReachesAssistiveTech() {
        composeRule.setContent {
            VocabQuestTheme {
                SelectChip(
                    selected = false,
                    onClick = {},
                    label = "Hello!",
                    contentDescription = "Select unit Hello!",
                )
            }
        }

        composeRule.onNodeWithContentDescription("Select unit Hello!").assertExists()
    }

    @Test
    fun disabledChipDoesNotFireClick() {
        var clicks = 0
        composeRule.setContent {
            VocabQuestTheme {
                SelectChip(selected = false, enabled = false, onClick = { clicks++ }, label = "Ember")
            }
        }

        composeRule.onNodeWithText("Ember").performClick()
        assertTrue("a disabled chip must not report a click", clicks == 0)
    }

    @Test
    fun selectionStateSurvivesRecomposition() {
        var selected by mutableStateOf(false)
        composeRule.setContent {
            VocabQuestTheme {
                SelectChip(selected = selected, onClick = { selected = !selected }, label = "Lagoon")
            }
        }

        composeRule.onNodeWithText("Lagoon").assertIsNotSelected().performClick()
        composeRule.onNodeWithText("Lagoon").assertIsSelected()
    }
}

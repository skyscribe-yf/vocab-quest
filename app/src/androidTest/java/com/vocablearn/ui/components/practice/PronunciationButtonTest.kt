package com.vocablearn.ui.components.practice

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vocablearn.ui.theme.VocabQuestTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PronunciationButtonTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun pronunciationButton_exposesAnAccessible48DpPlayAction() {
        var plays = 0
        composeRule.setContent {
            VocabQuestTheme {
                PronunciationButton(onPlayPronunciation = { plays += 1 })
            }
        }

        composeRule
            .onNodeWithContentDescription("Play pronunciation")
            .assertHasClickAction()
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        assertEquals(1, plays)
    }
}

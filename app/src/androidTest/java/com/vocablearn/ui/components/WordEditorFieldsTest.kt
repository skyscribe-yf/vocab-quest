package com.vocablearn.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vocablearn.data.repository.CustomWordDraft
import com.vocablearn.ui.theme.VocabQuestTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WordEditorFieldsTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun requiredDefinitionIsEditableAndTouchSafe() {
        var draft by mutableStateOf(CustomWordDraft(text = "comet", definition = ""))
        composeRule.setContent {
            VocabQuestTheme {
                WordEditorFields(
                    draft = draft,
                    onDraftChange = { draft = it },
                )
            }
        }

        composeRule
            .onNodeWithText("Definition *")
            .assertHeightIsAtLeast(48.dp)
            .performTextInput("An icy object")

        composeRule.runOnIdle {
            assertEquals("An icy object", draft.definition)
        }
    }
}

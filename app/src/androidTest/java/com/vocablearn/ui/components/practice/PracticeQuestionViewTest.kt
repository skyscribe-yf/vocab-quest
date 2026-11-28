package com.vocablearn.ui.components.practice

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vocablearn.domain.practice.InputKind
import com.vocablearn.domain.practice.PracticeMode
import com.vocablearn.domain.practice.PracticeQuestion
import com.vocablearn.ui.components.WordSpeaker
import com.vocablearn.ui.theme.VocabQuestTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PracticeQuestionViewTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun textAnswerClearsWhenTheQuestionChanges() {
        val question = mutableStateOf(typedQuestion(wordId = 1L, answer = "cat"))
        val submissions = mutableListOf<String>()
        val speaker = WordSpeaker(composeRule.activity)
        try {
            composeRule.setContent {
                VocabQuestTheme {
                    PracticeQuestionView(
                        question = question.value,
                        speaker = speaker,
                        onChoice = {},
                        onSubmitText = submissions::add,
                    )
                }
            }

            composeRule.onNode(hasSetTextAction()).performTextInput("cat")
            composeRule.runOnIdle {
                question.value = typedQuestion(wordId = 2L, answer = "dog")
            }
            composeRule.waitForIdle()

            // OutlinedTextField keeps its label in Text semantics; only EditableText must clear.
            val editable = composeRule.onNode(hasSetTextAction()).fetchSemanticsNode()
                .config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()
            assertTrue("typed answer should clear on question change, was '$editable'", editable.isEmpty())
            composeRule.onNodeWithText("Check").performClick()
            assertEquals(emptyList<String>(), submissions)
        } finally {
            speaker.shutdown()
        }
    }

    @Test
    fun hearThenSpellShowsReplayAndDefinition() {
        val speaker = WordSpeaker(composeRule.activity)
        try {
            composeRule.setContent {
                VocabQuestTheme {
                    PracticeQuestionView(
                        question = typedQuestion(wordId = 1L, answer = "cat", prompt = "a small pet"),
                        speaker = speaker,
                        onChoice = {},
                        onSubmitText = {},
                    )
                }
            }

            composeRule.onNodeWithText("Play pronunciation").assertExists()
            composeRule.onNodeWithText("a small pet").assertExists()
        } finally {
            speaker.shutdown()
        }
    }

    private fun typedQuestion(
        wordId: Long,
        answer: String,
        prompt: String = "Prompt $wordId",
    ) = PracticeQuestion(
        mode = PracticeMode.TYPED_RECALL,
        wordId = wordId,
        inputKind = InputKind.TEXT,
        instruction = "Listen and type the word",
        promptText = prompt,
        answer = answer,
        audioWord = answer,
    )
}

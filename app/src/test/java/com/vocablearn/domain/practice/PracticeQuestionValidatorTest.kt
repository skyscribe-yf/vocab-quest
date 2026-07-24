package com.vocablearn.domain.practice

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PracticeQuestionValidatorTest {

    @Test
    fun acceptsAnswerableChoiceTextAndListeningShapes() {
        assertTrue(PracticeQuestionValidator.isValid(choiceQuestion()))
        assertTrue(PracticeQuestionValidator.isValid(textQuestion()))
        assertTrue(PracticeQuestionValidator.isValid(listeningQuestion()))
        assertTrue(PracticeQuestionValidator.isValid(listeningClozeQuestion()))
        assertTrue(PracticeQuestionValidator.isValid(listeningMeaningQuestion()))
        assertTrue(PracticeQuestionValidator.isValid(speakQuestion()))
        assertTrue(PracticeQuestionValidator.isValid(chineseChoiceQuestion()))
    }

    @Test
    fun rejectsBlankAnswersAndInvalidChoiceOptions() {
        val choice = choiceQuestion()

        assertFalse(PracticeQuestionValidator.isValid(choice.copy(answer = "  ")))
        assertFalse(PracticeQuestionValidator.isValid(choice.copy(options = emptyList())))
        assertFalse(PracticeQuestionValidator.isValid(choice.copy(options = listOf("A meaning", "  "))))
        assertFalse(PracticeQuestionValidator.isValid(choice.copy(options = listOf("Another meaning"))))
        assertFalse(PracticeQuestionValidator.isValid(choice.copy(options = listOf("A meaning", "A meaning"))))
    }

    @Test
    fun rejectsTextOptionsAndInvalidListeningAudio() {
        assertFalse(PracticeQuestionValidator.isValid(textQuestion().copy(options = listOf("A meaning"))))
        assertFalse(PracticeQuestionValidator.isValid(listeningQuestion().copy(audioWord = "")))
        assertFalse(PracticeQuestionValidator.isValid(choiceQuestion().copy(audioWord = "word")))
        assertFalse(PracticeQuestionValidator.isValid(textQuestion().copy(audioWord = null)))
        assertFalse(PracticeQuestionValidator.isValid(textQuestion().copy(audioWord = "")))
        assertFalse(PracticeQuestionValidator.isValid(textQuestion().copy(promptText = " ")))
        assertFalse(PracticeQuestionValidator.isValid(listeningClozeQuestion().copy(audioWord = null)))
        assertFalse(PracticeQuestionValidator.isValid(listeningMeaningQuestion().copy(audioWord = "")))
    }

    @Test
    fun rejectsQuestionsWithoutVisiblePromptContent() {
        assertFalse(
            PracticeQuestionValidator.isValid(
                choiceQuestion().copy(instruction = " ", promptText = " "),
            ),
        )
        assertFalse(PracticeQuestionValidator.isValid(listeningQuestion().copy(instruction = " ")))
        assertFalse(PracticeQuestionValidator.isValid(listeningClozeQuestion().copy(promptText = " ")))
    }

    private fun choiceQuestion() = PracticeQuestion(
        mode = PracticeMode.MULTIPLE_CHOICE,
        wordId = 1L,
        inputKind = InputKind.CHOICE,
        instruction = "Choose",
        promptText = "word",
        answer = "A meaning",
        options = listOf("A meaning", "Another meaning"),
    )

    private fun textQuestion() = PracticeQuestion(
        mode = PracticeMode.TYPED_RECALL,
        wordId = 1L,
        inputKind = InputKind.TEXT,
        instruction = "Type",
        promptText = "A meaning",
        answer = "word",
        audioWord = "word",
    )

    private fun listeningQuestion() = PracticeQuestion(
        mode = PracticeMode.LISTENING,
        wordId = 1L,
        inputKind = InputKind.CHOICE,
        instruction = "Listen",
        promptText = "",
        answer = "A meaning",
        options = listOf("A meaning", "Another meaning"),
        audioWord = "word",
    )

    private fun listeningClozeQuestion() = PracticeQuestion(
        mode = PracticeMode.LISTENING_CLOZE,
        wordId = 1L,
        inputKind = InputKind.TEXT,
        instruction = "Listen and fill",
        promptText = "Scientists _____ the data carefully.",
        answer = "analyze",
        audioWord = "Scientists analyze the data carefully.",
    )

    private fun listeningMeaningQuestion() = PracticeQuestion(
        mode = PracticeMode.LISTENING_MEANING,
        wordId = 1L,
        inputKind = InputKind.CHOICE,
        instruction = "Listen to the sentence",
        promptText = "",
        answer = "A meaning",
        options = listOf("A meaning", "Another meaning"),
        audioWord = "Scientists analyze the data carefully.",
    )

    private fun speakQuestion() = PracticeQuestion(
        mode = PracticeMode.SPEAK,
        wordId = 1L,
        inputKind = InputKind.SPEECH,
        instruction = "Say the word",
        promptText = "A meaning",
        answer = "word",
        audioWord = "word",
    )

    private fun chineseChoiceQuestion() = PracticeQuestion(
        mode = PracticeMode.CHINESE_MEANING_CHOICE,
        wordId = 1L,
        inputKind = InputKind.CHOICE,
        instruction = "CHINESE_MEANING_CHOICE",
        promptText = "word",
        answer = "中文解释",
        options = listOf("中文解释", "另一个解释"),
    )
}

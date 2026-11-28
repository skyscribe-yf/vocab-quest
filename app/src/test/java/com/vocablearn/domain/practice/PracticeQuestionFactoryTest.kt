package com.vocablearn.domain.practice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PracticeQuestionFactoryTest {

    private val target = WordCard(
        id = 1L,
        text = "analyze",
        definition = "examine in detail",
        example = "Scientists analyze the data carefully.",
        phonetic = "/ˈæn.əl.aɪz/",
        partOfSpeech = "verb",
    )

    private val pool = listOf(
        WordCard(id = 2L, text = "orbit", definition = "the curved path of an object around a star"),
        WordCard(id = 3L, text = "hesitate", definition = "pause before doing something"),
        WordCard(id = 4L, text = "convince", definition = "make someone believe something"),
        WordCard(id = 5L, text = "renewable", definition = "able to be replaced naturally"),
    )

    @Test
    fun multipleChoiceAsksWordAndOffersDefinitionsIncludingAnswer() {
        val q = PracticeQuestionFactory.build(target, pool, PracticeMode.MULTIPLE_CHOICE, Random(0))
        assertEquals(InputKind.CHOICE, q.inputKind)
        assertEquals(target.definition, q.answer)
        assertTrue(q.promptText.contains("analyze"))
        assertTrue(q.answer in q.options)
        assertEquals(q.options.size, q.options.distinct().size)
        assertTrue(q.options.size in 2..PracticeQuestionFactory.CHOICE_OPTIONS)
    }

    @Test
    fun reverseChoiceAsksDefinitionAndOffersWordsIncludingAnswer() {
        val q = PracticeQuestionFactory.build(target, pool, PracticeMode.REVERSE_CHOICE, Random(0))
        assertEquals(InputKind.CHOICE, q.inputKind)
        assertEquals(target.text, q.answer)
        assertTrue(q.promptText.contains("examine in detail"))
        assertTrue(target.text in q.options)
    }

    @Test
    fun chineseMeaningChoiceShowsEnglishWordAndUniqueChineseExplanations() {
        val chineseTarget = target.copy(exampleTranslation = "仔细分析")
        val chinesePool = chinesePool()

        val q = PracticeQuestionFactory.build(
            chineseTarget,
            chinesePool,
            PracticeMode.CHINESE_MEANING_CHOICE,
            Random(0),
        )

        assertEquals(PracticeMode.CHINESE_MEANING_CHOICE, q.mode)
        assertEquals(InputKind.CHOICE, q.inputKind)
        assertEquals(chineseTarget.text, q.promptText)
        assertEquals(chineseTarget.exampleTranslation, q.answer)
        assertTrue(q.answer in q.options)
        assertEquals(PracticeQuestionFactory.CHOICE_OPTIONS, q.options.size)
        assertEquals(q.options.size, q.options.distinct().size)
    }

    @Test
    fun chineseReverseChoiceShowsChineseExplanationAndEnglishOptions() {
        val chineseTarget = target.copy(exampleTranslation = "仔细分析")
        val chinesePool = chinesePool()

        val q = PracticeQuestionFactory.build(
            chineseTarget,
            chinesePool,
            PracticeMode.CHINESE_REVERSE_CHOICE,
            Random(0),
        )

        assertEquals(PracticeMode.CHINESE_REVERSE_CHOICE, q.mode)
        assertEquals(InputKind.CHOICE, q.inputKind)
        assertEquals(chineseTarget.exampleTranslation, q.promptText)
        assertEquals(chineseTarget.text, q.answer)
        assertTrue(q.answer in q.options)
        assertEquals(PracticeQuestionFactory.CHOICE_OPTIONS, q.options.size)
        assertEquals(q.options.size, q.options.distinct().size)
    }

    @Test
    fun chineseChoiceFallsBackWhenChineseContextCannotFormFourChoices() {
        val chineseTarget = target.copy(exampleTranslation = "仔细分析")

        val q = PracticeQuestionFactory.build(
            chineseTarget,
            chinesePool().take(2),
            PracticeMode.CHINESE_MEANING_CHOICE,
            Random(0),
        )

        assertEquals(PracticeMode.MULTIPLE_CHOICE, q.mode)
        assertTrue(q.answer in q.options)
    }

    @Test
    fun typedRecallIsHearThenSpellWithDefinitionAndAudio() {
        val q = PracticeQuestionFactory.build(target, pool, PracticeMode.TYPED_RECALL, Random(0))
        assertEquals(InputKind.TEXT, q.inputKind)
        assertEquals(target.text, q.answer)
        assertEquals(target.text, q.audioWord)
        assertTrue(q.options.isEmpty())
        assertEquals(target.definition, q.promptText)
        assertEquals(target.partOfSpeech, q.subPrompt)
        assertFalse(q.subPrompt.contains(target.phonetic))
        assertEquals("", q.phonetic)
    }

    @Test
    fun typedRecallIncludesPhoneticWhenShowPhoneticEnabled() {
        val q = PracticeQuestionFactory.build(
            target,
            pool,
            PracticeMode.TYPED_RECALL,
            Random(0),
            showPhonetic = true,
        )
        assertEquals(target.phonetic, q.phonetic)
    }

    @Test
    fun clozeBlanksTargetWordInsideExampleCaseInsensitively() {
        val q = PracticeQuestionFactory.build(target, pool, PracticeMode.CLOZE, Random(0))
        assertEquals(PracticeMode.CLOZE, q.mode)
        assertEquals(InputKind.TEXT, q.inputKind)
        assertEquals(target.text, q.answer)
        assertFalse(q.promptText.contains("analyze", ignoreCase = true))
        assertTrue(q.promptText.contains(PracticeQuestionFactory.BLANK))
    }

    @Test
    fun clozeFallsBackToTypedRecallWhenExampleLacksWord() {
        val noExampleWord = target.copy(example = "They studied the results.")
        val q = PracticeQuestionFactory.build(noExampleWord, pool, PracticeMode.CLOZE, Random(0))
        assertEquals(PracticeMode.TYPED_RECALL, q.mode)
        assertEquals(noExampleWord.text, q.answer)
        assertEquals(noExampleWord.text, q.audioWord)
        assertEquals(noExampleWord.definition, q.promptText)
    }

    @Test
    fun listeningHidesWordTextAndCarriesAudioWord() {
        val q = PracticeQuestionFactory.build(target, pool, PracticeMode.LISTENING, Random(0))
        assertEquals(InputKind.CHOICE, q.inputKind)
        assertEquals(target.text, q.audioWord)
        assertFalse(q.promptText.contains("analyze"))
        assertTrue(target.definition in q.options)
    }

    @Test
    fun listeningClozeSpeaksFullExampleAndBlanksTarget() {
        val q = PracticeQuestionFactory.build(target, pool, PracticeMode.LISTENING_CLOZE, Random(0))
        assertEquals(PracticeMode.LISTENING_CLOZE, q.mode)
        assertEquals(InputKind.TEXT, q.inputKind)
        assertEquals(target.example, q.audioWord)
        assertEquals(target.text, q.answer)
        assertTrue(q.promptText.contains(PracticeQuestionFactory.BLANK))
        assertFalse(q.promptText.contains("analyze", ignoreCase = true))
        assertTrue(q.options.isEmpty())
    }

    @Test
    fun listeningClozeFallsBackToWordListeningWhenExampleLacksWord() {
        val noExampleWord = target.copy(example = "They studied the results.")
        val q = PracticeQuestionFactory.build(noExampleWord, pool, PracticeMode.LISTENING_CLOZE, Random(0))
        assertEquals(PracticeMode.LISTENING, q.mode)
        assertEquals(noExampleWord.text, q.audioWord)
        assertTrue(noExampleWord.definition in q.options)
    }

    @Test
    fun listeningMeaningSpeaksExampleAndOffersDefinitions() {
        val q = PracticeQuestionFactory.build(target, pool, PracticeMode.LISTENING_MEANING, Random(0))
        assertEquals(PracticeMode.LISTENING_MEANING, q.mode)
        assertEquals(InputKind.CHOICE, q.inputKind)
        assertEquals(target.example, q.audioWord)
        assertEquals("", q.promptText)
        assertEquals(target.definition, q.answer)
        assertTrue(target.definition in q.options)
    }

    @Test
    fun listeningMeaningFallsBackWhenExampleBlank() {
        val blankExample = target.copy(example = "")
        val q = PracticeQuestionFactory.build(blankExample, pool, PracticeMode.LISTENING_MEANING, Random(0))
        assertEquals(PracticeMode.LISTENING, q.mode)
        assertEquals(blankExample.text, q.audioWord)
    }

    @Test
    fun speakPromptsDefinitionAndExpectsSpokenWord() {
        val q = PracticeQuestionFactory.build(target, pool, PracticeMode.SPEAK, Random(0))
        assertEquals(PracticeMode.SPEAK, q.mode)
        assertEquals(InputKind.SPEECH, q.inputKind)
        assertEquals(target.definition, q.promptText)
        assertEquals(target.text, q.answer)
        assertEquals(target.text, q.audioWord)
        assertTrue(q.options.isEmpty())
    }

    @Test
    fun choiceDegradesGracefullyWithTinyDistractorPool() {
        val q = PracticeQuestionFactory.build(target, pool.take(1), PracticeMode.MULTIPLE_CHOICE, Random(0))
        assertTrue(target.definition in q.options)
        assertTrue(q.options.size in 1..2)
    }

    private fun chinesePool() = listOf(
        WordCard(id = 2L, text = "orbit", definition = "path", exampleTranslation = "围绕轨道"),
        WordCard(id = 3L, text = "hesitate", definition = "pause", exampleTranslation = "犹豫不决"),
        WordCard(id = 4L, text = "convince", definition = "persuade", exampleTranslation = "使人相信"),
        // Duplicate Chinese context must never appear as a second distractor.
        WordCard(id = 5L, text = "persuade", definition = "convince", exampleTranslation = "使人相信"),
    )
}

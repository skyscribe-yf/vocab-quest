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
    fun typedRecallIsHearThenSpellWithDefinitionAndAudio() {
        val q = PracticeQuestionFactory.build(target, pool, PracticeMode.TYPED_RECALL, Random(0))
        assertEquals(InputKind.TEXT, q.inputKind)
        assertEquals(target.text, q.answer)
        assertEquals(target.text, q.audioWord)
        assertTrue(q.options.isEmpty())
        assertEquals(target.definition, q.promptText)
        assertEquals(target.partOfSpeech, q.subPrompt)
        assertFalse(q.subPrompt.contains(target.phonetic))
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
    fun choiceDegradesGracefullyWithTinyDistractorPool() {
        val q = PracticeQuestionFactory.build(target, pool.take(1), PracticeMode.MULTIPLE_CHOICE, Random(0))
        assertTrue(target.definition in q.options)
        assertTrue(q.options.size in 1..2)
    }
}

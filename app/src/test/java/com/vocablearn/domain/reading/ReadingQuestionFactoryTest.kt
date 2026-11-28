package com.vocablearn.domain.reading

import com.vocablearn.domain.practice.PracticeMode
import com.vocablearn.domain.practice.PracticeQuestionFactory
import com.vocablearn.domain.practice.WordCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ReadingQuestionFactoryTest {

    private val analyze = WordCard(1, "analyze", "to study closely", example = "We analyze data.")
    private val evidence = WordCard(2, "evidence", "facts that show something is true")
    private val hypothesis = WordCard(3, "hypothesis", "a possible explanation")
    private val pool = listOf(
        WordCard(10, "orbit", "path around a star"),
        WordCard(11, "renewable", "able to be replaced"),
        WordCard(12, "hesitate", "pause before acting"),
    )

    private val passage = Passage(
        id = "science_lab",
        title = "The Science Lab",
        body = "Scientists analyze the evidence carefully. A clear hypothesis helps.",
        targetWords = listOf("analyze", "evidence", "hypothesis"),
    )

    @Test
    fun buildsUpToThreeQuestionsWithPassageCloze() {
        val qs = ReadingQuestionFactory.build(
            passage,
            listOf(analyze, evidence, hypothesis),
            pool,
            Random(0),
        )
        assertEquals(3, qs.size)
        assertEquals(PracticeMode.MULTIPLE_CHOICE, qs[0].mode)
        assertEquals(PracticeMode.CLOZE, qs[1].mode)
        assertTrue(qs[1].promptText.contains(PracticeQuestionFactory.BLANK))
        assertEquals(evidence.text, qs[1].answer)
        assertEquals(PracticeMode.REVERSE_CHOICE, qs[2].mode)
    }

    @Test
    fun emptyTargetsYieldNoQuestions() {
        assertTrue(ReadingQuestionFactory.build(passage, emptyList(), pool).isEmpty())
    }
}

package com.vocablearn.domain.practice

import com.vocablearn.domain.ReviewGrade
import org.junit.Assert.assertEquals
import org.junit.Test

class AnswerCheckTest {

    @Test
    fun exactMatchIgnoresCaseWhitespaceAndPunctuation() {
        assertEquals(AnswerCheck.Match.EXACT, AnswerCheck.match("  Analyze! ", "analyze"))
    }

    @Test
    fun singleTypoInLongWordIsClose() {
        assertEquals(AnswerCheck.Match.CLOSE, AnswerCheck.match("analyse", "analyze"))
        assertEquals(AnswerCheck.Match.CLOSE, AnswerCheck.match("hesitat", "hesitate"))
    }

    @Test
    fun shortWordsRequireExactAnswer() {
        assertEquals(AnswerCheck.Match.WRONG, AnswerCheck.match("cot", "cat"))
    }

    @Test
    fun unrelatedAnswerIsWrong() {
        assertEquals(AnswerCheck.Match.WRONG, AnswerCheck.match("orbit", "analyze"))
    }

    @Test
    fun emptyInputIsWrong() {
        assertEquals(AnswerCheck.Match.WRONG, AnswerCheck.match("   ", "analyze"))
    }

    @Test
    fun gradeMappingFollowsExactGoodCloseHardWrongAgain() {
        assertEquals(ReviewGrade.GOOD, PracticeGrading.gradeFor(AnswerCheck.Match.EXACT))
        assertEquals(ReviewGrade.HARD, PracticeGrading.gradeFor(AnswerCheck.Match.CLOSE))
        assertEquals(ReviewGrade.AGAIN, PracticeGrading.gradeFor(AnswerCheck.Match.WRONG))
    }

    @Test
    fun choiceGradeIsBinary() {
        assertEquals(ReviewGrade.GOOD, PracticeGrading.gradeForChoice(true))
        assertEquals(ReviewGrade.AGAIN, PracticeGrading.gradeForChoice(false))
    }
}

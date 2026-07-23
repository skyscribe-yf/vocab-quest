package com.vocablearn.domain.practice

import org.junit.Assert.assertEquals
import org.junit.Test

class SpeechMatchTest {

    @Test
    fun exactHypothesisWins() {
        assertEquals(
            AnswerCheck.Match.EXACT,
            SpeechMatch.match(listOf("noise", "analyze", "other"), "analyze"),
        )
    }

    @Test
    fun closeHypothesisBeatsWrong() {
        assertEquals(
            AnswerCheck.Match.CLOSE,
            SpeechMatch.match(listOf("analize", "banana"), "analyze"),
        )
    }

    @Test
    fun emptyHypothesesAreWrong() {
        assertEquals(AnswerCheck.Match.WRONG, SpeechMatch.match(emptyList(), "analyze"))
    }

    @Test
    fun normalizationMatchesTypedRecall() {
        assertEquals(
            AnswerCheck.Match.EXACT,
            SpeechMatch.match(listOf(" Analyze! "), "analyze"),
        )
    }
}

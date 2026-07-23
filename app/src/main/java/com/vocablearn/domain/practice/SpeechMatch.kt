package com.vocablearn.domain.practice

/**
 * Best-of-N speech hypothesis matching for [PracticeMode.SPEAK].
 * Reuses [AnswerCheck] normalization / fuzzy rules so domain stays Android-free.
 *
 * // ponytail: device ASR availability and accent variance vary widely; UI must
 * // fall back to typed recall when recognition is unavailable.
 */
object SpeechMatch {
    fun match(hypotheses: List<String>, expected: String): AnswerCheck.Match {
        if (hypotheses.isEmpty()) return AnswerCheck.Match.WRONG
        return hypotheses
            .map { AnswerCheck.match(it, expected) }
            .minBy { it.ordinal }
    }
}

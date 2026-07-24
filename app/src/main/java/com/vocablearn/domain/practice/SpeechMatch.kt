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

    /**
     * Stable coaching key for a [AnswerCheck.Match] outcome, or `null` when no coaching is
     * needed (EXACT). Kept as a domain enum — not an English literal — so the UI can localize
     * via `LocalizedLabels` / `R.string` (EN + zh-CN).
     */
    fun coachingHintFor(match: AnswerCheck.Match): SpeechCoachingHint? = when (match) {
        AnswerCheck.Match.EXACT -> null
        AnswerCheck.Match.CLOSE -> SpeechCoachingHint.CLOSE
        AnswerCheck.Match.WRONG -> SpeechCoachingHint.WRONG
    }
}

/** Short, child-friendly coaching keys shown on [PracticeMode.SPEAK] miss / near-miss. */
enum class SpeechCoachingHint { CLOSE, WRONG }

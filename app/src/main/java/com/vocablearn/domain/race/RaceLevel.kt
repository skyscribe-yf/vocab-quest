package com.vocablearn.domain.race

import com.vocablearn.domain.practice.PracticeMode
import kotlinx.serialization.Serializable

/**
 * Host-selected race difficulty. Controls prompt format and answer timer only —
 * each player still draws vocabulary from their own learner progress.
 */
@Serializable
enum class RaceLevel(
    val secondsPerQuestion: Int,
    val modes: List<PracticeMode>,
) {
    EASY(
        secondsPerQuestion = 20,
        modes = listOf(PracticeMode.MULTIPLE_CHOICE),
    ),
    MEDIUM(
        secondsPerQuestion = 15,
        modes = listOf(PracticeMode.REVERSE_CHOICE, PracticeMode.LISTENING),
    ),
    HARD(
        secondsPerQuestion = 18,
        modes = listOf(PracticeMode.CLOZE, PracticeMode.TYPED_RECALL),
    ),
    SUPER_HARD(
        secondsPerQuestion = 12,
        modes = listOf(PracticeMode.TYPED_RECALL),
    ),
    ;

    /** Super Hard hides the definition and relies on audio; falls back to typed recall with definition. */
    val hideDefinition: Boolean get() = this == SUPER_HARD
}

object RaceRules {
    const val MIN_PLAYERS = 2
    const val MAX_PLAYERS = 4
    const val QUESTION_COUNT = 10
    const val COUNTDOWN_SECONDS = 3
    /** Milliseconds allowed to rejoin after a mid-race disconnect before DNF. */
    const val RECONNECT_WINDOW_MS = 15_000L
    /** Max points awarded for a correct answer answered instantly. */
    const val MAX_POINTS_PER_QUESTION = 1_000

    fun isValidPlayerCount(count: Int): Boolean = count in MIN_PLAYERS..MAX_PLAYERS
}

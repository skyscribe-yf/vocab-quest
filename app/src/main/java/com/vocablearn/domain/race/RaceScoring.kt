package com.vocablearn.domain.race

import kotlinx.serialization.Serializable

@Serializable
enum class RacePhase {
    LOBBY,
    COUNTDOWN,
    QUESTION,
    BETWEEN_QUESTIONS,
    RESULTS,
    CANCELLED,
}

@Serializable
enum class RacePlayerStatus {
    JOINED,
    READY,
    PLAYING,
    DISCONNECTED,
    DNF,
    FINISHED,
}

/**
 * Race score for one answered question. Speed affects only competition points —
 * never SM-2 grade or XP.
 */
object RaceScoring {
    /**
     * Points for a correct answer based on remaining time fraction.
     * Wrong / timeout / unanswered → 0.
     */
    fun pointsFor(
        correct: Boolean,
        elapsedMs: Long,
        timeLimitMs: Long,
        maxPoints: Int = RaceRules.MAX_POINTS_PER_QUESTION,
    ): Int {
        if (!correct || timeLimitMs <= 0L) return 0
        val clamped = elapsedMs.coerceIn(0L, timeLimitMs)
        val remaining = (timeLimitMs - clamped).toDouble() / timeLimitMs.toDouble()
        return (maxPoints * remaining).toInt().coerceIn(0, maxPoints)
    }

    /** Stable ranking: higher score first, then fewer DNFs, then lexicographic learnerSyncId. */
    fun rank(players: List<RaceStanding>): List<RaceStanding> =
        players.sortedWith(
            compareByDescending<RaceStanding> { it.totalPoints }
                .thenBy { if (it.status == RacePlayerStatus.DNF) 1 else 0 }
                .thenBy { it.learnerSyncId },
        )
}

@Serializable
data class RaceStanding(
    val deviceId: String,
    val learnerSyncId: String,
    val displayName: String,
    val totalPoints: Int = 0,
    val correctCount: Int = 0,
    val status: RacePlayerStatus = RacePlayerStatus.JOINED,
)

@Serializable
data class RaceAnswerReport(
    val raceId: String,
    val questionIndex: Int,
    val deviceId: String,
    val learnerSyncId: String,
    val correct: Boolean,
    val elapsedMs: Long,
    val points: Int,
)

@Serializable
data class RaceSummary(
    val raceId: String,
    val level: RaceLevel,
    val startedAt: Long,
    val finishedAt: Long,
    val standings: List<RaceStanding>,
)

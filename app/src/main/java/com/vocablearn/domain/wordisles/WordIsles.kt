package com.vocablearn.domain.wordisles

enum class WordIsland(
    val id: String,
    val displayName: String,
    val emoji: String,
    val unlockAtTotalStars: Int,
    val landmarkLabels: List<String>,
) {
    DEFINITION_DOCK(
        id = "definition_dock",
        displayName = "Definition Dock",
        emoji = "⚓",
        unlockAtTotalStars = 0,
        landmarkLabels = listOf("Clue Lighthouse", "Dictionary Dock", "Meaning Map"),
    ),
    SYNONYM_SHORE(
        id = "synonym_shore",
        displayName = "Synonym Shore",
        emoji = "🏖️",
        unlockAtTotalStars = 3,
        landmarkLabels = listOf("Word-Twin Bridge", "Buddy Palm", "Matchmaker Market"),
    ),
    LISTENING_LAGOON(
        id = "listening_lagoon",
        displayName = "Listening Lagoon",
        emoji = "🐚",
        unlockAtTotalStars = 6,
        landmarkLabels = listOf("Echo Shell", "Soundwave Waterfall", "Listening Lookout"),
    ),
}

data class TrailAttempt(
    val questionCount: Int,
    val correctAnswers: Int,
    val isCompleted: Boolean,
)

/**
 * Deterministic Word Isles rules. Landmark restoration is cosmetic only: it never changes
 * review scheduling, question selection, XP, or island unlocking.
 */
object WordIsles {
    const val TRAIL_QUESTION_COUNT = 5

    val islands: List<WordIsland> = WordIsland.entries

    fun isValidTrailQuestionCount(questionCount: Int): Boolean =
        questionCount == TRAIL_QUESTION_COUNT

    fun starsEarned(attempt: TrailAttempt): Int {
        if (
            !attempt.isCompleted ||
            !isValidTrailQuestionCount(attempt.questionCount) ||
            attempt.correctAnswers !in 0..attempt.questionCount
        ) {
            return 0
        }

        return when (attempt.correctAnswers) {
            5 -> 3
            4 -> 2
            3 -> 1
            else -> 0
        }
    }

    fun availableIslands(totalStars: Int): List<WordIsland> {
        val nonNegativeTotalStars = totalStars.coerceAtLeast(0)
        return islands.filter { nonNegativeTotalStars >= it.unlockAtTotalStars }
    }

    fun restoredLandmarks(island: WordIsland, islandStars: Int): List<String> =
        island.landmarkLabels.take(
            when {
                islandStars >= 6 -> 3
                islandStars >= 3 -> 2
                islandStars >= 1 -> 1
                else -> 0
            },
        )
}

package com.vocablearn.domain.quest

import kotlinx.serialization.Serializable

/** A kind of quest measurable from the existing review log. */
@Serializable
enum class QuestType { REVIEW_COUNT, CORRECT_COUNT, NEW_WORDS, DECK_FOCUS }

/** One generated quest for a given day. */
@Serializable
data class DailyQuest(
    val slot: Int,
    val type: QuestType,
    val title: String,
    val emoji: String,
    val target: Int,
    val xpReward: Long,
    val deckId: Long? = null,
)

/** Persisted snapshot that keeps mutable goal/deck inputs from reshuffling today's quests. */
@Serializable
data class DailyQuestLineup(
    val epochDay: Int,
    val quests: List<DailyQuest>,
) {
    companion object {
        fun resolve(
            epochDay: Int,
            cached: DailyQuestLineup?,
            candidate: List<DailyQuest>,
        ): DailyQuestLineup =
            if (cached?.epochDay == epochDay) cached
            else DailyQuestLineup(epochDay = epochDay, quests = candidate)
    }
}

/** A quest paired with today's measured progress. */
data class QuestProgress(
    val quest: DailyQuest,
    val done: Int,
) {
    val fraction: Float =
        if (quest.target <= 0) 1f
        else (done.toFloat() / quest.target).coerceIn(0f, 1f)

    val complete: Boolean = done >= quest.target
}

/** Snapshot of today's activity used to evaluate quest progress. */
data class DailyStats(
    val reviews: Int,
    val correct: Int,
    val newWords: Int,
    val perDeckReviews: Map<Long, Int>,
)

/** Minimal deck data needed to generate a deck-focused quest. */
data class DeckRef(
    val id: Long,
    val name: String,
)

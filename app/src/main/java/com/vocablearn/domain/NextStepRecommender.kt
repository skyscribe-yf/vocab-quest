package com.vocablearn.domain

/** A "what should I do next" recommendation driven by the forgetting curve. */
data class NextStep(
    val action: Action,
    val title: String,
    val detail: String,
    val count: Int,
    /** Lower = higher priority. Drives dashboard ordering. */
    val priority: Int,
) {
    enum class Action { REVIEW_DUE, LEARN_NEW, ALL_CAUGHT_UP, EXPLORE, STREAK_AT_RISK }
}

object NextStepRecommender {

    /**
     * Decide what the learner should do next. Priority order:
     *  1. Due reviews protect the streak and the forgetting curve — always first.
     *  2. Streak at risk takes priority over learning new words.
     *  3. New words grow the known pool once reviews are clear.
     *  4. Otherwise the learner is ahead of schedule — suggest exploration.
     */
    fun recommend(
        dueReviews: Int,
        newAvailable: Int,
        nextDueAt: Long?,
        now: Long,
        isStreakAtRisk: Boolean = false,
    ): NextStep {
        if (dueReviews > 0) {
            return NextStep(
                action = NextStep.Action.REVIEW_DUE,
                title = "Review $dueReviews ${plural(dueReviews, "word", "words")}",
                detail = "Keep your streak alive — these are due now.",
                count = dueReviews,
                priority = 0,
            )
        }
        if (isStreakAtRisk) {
            val newCount = minOf(newAvailable, 10)
            return NextStep(
                action = NextStep.Action.STREAK_AT_RISK,
                title = "Streak at risk! 🔥",
                detail = "Review any word before midnight to keep your ${newCount}-day streak.",
                count = newCount,
                priority = 0,
            )
        }
        if (newAvailable > 0) {
            val take = minOf(newAvailable, 10)
            return NextStep(
                action = NextStep.Action.LEARN_NEW,
                title = "Learn $take new ${plural(take, "word", "words")}",
                detail = "You're all caught up — grow your vocabulary.",
                count = take,
                priority = 1,
            )
        }
        val nextHint = nextDueAt?.let { msToHuman(it - now) }
        return if (nextHint != null) {
            NextStep(
                action = NextStep.Action.ALL_CAUGHT_UP,
                title = "All caught up! 🎉",
                detail = "Next review $nextHint. Explore or scan new words meanwhile.",
                count = 0,
                priority = 2,
            )
        } else {
            NextStep(
                action = NextStep.Action.EXPLORE,
                title = "Explore the library",
                detail = "No reviews scheduled. Browse or import words to start learning.",
                count = 0,
                priority = 3,
            )
        }
    }

    private fun plural(n: Int, one: String, many: String) = if (n == 1) one else many

    private fun msToHuman(ms: Long): String {
        if (ms <= 0) return "now"
        val hours = ms / 3_600_000L
        return when {
            hours < 1 -> "in ${ms / 60_000L} min"
            hours < 24 -> "in $hours h"
            else -> "in ${hours / 24} d"
        }
    }
}

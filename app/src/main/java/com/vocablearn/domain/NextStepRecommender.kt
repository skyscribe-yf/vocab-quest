package com.vocablearn.domain

/**
 * A "what should I do next" recommendation driven by the forgetting curve.
 * Carries data only — `ui/i18n/LocalizedLabels.kt` turns [action] and [count] into copy.
 */
data class NextStep(
    val action: Action,
    val count: Int,
    /** Lower = higher priority. Drives dashboard ordering. */
    val priority: Int,
    /** Absolute time (ms) of the next scheduled review, if any. The UI formats it locally. */
    val nextDueAt: Long? = null,
) {
    enum class Action { REVIEW_DUE, LEARN_NEW, ALL_CAUGHT_UP, EXPLORE, STREAK_AT_RISK }
}

object NextStepRecommender {

    /**
     * Decide what the learner should do next. Priority order:
     *  1. Due reviews protect the streak and the forgetting curve — always first.
     *  2. Streak at risk takes priority over learning new words.
     *  3. New words grow the known pool once reviews are clear.
     *  4. Otherwise the learner is ahead of schedule — surface the next due time, or suggest
     *     exploration when nothing is scheduled.
     */
    fun recommend(
        dueReviews: Int,
        newAvailable: Int,
        nextDueAt: Long?,
        isStreakAtRisk: Boolean = false,
    ): NextStep {
        if (dueReviews > 0) {
            return NextStep(
                action = NextStep.Action.REVIEW_DUE,
                count = dueReviews,
                priority = 0,
                nextDueAt = nextDueAt,
            )
        }
        if (isStreakAtRisk) {
            return NextStep(
                action = NextStep.Action.STREAK_AT_RISK,
                count = minOf(newAvailable, 10),
                priority = 0,
                nextDueAt = nextDueAt,
            )
        }
        if (newAvailable > 0) {
            return NextStep(
                action = NextStep.Action.LEARN_NEW,
                count = minOf(newAvailable, 10),
                priority = 1,
                nextDueAt = nextDueAt,
            )
        }
        return if (nextDueAt != null) {
            NextStep(
                action = NextStep.Action.ALL_CAUGHT_UP,
                count = 0,
                priority = 2,
                nextDueAt = nextDueAt,
            )
        } else {
            NextStep(
                action = NextStep.Action.EXPLORE,
                count = 0,
                priority = 3,
            )
        }
    }
}

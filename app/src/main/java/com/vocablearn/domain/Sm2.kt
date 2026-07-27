package com.vocablearn.domain

import com.vocablearn.data.local.UserWordProgressEntity
import com.vocablearn.domain.practice.ModeXp
import com.vocablearn.domain.practice.PracticeMode
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/** SM-2 review grade, mapped to the 0..5 quality scale the algorithm expects. */
enum class ReviewGrade(val quality: Int, val label: String) {
    AGAIN(0, "Again"),
    HARD(3, "Hard"),
    GOOD(4, "Good"),
    EASY(5, "Easy");

    val correct: Boolean get() = quality >= 3
}

/** Result of scheduling one review: the updated progress plus the XP earned. */
data class SchedulingResult(
    val progress: UserWordProgressEntity,
    val xpEarned: Long,
    /** Human-readable hint, e.g. "Next review in 3 days". */
    val nextHint: String,
)

object Sm2 {
    private const val DAY_MS = 86_400_000L
    private const val MIN_EASE = 1.3

    /**
     * Apply one SM-2 review to [current] (create a fresh row if null) with [grade],
     * scheduling the next due time from [now]. Returns the updated progress row.
     *
     * SM-2 (SuperMemo 2) — the classic spaced-repetition algorithm that models the
     * forgetting curve by widening review intervals as a word is recalled correctly.
     */
    fun schedule(current: UserWordProgressEntity?, userId: Long, wordId: Long, grade: ReviewGrade, now: Long): UserWordProgressEntity {
        val p = (current ?: UserWordProgressEntity(userId = userId, wordId = wordId)).let {
            // copy so callers keep a stable input
            it.copy()
        }
        val q = grade.quality

        p.totalReviews += 1
        if (grade.correct) p.correctReviews += 1

        if (q < 3) {
            // Lapse: forget and relearn from scratch, but keep the ease drop.
            p.repetitions = 0
            p.intervalDays = 1
            p.lapses += 1
            p.state = UserWordProgressEntity.STATE_RELEARNING
        } else {
            when (p.repetitions) {
                0 -> p.intervalDays = 1
                1 -> p.intervalDays = 6
                else -> p.intervalDays = (p.intervalDays * p.easeFactor).roundToInt()
            }
            p.repetitions += 1
            p.state = UserWordProgressEntity.STATE_REVIEW
        }

        // Ease factor update — quality 5 leaves it ~unchanged, failures shrink it (floored at 1.3).
        p.easeFactor = max(MIN_EASE, p.easeFactor + 0.1 - (5 - q) * (0.08 + (5 - q) * 0.02))
        // A "Hard" (q=3) review bumps the interval down a touch so hard words come back sooner.
        if (q == 3 && p.intervalDays > 1) p.intervalDays = max(1, (p.intervalDays * 0.8).roundToInt())
        // An "Easy" (q=5) review gets a small bonus so easy words space out faster.
        if (q == 5) p.intervalDays = (p.intervalDays * 1.3).roundToInt()

        p.lastReviewedAt = now
        p.dueAt = now + p.intervalDays * DAY_MS
        return p
    }

    fun nextHint(intervalDays: Int): String = when {
        intervalDays <= 0 -> "Next review today"
        intervalDays == 1 -> "Next review tomorrow"
        intervalDays < 7 -> "Next review in $intervalDays days"
        intervalDays < 30 -> "Next review in ${(intervalDays / 7.0).roundToInt()} weeks"
        else -> "Next review in ${(intervalDays / 30.0).roundToInt()} months"
    }
}

/** XP rules — the reward economy that keeps the game loop moving. */
object Xp {
    const val NEW_WORD_LEARNED = 10L
    const val REVIEW_CORRECT = 5L
    const val REVIEW_HARD = 3L
    const val REVIEW_AGAIN = 1L // participation
    const val PERFECT_SESSION = 25L      // every card in a session graded Good/Easy
    const val STREAK_DAY_BONUS = 15L
    const val DAILY_GOAL_BONUS = 20L
    const val ACHIEVEMENT_UNLOCK = 30L
    const val QUEST_COMPLETE = 15L
    const val QUEST_COMBO = 30L

    /**
     * XP for one graded review. [mode] is a session-only multiplier (design §P3
     * mode-weighted XP): production / deeper practice modes pay slightly more than early
     * recognition modes. It never touches [Sm2.schedule] — the forgetting curve is untouched.
     * Omit [mode] (or pass null) for call sites that don't know the practice mode; they keep
     * the base rate, same as before this weighting existed.
     *
     * Uses `ceil` (not `round`) for the weighted conversion: with an integer [base] and a
     * weight strictly > 1.0, `base * weight` is never <= `base`, so `ceil` always lands on an
     * integer strictly greater than `base` — a production award can never collapse onto its
     * recognition counterpart (e.g. AGAIN: base 1 * 1.2 = 1.2 -> rounds to 1 but ceils to 2).
     */
    fun forGrade(grade: ReviewGrade, isNew: Boolean, mode: PracticeMode? = null): Long {
        val base = when {
            isNew && grade.correct -> NEW_WORD_LEARNED
            grade == ReviewGrade.AGAIN -> REVIEW_AGAIN
            grade == ReviewGrade.HARD -> REVIEW_HARD
            grade.correct -> REVIEW_CORRECT
            else -> REVIEW_AGAIN
        }
        return ceil(base * ModeXp.weightFor(mode)).toLong().coerceAtLeast(1L)
    }
}
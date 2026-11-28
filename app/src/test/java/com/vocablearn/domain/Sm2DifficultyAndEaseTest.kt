package com.vocablearn.domain

import com.vocablearn.data.local.UserWordProgressEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Covers the two scheduler behaviours that make the vocabulary's intrinsic difficulty and the
 * EASY grade do real work:
 *
 * - `difficulty` seeds a new word's ease factor (it used to be stored but never read).
 * - `ReviewGrade.EASY` is reachable, so SM-2's quality-5 interval bonus is no longer dead code.
 */
class Sm2DifficultyAndEaseTest {

    @Test
    fun `harder words start with a lower ease factor`() {
        val easy = Sm2.initialEaseFactor(1)
        val neutral = Sm2.initialEaseFactor(3)
        val hard = Sm2.initialEaseFactor(5)

        assertTrue("easy ($easy) should exceed neutral ($neutral)", easy > neutral)
        assertTrue("neutral ($neutral) should exceed hard ($hard)", neutral > hard)
        assertEquals(Sm2.DEFAULT_EASE_FACTOR, neutral, 1e-9)
    }

    @Test
    fun `unknown or out-of-range difficulty falls back to the default ease`() {
        assertEquals(Sm2.DEFAULT_EASE_FACTOR, Sm2.initialEaseFactor(null), 1e-9)
        assertEquals(Sm2.DEFAULT_EASE_FACTOR, Sm2.initialEaseFactor(0), 1e-9)
        assertEquals(Sm2.DEFAULT_EASE_FACTOR, Sm2.initialEaseFactor(6), 1e-9)
    }

    @Test
    fun `a new hard word gets a shorter interval than a new easy word`() {
        val now = 1_000_000_000L

        // SM-2 fixes the first two intervals (1 day, then 6 days) regardless of ease; the ease
        // factor only starts widening intervals from the third successful review onward.
        fun thirdInterval(difficulty: Int): Int {
            var progress: UserWordProgressEntity? = null
            repeat(3) {
                progress = Sm2.schedule(progress, 1, 10, ReviewGrade.GOOD, now, difficulty)
            }
            return progress!!.intervalDays
        }

        assertTrue(
            "a hard word (${thirdInterval(5)}d) should be rescheduled sooner than an easy one " +
                "(${thirdInterval(1)}d)",
            thirdInterval(5) < thirdInterval(1),
        )
    }

    @Test
    fun `difficulty never overrides an established ease for an existing word`() {
        val established = UserWordProgressEntity(
            userId = 1,
            wordId = 10,
            easeFactor = 3.2,
            intervalDays = 30,
            repetitions = 5,
            state = UserWordProgressEntity.STATE_REVIEW,
        )

        val result = Sm2.schedule(
            current = established,
            userId = 1,
            wordId = 10,
            grade = ReviewGrade.GOOD,
            now = 1_000_000_000L,
            difficulty = 5,
        )

        assertTrue("ease must only drift by the SM-2 delta", result.easeFactor > 2.9)
        assertTrue("ease must not be reset to the difficulty seed", result.easeFactor != Sm2.initialEaseFactor(5))
    }

    @Test
    fun `EASY widens the interval more than GOOD`() {
        val base = UserWordProgressEntity(
            userId = 1,
            wordId = 10,
            easeFactor = 2.5,
            intervalDays = 10,
            repetitions = 3,
            state = UserWordProgressEntity.STATE_REVIEW,
        )
        val now = 1_000_000_000L

        val good = Sm2.schedule(base.copy(), 1, 10, ReviewGrade.GOOD, now)
        val easy = Sm2.schedule(base.copy(), 1, 10, ReviewGrade.EASY, now)

        assertTrue(
            "EASY (${easy.intervalDays}d) should space wider than GOOD (${good.intervalDays}d)",
            easy.intervalDays > good.intervalDays,
        )
        assertTrue("EASY must not shrink ease", easy.easeFactor >= base.easeFactor)
    }

    @Test
    fun `mastered thresholds are stricter than merely entering review`() {
        assertTrue(Sm2.MASTERED_MIN_REPETITIONS >= 2)
        assertTrue(Sm2.MASTERED_MIN_INTERVAL_DAYS > 7)
    }
}

package com.vocablearn.domain

import com.vocablearn.data.local.UserWordProgressEntity
import org.junit.Assert.*
import org.junit.Test

class Sm2Test {

    @Test
    fun `new word graded GOOD becomes learning state with 1-day interval`() {
        val result = Sm2.schedule(null, userId = 1, wordId = 10, grade = ReviewGrade.GOOD, now = 1_000_000_000L)
        assertEquals(10, result.wordId)
        assertEquals(1, result.intervalDays)
        assertEquals(1, result.repetitions)
        assertEquals(UserWordProgressEntity.STATE_REVIEW, result.state)
        assertEquals(1_000_000_000L + 86_400_000L, result.dueAt)
    }

    @Test
    fun `new word graded AGAIN stays in relearning with 1-day interval`() {
        val result = Sm2.schedule(null, userId = 1, wordId = 10, grade = ReviewGrade.AGAIN, now = 1_000_000_000L)
        assertEquals(0, result.repetitions)
        assertEquals(1, result.intervalDays)
        assertEquals(UserWordProgressEntity.STATE_RELEARNING, result.state)
        assertEquals(1, result.lapses)
    }

    @Test
    fun `lapse resets repetitions and shrinks ease factor`() {
        val current = UserWordProgressEntity(
            userId = 1, wordId = 10,
            easeFactor = 2.5, intervalDays = 10, repetitions = 3,
            state = UserWordProgressEntity.STATE_REVIEW
        )
        val result = Sm2.schedule(current, userId = 1, wordId = 10, grade = ReviewGrade.AGAIN, now = 1_000_000_000L)
        assertEquals(0, result.repetitions)
        assertEquals(1, result.intervalDays)
        assertEquals(UserWordProgressEntity.STATE_RELEARNING, result.state)
        assertTrue(result.easeFactor < 2.5)
        assertTrue(result.easeFactor >= 1.3)
    }

    @Test
    fun `second correct review sets 6-day interval`() {
        val current = UserWordProgressEntity(
            userId = 1, wordId = 10,
            easeFactor = 2.5, intervalDays = 1, repetitions = 1,
            state = UserWordProgressEntity.STATE_REVIEW
        )
        val result = Sm2.schedule(current, userId = 1, wordId = 10, grade = ReviewGrade.GOOD, now = 1_000_000_000L)
        assertEquals(6, result.intervalDays)
        assertEquals(2, result.repetitions)
    }

    @Test
    fun `third correct review multiplies interval by ease factor`() {
        val current = UserWordProgressEntity(
            userId = 1, wordId = 10,
            easeFactor = 2.5, intervalDays = 6, repetitions = 2,
            state = UserWordProgressEntity.STATE_REVIEW
        )
        val result = Sm2.schedule(current, userId = 1, wordId = 10, grade = ReviewGrade.GOOD, now = 1_000_000_000L)
        assertEquals(15, result.intervalDays) // 6 * 2.5 = 15
        assertEquals(3, result.repetitions)
    }

    @Test
    fun `HARD grade on interval greater than 1 shrinks interval by 20 percent`() {
        val current = UserWordProgressEntity(
            userId = 1, wordId = 10,
            easeFactor = 2.5, intervalDays = 10, repetitions = 2,
            state = UserWordProgressEntity.STATE_REVIEW
        )
        val result = Sm2.schedule(current, userId = 1, wordId = 10, grade = ReviewGrade.HARD, now = 1_000_000_000L)
        assertEquals(20, result.intervalDays) // standard: 10*2.5=25, HARD: 25*0.8=20
    }

    @Test
    fun `EASY grade gets 30 percent interval bonus`() {
        val current = UserWordProgressEntity(
            userId = 1, wordId = 10,
            easeFactor = 2.5, intervalDays = 10, repetitions = 2,
            state = UserWordProgressEntity.STATE_REVIEW
        )
        val result = Sm2.schedule(current, userId = 1, wordId = 10, grade = ReviewGrade.EASY, now = 1_000_000_000L)
        assertEquals(33, result.intervalDays) // standard: 10*2.5=25, EASY bonus: 25*1.3=33
    }

    @Test
    fun `ease factor never drops below 1_3`() {
        val current = UserWordProgressEntity(
            userId = 1, wordId = 10,
            easeFactor = 1.3, intervalDays = 1, repetitions = 1,
            state = UserWordProgressEntity.STATE_REVIEW
        )
        val result = Sm2.schedule(current, userId = 1, wordId = 10, grade = ReviewGrade.AGAIN, now = 1_000_000_000L)
        assertEquals(1.3, result.easeFactor, 0.001)
    }

    @Test
    fun `totalReviews increments every call`() {
        val current = UserWordProgressEntity(
            userId = 1, wordId = 10,
            easeFactor = 2.5, intervalDays = 5, repetitions = 2, totalReviews = 10,
            state = UserWordProgressEntity.STATE_REVIEW
        )
        val result = Sm2.schedule(current, userId = 1, wordId = 10, grade = ReviewGrade.GOOD, now = 1_000_000_000L)
        assertEquals(11, result.totalReviews)
    }

    @Test
    fun `correctReviews increments only on correct grades`() {
        val current = UserWordProgressEntity(
            userId = 1, wordId = 10,
            easeFactor = 2.5, intervalDays = 5, repetitions = 2, totalReviews = 5, correctReviews = 4,
            state = UserWordProgressEntity.STATE_REVIEW
        )
        val result = Sm2.schedule(current, userId = 1, wordId = 10, grade = ReviewGrade.AGAIN, now = 1_000_000_000L)
        assertEquals(6, result.totalReviews)
        assertEquals(4, result.correctReviews)
    }

    @Test
    fun `nextHint returns human-readable intervals`() {
        assertEquals("Next review tomorrow", Sm2.nextHint(1))
        assertEquals("Next review in 3 days", Sm2.nextHint(3))
        assertEquals("Next review in 2 weeks", Sm2.nextHint(14))
        assertEquals("Next review in 2 months", Sm2.nextHint(60))
    }
}

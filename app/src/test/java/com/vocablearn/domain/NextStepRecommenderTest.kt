package com.vocablearn.domain

import org.junit.Assert.*
import org.junit.Test

class NextStepRecommenderTest {

    @Test
    fun `due reviews are highest priority`() {
        val result = NextStepRecommender.recommend(dueReviews = 5, newAvailable = 100, nextDueAt = null)
        assertEquals(NextStep.Action.REVIEW_DUE, result.action)
        assertEquals(5, result.count)
        assertEquals(0, result.priority)
    }

    @Test
    fun `no due reviews suggests learning new words`() {
        val result = NextStepRecommender.recommend(dueReviews = 0, newAvailable = 50, nextDueAt = null)
        assertEquals(NextStep.Action.LEARN_NEW, result.action)
        assertEquals(10, result.count) // capped at 10
        assertEquals(1, result.priority)
    }

    @Test
    fun `single new word is not capped and keeps its count`() {
        val result = NextStepRecommender.recommend(dueReviews = 0, newAvailable = 1, nextDueAt = null)
        assertEquals(NextStep.Action.LEARN_NEW, result.action)
        assertEquals(1, result.count)
    }

    @Test
    fun `no new words available suggests all caught up with next due passthrough`() {
        val nextDueMs = 1_000L + 3_600_000L // 1 hour after `now`
        val result = NextStepRecommender.recommend(dueReviews = 0, newAvailable = 0, nextDueAt = nextDueMs)
        assertEquals(NextStep.Action.ALL_CAUGHT_UP, result.action)
        assertEquals(0, result.count)
        assertEquals(2, result.priority)
        assertEquals(nextDueMs, result.nextDueAt)
    }

    @Test
    fun `no words seen at all suggests explore`() {
        val result = NextStepRecommender.recommend(dueReviews = 0, newAvailable = 0, nextDueAt = null)
        assertEquals(NextStep.Action.EXPLORE, result.action)
        assertEquals(0, result.count)
        assertEquals(3, result.priority)
        assertNull(result.nextDueAt)
    }

    @Test
    fun `streak at risk with no due words returns STREAK_AT_RISK`() {
        val result = NextStepRecommender.recommend(dueReviews = 0, newAvailable = 5, nextDueAt = null, isStreakAtRisk = true)
        assertEquals(NextStep.Action.STREAK_AT_RISK, result.action)
        assertEquals(5, result.count)
        assertEquals(0, result.priority)
    }

    @Test
    fun `streak at risk count is capped at 10`() {
        val result = NextStepRecommender.recommend(dueReviews = 0, newAvailable = 42, nextDueAt = null, isStreakAtRisk = true)
        assertEquals(NextStep.Action.STREAK_AT_RISK, result.action)
        assertEquals(10, result.count)
    }

    @Test
    fun `streak at risk ignored when due reviews exist`() {
        val result = NextStepRecommender.recommend(dueReviews = 3, newAvailable = 5, nextDueAt = null, isStreakAtRisk = true)
        assertEquals(NextStep.Action.REVIEW_DUE, result.action)
        assertEquals(3, result.count)
    }
}

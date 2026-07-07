package com.vocablearn.domain

import org.junit.Assert.*
import org.junit.Test

class NextStepRecommenderTest {

    @Test
    fun `due reviews are highest priority`() {
        val result = NextStepRecommender.recommend(dueReviews = 5, newAvailable = 100, nextDueAt = null, now = 0L)
        assertEquals(NextStep.Action.REVIEW_DUE, result.action)
        assertEquals(5, result.count)
        assertEquals(0, result.priority)
    }

    @Test
    fun `no due reviews suggests learning new words`() {
        val result = NextStepRecommender.recommend(dueReviews = 0, newAvailable = 50, nextDueAt = null, now = 0L)
        assertEquals(NextStep.Action.LEARN_NEW, result.action)
        assertEquals(10, result.count) // capped at 10
    }

    @Test
    fun `no new words available suggests all caught up with next due hint`() {
        val nextDueMs = 3_600_000L // 1 hour from now
        val result = NextStepRecommender.recommend(dueReviews = 0, newAvailable = 0, nextDueAt = nextDueMs, now = 0L)
        assertEquals(NextStep.Action.ALL_CAUGHT_UP, result.action)
    }

    @Test
    fun `no words seen at all suggests explore`() {
        val result = NextStepRecommender.recommend(dueReviews = 0, newAvailable = 0, nextDueAt = null, now = 0L)
        assertEquals(NextStep.Action.EXPLORE, result.action)
    }

    @Test
    fun `streak at risk with no due words returns STREAK_AT_RISK`() {
        val result = NextStepRecommender.recommend(dueReviews = 0, newAvailable = 5, nextDueAt = null, now = 0L, isStreakAtRisk = true)
        assertEquals(NextStep.Action.STREAK_AT_RISK, result.action)
        assertTrue(result.title.contains("Streak"))
    }

    @Test
    fun `streak at risk ignored when due reviews exist`() {
        val result = NextStepRecommender.recommend(dueReviews = 3, newAvailable = 5, nextDueAt = null, now = 0L, isStreakAtRisk = true)
        assertEquals(NextStep.Action.REVIEW_DUE, result.action)
    }
}

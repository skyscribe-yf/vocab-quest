package com.vocablearn.domain

import org.junit.Assert.*
import org.junit.Test

class XpTest {

    @Test
    fun `new word correct earns 10 XP`() {
        assertEquals(10L, Xp.forGrade(ReviewGrade.GOOD, isNew = true))
        assertEquals(10L, Xp.forGrade(ReviewGrade.EASY, isNew = true))
    }

    @Test
    fun `new word wrong earns 1 XP`() {
        assertEquals(1L, Xp.forGrade(ReviewGrade.AGAIN, isNew = true))
    }

    @Test
    fun `new word HARD earns 10 XP (considered correct)`() {
        assertEquals(10L, Xp.forGrade(ReviewGrade.HARD, isNew = true))
    }

    @Test
    fun `review correct earns 5 XP`() {
        assertEquals(5L, Xp.forGrade(ReviewGrade.GOOD, isNew = false))
        assertEquals(5L, Xp.forGrade(ReviewGrade.EASY, isNew = false))
    }

    @Test
    fun `review HARD earns 3 XP`() {
        assertEquals(3L, Xp.forGrade(ReviewGrade.HARD, isNew = false))
    }

    @Test
    fun `review AGAIN earns 1 XP`() {
        assertEquals(1L, Xp.forGrade(ReviewGrade.AGAIN, isNew = false))
    }

    @Test
    fun `daily goal bonus is 20 XP`() {
        assertEquals(20L, Xp.DAILY_GOAL_BONUS)
    }

    @Test
    fun `quest completion is 15 XP`() {
        assertEquals(15L, Xp.QUEST_COMPLETE)
    }

    @Test
    fun `quest combo is 30 XP`() {
        assertEquals(30L, Xp.QUEST_COMBO)
    }
}

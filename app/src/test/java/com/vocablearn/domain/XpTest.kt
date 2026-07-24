package com.vocablearn.domain

import com.vocablearn.domain.practice.PracticeMode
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

    // Mode-weighted XP (design §P3): recognition modes keep the base rate; production /
    // deeper modes pay 1.2x. No mode (or unmapped mode) keeps the base rate too, so existing
    // call sites without a PracticeMode are unaffected.

    @Test
    fun `no mode passed keeps base review XP (default overload)`() {
        assertEquals(5L, Xp.forGrade(ReviewGrade.GOOD, isNew = false))
        assertEquals(10L, Xp.forGrade(ReviewGrade.GOOD, isNew = true))
    }

    @Test
    fun `recognition modes keep base review XP`() {
        for (mode in listOf(PracticeMode.MULTIPLE_CHOICE, PracticeMode.REVERSE_CHOICE, PracticeMode.LISTENING)) {
            assertEquals("mode=$mode", 5L, Xp.forGrade(ReviewGrade.GOOD, isNew = false, mode = mode))
        }
    }

    @Test
    fun `production modes pay 1_2x review XP`() {
        val productionModes = listOf(
            PracticeMode.TYPED_RECALL,
            PracticeMode.CLOZE,
            PracticeMode.SPEAK,
            PracticeMode.LISTENING_CLOZE,
            PracticeMode.LISTENING_MEANING,
        )
        for (mode in productionModes) {
            // base REVIEW_CORRECT (5) * 1.2 = 6
            assertEquals("mode=$mode", 6L, Xp.forGrade(ReviewGrade.GOOD, isNew = false, mode = mode))
        }
    }

    @Test
    fun `production modes weight HARD and AGAIN too, floored at 1 XP`() {
        // base REVIEW_HARD (3) * 1.2 = 3.6 -> rounds to 4
        assertEquals(4L, Xp.forGrade(ReviewGrade.HARD, isNew = false, mode = PracticeMode.SPEAK))
        // base REVIEW_AGAIN (1) * 1.2 = 1.2 -> rounds to 1, never zero
        assertEquals(1L, Xp.forGrade(ReviewGrade.AGAIN, isNew = false, mode = PracticeMode.SPEAK))
    }

    @Test
    fun `new word learned in a production mode pays 1_2x too`() {
        // base NEW_WORD_LEARNED (10) * 1.2 = 12
        assertEquals(12L, Xp.forGrade(ReviewGrade.GOOD, isNew = true, mode = PracticeMode.TYPED_RECALL))
    }
}

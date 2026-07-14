package com.vocablearn.domain.quest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyQuestTest {

    private fun quest(target: Int) = DailyQuest(
        slot = 0,
        type = QuestType.REVIEW_COUNT,
        title = "Practice",
        emoji = "⚔️",
        target = target,
        xpReward = 15L,
    )

    @Test
    fun `fraction is partial and incomplete below target`() {
        val progress = QuestProgress(quest(target = 10), done = 3)

        assertEquals(0.3f, progress.fraction, 0.001f)
        assertFalse(progress.complete)
    }

    @Test
    fun `fraction caps at one and completes at or above target`() {
        val exact = QuestProgress(quest(target = 10), done = 10)
        val over = QuestProgress(quest(target = 10), done = 14)

        assertEquals(1f, exact.fraction, 0.001f)
        assertTrue(exact.complete)
        assertEquals(1f, over.fraction, 0.001f)
        assertTrue(over.complete)
    }

    @Test
    fun `fraction floors at zero for negative progress`() {
        val progress = QuestProgress(quest(target = 10), done = -1)

        assertEquals(0f, progress.fraction, 0.001f)
        assertFalse(progress.complete)
    }

    @Test
    fun `non-positive target is complete with full fraction`() {
        val zero = QuestProgress(quest(target = 0), done = 0)
        val negative = QuestProgress(quest(target = -1), done = 0)

        assertTrue(zero.complete)
        assertEquals(1f, zero.fraction, 0.001f)
        assertTrue(negative.complete)
        assertEquals(1f, negative.fraction, 0.001f)
    }
}

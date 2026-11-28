package com.vocablearn.domain.reward

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class RewardEconomyTest {
    @Test
    fun `correct answer and session bonus are positive`() {
        assertTrue(RewardEconomy.starsForCorrectAnswer() > 0)
        assertTrue(RewardEconomy.starsForSessionBonus() > 0)
    }

    @Test
    fun `daily chest always grants some stars`() {
        repeat(50) {
            val loot = RewardEconomy.rollDailyChest(Random(it))
            assertTrue(loot.stars >= 1)
        }
    }

    @Test
    fun `boost pack prices are positive`() {
        BoostType.entries.forEach {
            assertTrue(RewardEconomy.boostPackPrice(it) > 0)
        }
    }

    @Test
    fun `flair catalog keys are unique`() {
        val keys = FlairFrame.entries.map { it.key } + FlairTitle.entries.map { it.key }
        assertEquals(keys.size, keys.toSet().size)
    }
}

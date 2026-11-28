package com.vocablearn.domain.reward

import org.junit.Assert.*
import org.junit.Test

class BoostRulesTest {
    @Test
    fun `xp boost doubles base xp when active`() {
        assertEquals(10L, BoostRules.applyXpBoost(5L, active = true))
        assertEquals(5L, BoostRules.applyXpBoost(5L, active = false))
    }

    @Test
    fun `streak preserved only when shield present`() {
        assertTrue(BoostRules.shouldPreserveStreakOnGap(hasShield = true))
        assertFalse(BoostRules.shouldPreserveStreakOnGap(hasShield = false))
    }
}

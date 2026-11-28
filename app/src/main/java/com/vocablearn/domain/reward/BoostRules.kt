package com.vocablearn.domain.reward

object BoostRules {
    const val XP_MULTIPLIER = 2L

    fun applyXpBoost(baseXp: Long, active: Boolean): Long =
        if (active) baseXp * XP_MULTIPLIER else baseXp

    fun shouldPreserveStreakOnGap(hasShield: Boolean): Boolean = hasShield
}

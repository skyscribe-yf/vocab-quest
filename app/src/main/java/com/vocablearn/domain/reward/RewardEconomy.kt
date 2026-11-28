package com.vocablearn.domain.reward

import kotlin.random.Random

object RewardEconomy {
    fun starsForCorrectAnswer(): Int = 2
    fun starsForSessionBonus(): Int = 5

    fun boostPackPrice(type: BoostType): Int = when (type) {
        BoostType.XP_BOOST -> 25
        BoostType.HINT_TOKEN -> 20
        BoostType.STREAK_SHIELD -> 35
    }

    fun rollDailyChest(random: Random): ChestLoot {
        val roll = random.nextInt(100)
        return when {
            roll < 5 -> ChestLoot(stars = 8, frameKey = FlairFrame.BRONZE.key)
            roll < 25 -> ChestLoot(stars = 6, boost = BoostType.HINT_TOKEN)
            roll < 40 -> ChestLoot(stars = 6, boost = BoostType.XP_BOOST)
            else -> ChestLoot(stars = 5)
        }
    }

    fun rollSessionChest(random: Random): ChestLoot {
        val roll = random.nextInt(100)
        return when {
            roll < 8 -> ChestLoot(stars = 10, boost = BoostType.STREAK_SHIELD)
            roll < 30 -> ChestLoot(stars = 8, boost = BoostType.XP_BOOST)
            else -> ChestLoot(stars = 6)
        }
    }

    /** Session chest eligibility: at least this many graded answers in the session. */
    const val SESSION_CHEST_MIN_ANSWERS = 3
    /** Rough chance gate — repository may still roll only when eligible. */
    const val SESSION_CHEST_CHANCE_PERCENT = 40
}

package com.vocablearn.domain.reward

enum class FlairFrame(val key: String, val label: String, val emoji: String, val priceStars: Int) {
    BRONZE("frame_bronze", "Bronze Frame", "🟤", 40),
    SILVER("frame_silver", "Silver Frame", "⚪", 80),
    GOLD("frame_gold", "Gold Frame", "🟡", 120),
    RAINBOW("frame_rainbow", "Rainbow Frame", "🌈", 200),
}

enum class FlairTitle(val key: String, val label: String, val priceStars: Int) {
    WORD_SCOUT("title_word_scout", "Word Scout", 50),
    ISLE_HOPPER("title_isle_hopper", "Isle Hopper", 90),
    STREAK_STAR("title_streak_star", "Streak Star", 110),
    QUEST_CHAMP("title_quest_champ", "Quest Champ", 150),
}

enum class StarSource {
    REVIEW_CORRECT, SESSION_BONUS, DAILY_CHEST, SESSION_CHEST,
    QUEST_BONUS, SHOP_SPEND, SHOP_BUY_BOOST,
}

enum class ChestKind { DAILY, SESSION }

data class ChestLoot(
    val stars: Int,
    val boost: BoostType? = null,
    val frameKey: String? = null,
    val titleKey: String? = null,
)

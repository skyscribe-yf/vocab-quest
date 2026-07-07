package com.vocablearn.domain

enum class Badge(
    val key: String,
    val label: String,
    val emoji: String,
    val description: String,
) {
    FIRST_STEPS("first_review", "First Steps", "🐣", "Complete your first review"),
    HOT_STREAK("streak_3", "Hot Streak", "🔥", "3-day streak"),
    ON_FIRE("streak_7", "On Fire", "💥", "7-day streak"),
    UNSTOPPABLE("streak_30", "Unstoppable", "⭐", "30-day streak"),
    COLLECTOR("words_50", "Collector", "📚", "50 words learned"),
    PERFECT_DAY("perfect_session", "Perfect Day", "🎯", "All answers correct in a session"),
    CENTURION("xp_1000", "Centurion", "🏆", "Reach 1000 total XP"),
    ;

    companion object {
        fun fromKey(key: String): Badge? = entries.find { it.key == key }
    }
}

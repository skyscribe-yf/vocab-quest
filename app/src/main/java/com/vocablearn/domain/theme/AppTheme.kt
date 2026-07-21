package com.vocablearn.domain.theme

/**
 * Light chrome / Word Isles map themes. Unlock is driven by total Word Isles stars only;
 * themes never alter SM-2, XP, or trail question selection.
 */
enum class AppThemeId(val key: String) {
    SUNRISE("sunrise"),
    LAGOON("lagoon"),
    EMBER("ember"),
}

object AppThemeCatalog {
    const val LAGOON_AT = 3
    const val EMBER_AT = 6

    fun fromKey(key: String?): AppThemeId =
        AppThemeId.entries.find { it.key == key } ?: AppThemeId.SUNRISE

    fun isUnlocked(id: AppThemeId, totalWordIslesStars: Int): Boolean {
        val stars = totalWordIslesStars.coerceAtLeast(0)
        return when (id) {
            AppThemeId.SUNRISE -> true
            AppThemeId.LAGOON -> stars >= LAGOON_AT
            AppThemeId.EMBER -> stars >= EMBER_AT
        }
    }

    fun available(totalWordIslesStars: Int): List<AppThemeId> =
        AppThemeId.entries.filter { isUnlocked(it, totalWordIslesStars) }

    /** Clamp an equipped id to something legal for the learner's stars. */
    fun resolveEquipped(key: String?, totalWordIslesStars: Int): AppThemeId {
        val id = fromKey(key)
        return if (isUnlocked(id, totalWordIslesStars)) id else AppThemeId.SUNRISE
    }
}

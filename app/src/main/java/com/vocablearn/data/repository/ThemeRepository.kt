package com.vocablearn.data.repository

import com.vocablearn.data.local.IslandProgressEntity
import com.vocablearn.data.local.ThemeDao
import com.vocablearn.data.local.TrailDao
import com.vocablearn.data.local.UserThemePrefsEntity
import com.vocablearn.domain.theme.AppThemeCatalog
import com.vocablearn.domain.theme.AppThemeId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class ThemeUiState(
    val equipped: AppThemeId = AppThemeId.SUNRISE,
    val totalWordIslesStars: Int = 0,
    val unlocked: List<AppThemeId> = listOf(AppThemeId.SUNRISE),
)

@Singleton
class ThemeRepository @Inject constructor(
    private val themeDao: ThemeDao,
    private val trailDao: TrailDao,
) {
    fun observeThemeState(userId: Long): Flow<ThemeUiState> =
        combine(
            themeDao.observe(userId),
            trailDao.observeIslandProgress(userId),
        ) { prefs, progress ->
            val stars = sumStars(progress)
            val equipped = AppThemeCatalog.resolveEquipped(prefs?.themeKey, stars)
            ThemeUiState(
                equipped = equipped,
                totalWordIslesStars = stars,
                unlocked = AppThemeCatalog.available(stars),
            )
        }

    fun observeEquipped(userId: Long): Flow<AppThemeId> =
        observeThemeState(userId).map { it.equipped }

    /**
     * Equips [themeId] when unlocked for this learner's Word Isles stars.
     * Returns false if locked (no write). Unknown keys are treated as sunrise via catalog.
     */
    suspend fun equip(userId: Long, themeId: AppThemeId): Boolean {
        val stars = sumStars(trailDao.islandProgressForUser(userId))
        if (!AppThemeCatalog.isUnlocked(themeId, stars)) return false
        themeDao.upsert(UserThemePrefsEntity(userId = userId, themeKey = themeId.key))
        return true
    }

    /**
     * Ensures stored prefs match a legal theme. Rewrites to sunrise when unknown or locked.
     */
    suspend fun clampStored(userId: Long) {
        val stars = sumStars(trailDao.islandProgressForUser(userId))
        val current = themeDao.get(userId)
        val resolved = AppThemeCatalog.resolveEquipped(current?.themeKey, stars)
        if (current == null || current.themeKey != resolved.key) {
            themeDao.upsert(UserThemePrefsEntity(userId = userId, themeKey = resolved.key))
        }
    }

    private fun sumStars(progress: List<IslandProgressEntity>): Int =
        progress.sumOf { it.totalStars.toLong() }.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
}

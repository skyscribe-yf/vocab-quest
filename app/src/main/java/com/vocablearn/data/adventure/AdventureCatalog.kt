package com.vocablearn.data.adventure

import android.content.Context
import com.vocablearn.domain.adventure.AdventureSeason
import com.vocablearn.domain.adventure.AdventureValidator
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.Json

/**
 * Loads and validates the offline Season One catalog once. Broken assets surface as null so
 * free-play Word Isles remains available.
 */
@Singleton
class AdventureCatalog @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val json = Json { ignoreUnknownKeys = false }

    @Volatile
    private var cached: AdventureSeason? = null

    @Volatile
    private var loadFailed = false

    fun seasonOneOrNull(): AdventureSeason? {
        cached?.let { return it }
        if (loadFailed) return null
        return synchronized(this) {
            cached?.let { return it }
            if (loadFailed) return null
            try {
                val text = context.assets.open(ASSET_PATH).bufferedReader().use { it.readText() }
                val season = json.decodeFromString(AdventureSeason.serializer(), text)
                val validation = AdventureValidator.validate(season)
                if (!validation.isValid) {
                    loadFailed = true
                    null
                } else {
                    cached = season
                    season
                }
            } catch (_: Exception) {
                loadFailed = true
                null
            }
        }
    }

    companion object {
        const val SEASON_ONE_ID = "season_1"
        const val ASSET_PATH = "story/season_1.json"
    }
}

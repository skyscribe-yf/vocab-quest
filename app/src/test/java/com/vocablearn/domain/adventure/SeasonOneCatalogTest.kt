package com.vocablearn.domain.adventure

import kotlinx.serialization.json.Json
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SeasonOneCatalogTest {

    private val json = Json { ignoreUnknownKeys = false; isLenient = false }

    @Test
    fun `bundled season one catalog validates`() {
        val text = File("src/main/assets/story/season_1.json").readText()
        val season = json.decodeFromString(AdventureSeason.serializer(), text)
        val result = AdventureValidator.validate(season)
        assertTrue(result.errors.joinToString("\n"), result.isValid)
        assertTrue(season.episodes.size == 6)
        assertTrue(season.id == "season_1")
        assertTrue(season.title.contains("Lost Lexicon"))
    }
}

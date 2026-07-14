package com.vocablearn.domain.wordisles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WordIslesTest {

    @Test
    fun `only five-question trails are valid`() {
        assertFalse(WordIsles.isValidTrailQuestionCount(0))
        assertFalse(WordIsles.isValidTrailQuestionCount(4))
        assertTrue(WordIsles.isValidTrailQuestionCount(5))
        assertFalse(WordIsles.isValidTrailQuestionCount(6))
    }

    @Test
    fun `completed trail with five correct earns three stars`() {
        assertEquals(3, WordIsles.starsEarned(TrailAttempt(5, 5, isCompleted = true)))
    }

    @Test
    fun `completed trail with four correct earns two stars`() {
        assertEquals(2, WordIsles.starsEarned(TrailAttempt(5, 4, isCompleted = true)))
    }

    @Test
    fun `completed trail with three correct earns one star`() {
        assertEquals(1, WordIsles.starsEarned(TrailAttempt(5, 3, isCompleted = true)))
    }

    @Test
    fun `completed trail with up to two correct earns no stars`() {
        assertEquals(0, WordIsles.starsEarned(TrailAttempt(5, 0, isCompleted = true)))
        assertEquals(0, WordIsles.starsEarned(TrailAttempt(5, 2, isCompleted = true)))
    }

    @Test
    fun `incomplete or abandoned trail earns no stars`() {
        assertEquals(0, WordIsles.starsEarned(TrailAttempt(4, 4, isCompleted = true)))
        assertEquals(0, WordIsles.starsEarned(TrailAttempt(5, 5, isCompleted = false)))
    }

    @Test
    fun `islands are static and ordered by their unlock stars`() {
        assertEquals(
            listOf("definition_dock", "synonym_shore", "listening_lagoon"),
            WordIsles.islands.map(WordIsland::id),
        )
        assertEquals(listOf(0, 3, 6), WordIsles.islands.map(WordIsland::unlockAtTotalStars))
        assertTrue(WordIsles.islands.all { it.displayName.isNotBlank() && it.emoji.isNotBlank() })
        assertTrue(WordIsles.islands.all { it.landmarkLabels.size == 3 })
    }

    @Test
    fun `available islands change at cumulative star boundaries`() {
        assertEquals(listOf("definition_dock"), islandIdsAt(0))
        assertEquals(listOf("definition_dock"), islandIdsAt(2))
        assertEquals(listOf("definition_dock", "synonym_shore"), islandIdsAt(3))
        assertEquals(listOf("definition_dock", "synonym_shore"), islandIdsAt(5))
        assertEquals(
            listOf("definition_dock", "synonym_shore", "listening_lagoon"),
            islandIdsAt(6),
        )
    }

    @Test
    fun `landmarks restore from only an islands own stars`() {
        val island = WordIsland.DEFINITION_DOCK

        assertEquals(0, WordIsles.restoredLandmarks(island, 0).size)
        assertEquals(1, WordIsles.restoredLandmarks(island, 1).size)
        assertEquals(1, WordIsles.restoredLandmarks(island, 2).size)
        assertEquals(2, WordIsles.restoredLandmarks(island, 3).size)
        assertEquals(2, WordIsles.restoredLandmarks(island, 5).size)
        assertEquals(3, WordIsles.restoredLandmarks(island, 6).size)
    }

    private fun islandIdsAt(totalStars: Int): List<String> =
        WordIsles.availableIslands(totalStars).map(WordIsland::id)
}

package com.vocablearn.data.repository

import com.vocablearn.domain.adventure.AdventureProgressState
import org.junit.Assert.assertEquals
import org.junit.Test

class AdventureProgressMapperTest {

    @Test
    fun roundTripsProgressState() {
        val state = AdventureProgressState(
            seasonId = "season_1",
            currentEpisodeId = "ep1",
            currentNodeId = "ep1_prep",
            episodeStartedAt = 42L,
            completedNodeIds = setOf("ep1_start"),
            skippedNodeIds = setOf("ep1_discovery"),
            choiceFlags = setOf("helped_marina"),
            completedEpisodeIds = emptySet(),
            journalUnlocked = listOf("Dock note"),
        )

        val entity = AdventureProgressMapper.toEntity(userId = 7L, state = state, updatedAt = 99L)
        val restored = AdventureProgressMapper.toState(entity)

        assertEquals(7L, entity.userId)
        assertEquals(99L, entity.updatedAt)
        assertEquals(state, restored)
    }
}

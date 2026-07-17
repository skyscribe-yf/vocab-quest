package com.vocablearn.data.repository

import com.vocablearn.data.local.AdventureProgressEntity
import com.vocablearn.domain.adventure.AdventureProgressState
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal object AdventureProgressMapper {
    private val json = Json { ignoreUnknownKeys = false }

    fun toState(entity: AdventureProgressEntity): AdventureProgressState =
        AdventureProgressState(
            seasonId = entity.seasonId,
            currentEpisodeId = entity.currentEpisodeId,
            currentNodeId = entity.currentNodeId,
            episodeStartedAt = entity.episodeStartedAt,
            completedNodeIds = decodeSet(entity.completedNodeIdsJson),
            skippedNodeIds = decodeSet(entity.skippedNodeIdsJson),
            choiceFlags = decodeSet(entity.choiceFlagsJson),
            completedEpisodeIds = decodeSet(entity.completedEpisodeIdsJson),
            journalUnlocked = decodeList(entity.journalUnlockedJson),
        )

    fun toEntity(
        userId: Long,
        state: AdventureProgressState,
        updatedAt: Long,
    ): AdventureProgressEntity =
        AdventureProgressEntity(
            userId = userId,
            seasonId = state.seasonId,
            currentEpisodeId = state.currentEpisodeId,
            currentNodeId = state.currentNodeId,
            episodeStartedAt = state.episodeStartedAt,
            completedNodeIdsJson = encodeSet(state.completedNodeIds),
            skippedNodeIdsJson = encodeSet(state.skippedNodeIds),
            choiceFlagsJson = encodeSet(state.choiceFlags),
            completedEpisodeIdsJson = encodeSet(state.completedEpisodeIds),
            journalUnlockedJson = encodeList(state.journalUnlocked),
            updatedAt = updatedAt,
        )

    private fun decodeSet(raw: String): Set<String> =
        json.decodeFromString<List<String>>(raw).toSet()

    private fun decodeList(raw: String): List<String> =
        json.decodeFromString(raw)

    private fun encodeSet(values: Set<String>): String =
        json.encodeToString(values.toList().sorted())

    private fun encodeList(values: List<String>): String =
        json.encodeToString(values)
}

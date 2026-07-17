package com.vocablearn.data.repository

import com.vocablearn.data.adventure.AdventureCatalog
import com.vocablearn.data.local.AdventureDao
import com.vocablearn.data.local.ReviewLogDao
import com.vocablearn.domain.adventure.AdventureEngine
import com.vocablearn.domain.adventure.AdventureEpisode
import com.vocablearn.domain.adventure.AdventureNextAction
import com.vocablearn.domain.adventure.AdventureNode
import com.vocablearn.domain.adventure.AdventureNodeType
import com.vocablearn.domain.adventure.AdventureProgressState
import com.vocablearn.domain.adventure.AdventureSeason
import com.vocablearn.domain.adventure.DialogueLine
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

data class AdventureSnapshot(
    val season: AdventureSeason,
    val progress: AdventureProgressState,
    val reviewsSinceEpisodeStart: Int,
    val nextAction: AdventureNextAction?,
    val currentEpisode: AdventureEpisode?,
    val currentNode: AdventureNode?,
    val visibleDialogue: List<DialogueLine>,
    val catalogAvailable: Boolean = true,
)

@Singleton
class AdventureRepository @Inject constructor(
    private val catalog: AdventureCatalog,
    private val adventureDao: AdventureDao,
    private val reviewLogDao: ReviewLogDao,
    private val trailRepository: TrailRepository,
    private val clock: Clock,
) {
    fun seasonOrNull(): AdventureSeason? = catalog.seasonOneOrNull()

    suspend fun snapshot(userId: Long): AdventureSnapshot? {
        val season = catalog.seasonOneOrNull() ?: return null
        val progress = loadProgress(userId, season.id)
        val episode = progress.currentEpisodeId?.let { id -> season.episodes.firstOrNull { it.id == id } }
        val node = episode?.let { ep -> progress.currentNodeId?.let(ep::node) }
        val reviews = reviewsSinceStart(userId, progress.episodeStartedAt)
        val action = episode?.let { AdventureEngine.nextAction(it, progress, reviews) }
        return AdventureSnapshot(
            season = season,
            progress = progress,
            reviewsSinceEpisodeStart = reviews,
            nextAction = action,
            currentEpisode = episode,
            currentNode = node,
            visibleDialogue = node?.let { AdventureEngine.visibleDialogue(it, progress) }.orEmpty(),
        )
    }

    suspend fun startOrResumeSeason(userId: Long): AdventureSnapshot? {
        val season = catalog.seasonOneOrNull() ?: return null
        var progress = loadProgress(userId, season.id)
        if (progress.currentEpisodeId == null || progress.currentNodeId == null) {
            val nextEpisode = season.episodes.firstOrNull { it.id !in progress.completedEpisodeIds }
                ?: season.episodes.last()
            progress = AdventureEngine.startEpisode(progress, nextEpisode, clock.millis())
            saveProgress(userId, progress)
        }
        return snapshot(userId)
    }

    suspend fun startEpisode(userId: Long, episodeId: String): AdventureSnapshot? {
        val season = catalog.seasonOneOrNull() ?: return null
        val episode = season.episodes.firstOrNull { it.id == episodeId } ?: return null
        val progress = AdventureEngine.startEpisode(
            loadProgress(userId, season.id),
            episode,
            clock.millis(),
        )
        saveProgress(userId, progress)
        return snapshot(userId)
    }

    suspend fun applyChoice(userId: Long, choiceId: String): AdventureSnapshot? {
        val season = catalog.seasonOneOrNull() ?: return null
        val progress = loadProgress(userId, season.id)
        val episode = progress.currentEpisodeId?.let { id -> season.episodes.firstOrNull { it.id == id } }
            ?: return snapshot(userId)
        val updated = AdventureEngine.applyChoice(episode, progress, choiceId)
        saveProgress(userId, updated)
        return snapshot(userId)
    }

    suspend fun advanceStoryOrCamp(userId: Long): AdventureSnapshot? {
        val season = catalog.seasonOneOrNull() ?: return null
        val progress = loadProgress(userId, season.id)
        val episode = progress.currentEpisodeId?.let { id -> season.episodes.firstOrNull { it.id == id } }
            ?: return snapshot(userId)
        val nodeId = progress.currentNodeId ?: return snapshot(userId)
        val node = episode.node(nodeId) ?: return repairToEpisodeBoundary(userId, season, progress)
        if (node.type !in setOf(AdventureNodeType.STORY, AdventureNodeType.CAMP)) {
            return snapshot(userId)
        }
        if (node.type == AdventureNodeType.STORY && node.choices.isNotEmpty()) {
            return snapshot(userId)
        }
        saveProgress(userId, AdventureEngine.completeNode(episode, progress, nodeId))
        return snapshot(userId)
    }

    suspend fun completePreparationIfReady(userId: Long): AdventureSnapshot? {
        val season = catalog.seasonOneOrNull() ?: return null
        val progress = loadProgress(userId, season.id)
        val episode = progress.currentEpisodeId?.let { id -> season.episodes.firstOrNull { it.id == id } }
            ?: return snapshot(userId)
        val nodeId = progress.currentNodeId ?: return snapshot(userId)
        val node = episode.node(nodeId) ?: return repairToEpisodeBoundary(userId, season, progress)
        if (node.type != AdventureNodeType.PREPARATION) return snapshot(userId)
        val reviews = reviewsSinceStart(userId, progress.episodeStartedAt)
        saveProgress(userId, AdventureEngine.completeNode(episode, progress, nodeId, reviews))
        return snapshot(userId)
    }

    suspend fun skipDiscovery(userId: Long): AdventureSnapshot? {
        val season = catalog.seasonOneOrNull() ?: return null
        val progress = loadProgress(userId, season.id)
        val episode = progress.currentEpisodeId?.let { id -> season.episodes.firstOrNull { it.id == id } }
            ?: return snapshot(userId)
        val nodeId = progress.currentNodeId ?: return snapshot(userId)
        saveProgress(userId, AdventureEngine.skipOptionalNode(episode, progress, nodeId))
        return snapshot(userId)
    }

    suspend fun startCurrentEncounter(userId: Long): TrailLoadResult {
        val season = catalog.seasonOneOrNull()
            ?: return TrailLoadResult.Unavailable(TrailUnavailableReason.INVALID_TRAIL)
        val progress = loadProgress(userId, season.id)
        val episode = progress.currentEpisodeId?.let { id -> season.episodes.firstOrNull { it.id == id } }
            ?: return TrailLoadResult.Unavailable(TrailUnavailableReason.INVALID_TRAIL)
        val nodeId = progress.currentNodeId
            ?: return TrailLoadResult.Unavailable(TrailUnavailableReason.INVALID_TRAIL)
        val node = episode.node(nodeId)
            ?: return TrailLoadResult.Unavailable(TrailUnavailableReason.INVALID_TRAIL)
        if (node.type !in setOf(
                AdventureNodeType.ENCOUNTER,
                AdventureNodeType.DISCOVERY,
                AdventureNodeType.BOSS,
            )
        ) {
            return TrailLoadResult.Unavailable(TrailUnavailableReason.INVALID_TRAIL)
        }
        return trailRepository.getOrCreateTrail(
            userId = userId,
            islandId = episode.islandId,
            adventureNodeId = node.id,
        )
    }

    /**
     * Settles the active trail and, when it was a story encounter, advances adventure progress
     * exactly once using the node id returned from trail settlement.
     */
    suspend fun completeCurrentEncounter(userId: Long): TrailCompletionResult {
        val result = trailRepository.completeTrail(userId)
        if (result is TrailCompletionResult.Completed) {
            result.adventureNodeId?.let { nodeId ->
                markEncounterNodeComplete(userId, nodeId)
            }
        }
        return result
    }

    suspend fun resumeSettlingEncounter(userId: Long): TrailCompletionResult {
        val result = trailRepository.resumeSettlingTrail(userId)
        if (result is TrailCompletionResult.Completed) {
            result.adventureNodeId?.let { nodeId ->
                markEncounterNodeComplete(userId, nodeId)
            }
        }
        return result
    }

    private suspend fun markEncounterNodeComplete(userId: Long, nodeId: String) {
        val season = catalog.seasonOneOrNull() ?: return
        val progress = loadProgress(userId, season.id)
        if (nodeId in progress.completedNodeIds) return
        val episode = progress.currentEpisodeId?.let { id -> season.episodes.firstOrNull { it.id == id } }
            ?: return
        if (progress.currentNodeId != nodeId) return
        saveProgress(userId, AdventureEngine.completeNode(episode, progress, nodeId))
    }

    private suspend fun repairToEpisodeBoundary(
        userId: Long,
        season: AdventureSeason,
        progress: AdventureProgressState,
    ): AdventureSnapshot? {
        val repaired = progress.copy(
            currentNodeId = null,
            episodeStartedAt = null,
        )
        saveProgress(userId, repaired)
        return snapshot(userId)
    }

    private suspend fun loadProgress(userId: Long, seasonId: String): AdventureProgressState {
        val entity = adventureDao.progressFor(userId, seasonId) ?: return AdventureProgressState.empty(seasonId)
        return try {
            AdventureProgressMapper.toState(entity)
        } catch (_: Exception) {
            AdventureProgressState.empty(seasonId)
        }
    }

    private suspend fun saveProgress(userId: Long, state: AdventureProgressState) {
        adventureDao.upsertProgress(
            AdventureProgressMapper.toEntity(userId, state, clock.millis()),
        )
    }

    private suspend fun reviewsSinceStart(userId: Long, startedAt: Long?): Int {
        if (startedAt == null) return 0
        return reviewLogDao.countSince(userId, startedAt)
    }
}

package com.vocablearn.domain.adventure

object AdventureEngine {
    fun startEpisode(
        progress: AdventureProgressState,
        episode: AdventureEpisode,
        startedAt: Long,
    ): AdventureProgressState {
        if (progress.currentEpisodeId == episode.id && progress.currentNodeId != null) {
            return progress
        }
        return progress.copy(
            currentEpisodeId = episode.id,
            currentNodeId = episode.startNodeId,
            episodeStartedAt = startedAt,
            completedNodeIds = progress.completedNodeIds.filterNot {
                it.startsWith("${episode.id}:") || episode.node(it) != null
            }.toSet(),
            skippedNodeIds = progress.skippedNodeIds.filterNot {
                episode.node(it) != null
            }.toSet(),
        )
    }

    fun applyChoice(
        episode: AdventureEpisode,
        progress: AdventureProgressState,
        choiceId: String,
    ): AdventureProgressState {
        val nodeId = progress.currentNodeId ?: return progress
        val node = episode.node(nodeId) ?: return progress
        if (node.type != AdventureNodeType.STORY) return progress
        if (nodeId in progress.completedNodeIds) return progress

        val choice = node.choices.firstOrNull { it.id == choiceId } ?: return progress
        val flags = progress.choiceFlags.toMutableSet()
        choice.setsFlag?.let(flags::add)
        val next = choice.nextNodeId ?: node.nextNodeId
        val journal = unlockJournal(progress, node)
        return progress.copy(
            choiceFlags = flags,
            completedNodeIds = progress.completedNodeIds + nodeId,
            currentNodeId = next,
            journalUnlocked = journal,
        )
    }

    fun isNodeSatisfied(
        node: AdventureNode,
        progress: AdventureProgressState,
        reviewsSinceStart: Int = 0,
    ): Boolean {
        if (node.id in progress.completedNodeIds) return true
        return when (node.type) {
            AdventureNodeType.PREPARATION ->
                reviewsSinceStart >= node.preparationReviewTarget
            AdventureNodeType.STORY,
            AdventureNodeType.CAMP,
            -> true
            AdventureNodeType.ENCOUNTER,
            AdventureNodeType.DISCOVERY,
            AdventureNodeType.BOSS,
            -> false
        }
    }

    fun completeNode(
        episode: AdventureEpisode,
        progress: AdventureProgressState,
        nodeId: String,
        reviewsSinceStart: Int = 0,
    ): AdventureProgressState {
        if (progress.currentNodeId != nodeId) return progress
        if (nodeId in progress.completedNodeIds) return progress
        val node = episode.node(nodeId) ?: return progress
        if (!isNodeSatisfied(node, progress, reviewsSinceStart) &&
            node.type == AdventureNodeType.PREPARATION
        ) {
            return progress
        }
        // Encounter-like nodes are marked complete by the repository after trail settlement.
        // Domain completion is allowed once the caller asserts readiness (reviews for prep,
        // or explicit complete for story/camp/encounter after grading).
        if (node.type == AdventureNodeType.PREPARATION &&
            reviewsSinceStart < node.preparationReviewTarget
        ) {
            return progress
        }

        val journal = unlockJournal(progress, node)
        val completed = progress.completedNodeIds + nodeId
        val next = node.nextNodeId
        val episodeDone = next == null &&
            node.type in setOf(
                AdventureNodeType.BOSS,
                AdventureNodeType.STORY,
                AdventureNodeType.CAMP,
            )
        return progress.copy(
            completedNodeIds = completed,
            currentNodeId = next,
            journalUnlocked = journal,
            completedEpisodeIds = if (episodeDone) {
                progress.completedEpisodeIds + episode.id
            } else {
                progress.completedEpisodeIds
            },
            episodeStartedAt = if (episodeDone) null else progress.episodeStartedAt,
        )
    }

    fun skipOptionalNode(
        episode: AdventureEpisode,
        progress: AdventureProgressState,
        nodeId: String,
    ): AdventureProgressState {
        if (progress.currentNodeId != nodeId) return progress
        val node = episode.node(nodeId) ?: return progress
        if (!node.optional || node.type != AdventureNodeType.DISCOVERY) return progress
        return progress.copy(
            skippedNodeIds = progress.skippedNodeIds + nodeId,
            currentNodeId = node.nextNodeId,
        )
    }

    fun visibleDialogue(
        node: AdventureNode,
        progress: AdventureProgressState,
    ): List<DialogueLine> =
        node.dialogue.filter { line ->
            line.requiresFlags.isEmpty() || line.requiresFlags.all { it in progress.choiceFlags }
        }

    fun visibleNodes(
        episode: AdventureEpisode,
        progress: AdventureProgressState,
    ): List<AdventureNode> =
        episode.nodes.filter { node ->
            node.requiresFlags.isEmpty() || node.requiresFlags.all { it in progress.choiceFlags }
        }

    fun nextAction(
        episode: AdventureEpisode,
        progress: AdventureProgressState,
        reviewsSinceStart: Int = 0,
    ): AdventureNextAction {
        val nodeId = progress.currentNodeId
        if (nodeId == null || episode.id in progress.completedEpisodeIds) {
            return AdventureNextAction(
                type = AdventureNextAction.Type.EPISODE_COMPLETE,
                nodeId = episode.id,
                title = episode.title,
            )
        }
        val node = episode.node(nodeId)
            ?: return AdventureNextAction(
                type = AdventureNextAction.Type.EPISODE_COMPLETE,
                nodeId = episode.id,
                title = episode.title,
            )
        val type = when (node.type) {
            AdventureNodeType.STORY -> AdventureNextAction.Type.STORY
            AdventureNodeType.PREPARATION -> AdventureNextAction.Type.PREPARE
            AdventureNodeType.ENCOUNTER -> AdventureNextAction.Type.ENCOUNTER
            AdventureNodeType.DISCOVERY -> AdventureNextAction.Type.DISCOVERY
            AdventureNodeType.CAMP -> AdventureNextAction.Type.CAMP
            AdventureNodeType.BOSS -> AdventureNextAction.Type.BOSS
        }
        return AdventureNextAction(
            type = type,
            nodeId = node.id,
            title = node.title,
            preparationDone = reviewsSinceStart.coerceAtMost(node.preparationReviewTarget),
            preparationTarget = node.preparationReviewTarget,
        )
    }

    private fun unlockJournal(
        progress: AdventureProgressState,
        node: AdventureNode,
    ): List<String> {
        val entry = node.journalEntry ?: return progress.journalUnlocked
        if (entry in progress.journalUnlocked) return progress.journalUnlocked
        return progress.journalUnlocked + entry
    }
}

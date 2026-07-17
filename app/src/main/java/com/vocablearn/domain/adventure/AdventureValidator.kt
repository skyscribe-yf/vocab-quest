package com.vocablearn.domain.adventure

import com.vocablearn.domain.wordisles.WordIsland

object AdventureValidator {
    private val knownIslandIds: Set<String> = WordIsland.entries.map { it.id }.toSet()

    fun validate(season: AdventureSeason): AdventureValidationResult {
        val errors = mutableListOf<String>()
        if (season.id.isBlank()) errors += "season id is blank"
        if (season.title.isBlank()) errors += "season title is blank"
        if (season.characters.isEmpty()) errors += "season has no characters"

        val characterIds = season.characters.map { it.id }
        if (characterIds.size != characterIds.toSet().size) {
            errors += "duplicate character ids"
        }
        season.characters.forEach { character ->
            if (character.id.isBlank() || character.displayName.isBlank()) {
                errors += "character ${character.id} is incomplete"
            }
        }

        val episodeIds = season.episodes.map { it.id }
        if (episodeIds.size != episodeIds.toSet().size) {
            errors += "duplicate episode ids"
        }

        val allNodeIds = season.episodes.flatMap { episode -> episode.nodes.map { it.id } }
        if (allNodeIds.size != allNodeIds.toSet().size) {
            errors += "duplicate node ids across season"
        }

        season.episodes.forEach { episode ->
            errors += validateEpisode(episode, characterIds.toSet())
        }

        return AdventureValidationResult(errors)
    }

    private fun validateEpisode(
        episode: AdventureEpisode,
        characterIds: Set<String>,
    ): List<String> {
        val errors = mutableListOf<String>()
        if (episode.id.isBlank()) errors += "episode id is blank"
        if (episode.islandId !in knownIslandIds) {
            errors += "episode ${episode.id} references unknown island ${episode.islandId}"
        }
        if (episode.nodes.isEmpty()) {
            errors += "episode ${episode.id} has no nodes"
            return errors
        }

        val nodeIds = episode.nodes.map { it.id }
        if (nodeIds.size != nodeIds.toSet().size) {
            errors += "episode ${episode.id} has duplicate node ids"
        }
        if (episode.startNodeId !in nodeIds) {
            errors += "episode ${episode.id} start node is unknown"
        }

        val byId = episode.nodes.associateBy { it.id }
        episode.nodes.forEach { node ->
            errors += validateNode(episode.id, node, byId.keys, characterIds)
        }

        val reachable = reachableNodeIds(episode)
        episode.nodes.forEach { node ->
            if (node.id !in reachable) {
                errors += "episode ${episode.id} has unreachable node ${node.id}"
            }
        }

        errors += validateEducationalParity(episode)
        return errors
    }

    private fun validateNode(
        episodeId: String,
        node: AdventureNode,
        knownNodes: Set<String>,
        characterIds: Set<String>,
    ): List<String> {
        val errors = mutableListOf<String>()
        if (node.id.isBlank() || node.title.isBlank()) {
            errors += "episode $episodeId has an incomplete node"
        }
        node.dialogue.forEach { line ->
            if (line.speakerId !in characterIds) {
                errors += "episode $episodeId node ${node.id} has unknown speaker ${line.speakerId}"
            }
            if (line.text.isBlank()) {
                errors += "episode $episodeId node ${node.id} has blank dialogue"
            }
        }
        node.nextNodeId?.let { next ->
            if (next !in knownNodes) {
                errors += "episode $episodeId node ${node.id} has unknown next $next"
            }
        }
        node.choices.forEach { choice ->
            if (choice.id.isBlank() || choice.text.isBlank()) {
                errors += "episode $episodeId node ${node.id} has an incomplete choice"
            }
            choice.nextNodeId?.let { next ->
                if (next !in knownNodes) {
                    errors += "episode $episodeId node ${node.id} choice ${choice.id} has unknown next $next"
                }
            }
        }
        when (node.type) {
            AdventureNodeType.STORY -> {
                if (node.choices.isEmpty() && node.nextNodeId == null) {
                    // terminal story node is allowed (epilogue)
                }
                if (node.choices.isNotEmpty() && node.nextNodeId != null) {
                    errors += "episode $episodeId story node ${node.id} cannot mix choices and nextNodeId"
                }
            }
            AdventureNodeType.PREPARATION -> {
                if (node.preparationReviewTarget <= 0) {
                    errors += "episode $episodeId preparation ${node.id} needs a positive target"
                }
            }
            AdventureNodeType.ENCOUNTER,
            AdventureNodeType.DISCOVERY,
            -> {
                if (node.encounterQuestionCount <= 0) {
                    errors += "episode $episodeId encounter ${node.id} needs a positive question count"
                }
            }
            AdventureNodeType.BOSS -> {
                if (node.encounterQuestionCount != 5) {
                    errors += "episode $episodeId boss ${node.id} must use 5 questions"
                }
            }
            AdventureNodeType.CAMP -> Unit
        }
        if (node.optional && node.type != AdventureNodeType.DISCOVERY) {
            errors += "episode $episodeId node ${node.id} is optional but not a discovery"
        }
        return errors
    }

    private fun validateEducationalParity(episode: AdventureEpisode): List<String> {
        val errors = mutableListOf<String>()
        val prepTargets = episode.nodes
            .filter { it.type == AdventureNodeType.PREPARATION }
            .map { it.preparationReviewTarget }
            .toSet()
        if (prepTargets.size > 1) {
            errors += "episode ${episode.id} has unequal educational preparation targets"
        }
        val encounterCounts = episode.nodes
            .filter { it.type == AdventureNodeType.ENCOUNTER }
            .map { it.encounterQuestionCount }
            .toSet()
        if (encounterCounts.size > 1) {
            errors += "episode ${episode.id} has unequal educational encounter question counts"
        }
        val discoveryCounts = episode.nodes
            .filter { it.type == AdventureNodeType.DISCOVERY }
            .map { it.encounterQuestionCount }
            .toSet()
        if (discoveryCounts.size > 1) {
            errors += "episode ${episode.id} has unequal educational discovery question counts"
        }
        val bossCounts = episode.nodes
            .filter { it.type == AdventureNodeType.BOSS }
            .map { it.encounterQuestionCount }
            .toSet()
        if (bossCounts.size > 1) {
            errors += "episode ${episode.id} has unequal educational boss question counts"
        }
        return errors
    }

    private fun reachableNodeIds(episode: AdventureEpisode): Set<String> {
        val byId = episode.nodes.associateBy { it.id }
        val seen = linkedSetOf<String>()
        val queue = ArrayDeque<String>()
        queue.add(episode.startNodeId)
        while (queue.isNotEmpty()) {
            val id = queue.removeFirst()
            if (!seen.add(id)) continue
            val node = byId[id] ?: continue
            node.nextNodeId?.let(queue::add)
            node.choices.forEach { choice ->
                choice.nextNodeId?.let(queue::add)
            }
        }
        return seen
    }
}

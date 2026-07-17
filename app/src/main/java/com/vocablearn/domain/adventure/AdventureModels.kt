package com.vocablearn.domain.adventure

import kotlinx.serialization.Serializable

@Serializable
enum class AdventureNodeType {
    STORY,
    PREPARATION,
    ENCOUNTER,
    DISCOVERY,
    CAMP,
    BOSS,
}

@Serializable
data class AdventureCharacter(
    val id: String,
    val displayName: String,
    val emoji: String,
)

@Serializable
data class DialogueLine(
    val speakerId: String,
    val text: String,
    val requiresFlags: List<String> = emptyList(),
)

@Serializable
data class StoryChoice(
    val id: String,
    val text: String,
    val setsFlag: String? = null,
    val nextNodeId: String? = null,
)

@Serializable
data class AdventureNode(
    val id: String,
    val type: AdventureNodeType,
    val title: String,
    val dialogue: List<DialogueLine> = emptyList(),
    val choices: List<StoryChoice> = emptyList(),
    val nextNodeId: String? = null,
    val encounterQuestionCount: Int = 0,
    val preparationReviewTarget: Int = 0,
    val optional: Boolean = false,
    val requiresFlags: List<String> = emptyList(),
    val journalEntry: String? = null,
)

@Serializable
data class AdventureEpisode(
    val id: String,
    val islandId: String,
    val title: String,
    val synopsis: String,
    val startNodeId: String,
    val nodes: List<AdventureNode>,
) {
    fun node(id: String): AdventureNode? = nodes.firstOrNull { it.id == id }
}

@Serializable
data class AdventureSeason(
    val id: String,
    val title: String,
    val theme: String,
    val characters: List<AdventureCharacter>,
    val episodes: List<AdventureEpisode>,
)

/** Mutable learner progress for one season. Pure data — Room stores a serialized form. */
@Serializable
data class AdventureProgressState(
    val seasonId: String,
    val currentEpisodeId: String? = null,
    val currentNodeId: String? = null,
    val episodeStartedAt: Long? = null,
    val completedNodeIds: Set<String> = emptySet(),
    val skippedNodeIds: Set<String> = emptySet(),
    val choiceFlags: Set<String> = emptySet(),
    val completedEpisodeIds: Set<String> = emptySet(),
    val journalUnlocked: List<String> = emptyList(),
) {
    companion object {
        fun empty(seasonId: String): AdventureProgressState =
            AdventureProgressState(seasonId = seasonId)
    }
}

data class AdventureValidationResult(
    val errors: List<String>,
) {
    val isValid: Boolean get() = errors.isEmpty()
}

data class AdventureNextAction(
    val type: Type,
    val nodeId: String,
    val title: String,
    val preparationDone: Int = 0,
    val preparationTarget: Int = 0,
) {
    enum class Type {
        STORY,
        PREPARE,
        ENCOUNTER,
        DISCOVERY,
        CAMP,
        BOSS,
        EPISODE_COMPLETE,
    }
}

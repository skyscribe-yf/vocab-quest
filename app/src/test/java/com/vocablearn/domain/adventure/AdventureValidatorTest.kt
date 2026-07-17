package com.vocablearn.domain.adventure

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdventureValidatorTest {

    @Test
    fun `valid minimal season passes`() {
        val result = AdventureValidator.validate(minimalSeason())
        assertTrue(result.isValid)
        assertTrue(result.errors.isEmpty())
    }

    @Test
    fun `rejects duplicate episode ids`() {
        val season = minimalSeason().copy(
            episodes = listOf(episode("ep1"), episode("ep1")),
        )
        val result = AdventureValidator.validate(season)
        assertFalse(result.isValid)
        assertTrue(result.errors.any { it.contains("duplicate episode") })
    }

    @Test
    fun `rejects unknown island ids`() {
        val season = minimalSeason().copy(
            episodes = listOf(episode("ep1", islandId = "mystery_isle")),
        )
        val result = AdventureValidator.validate(season)
        assertFalse(result.isValid)
        assertTrue(result.errors.any { it.contains("unknown island") })
    }

    @Test
    fun `rejects unreachable nodes`() {
        val season = minimalSeason().copy(
            episodes = listOf(
                episode(
                    id = "ep1",
                    nodes = listOf(
                        storyNode("start", next = "mid"),
                        storyNode("mid", next = null),
                        storyNode("orphan", next = null),
                    ),
                ),
            ),
        )
        val result = AdventureValidator.validate(season)
        assertFalse(result.isValid)
        assertTrue(result.errors.any { it.contains("unreachable") })
    }

    @Test
    fun `rejects dangling next node references`() {
        val season = minimalSeason().copy(
            episodes = listOf(
                episode(
                    id = "ep1",
                    nodes = listOf(storyNode("start", next = "missing")),
                ),
            ),
        )
        val result = AdventureValidator.validate(season)
        assertFalse(result.isValid)
        assertTrue(result.errors.any { it.contains("unknown next") })
    }

    @Test
    fun `rejects unequal encounter question counts across branches`() {
        val season = minimalSeason().copy(
            episodes = listOf(
                episode(
                    id = "ep1",
                    nodes = listOf(
                        AdventureNode(
                            id = "start",
                            type = AdventureNodeType.STORY,
                            title = "Fork",
                            dialogue = listOf(DialogueLine("scout", "Pick a path.")),
                            choices = listOf(
                                StoryChoice("a", "Left", nextNodeId = "enc_a"),
                                StoryChoice("b", "Right", nextNodeId = "enc_b"),
                            ),
                        ),
                        encounterNode("enc_a", questionCount = 3, next = null),
                        encounterNode("enc_b", questionCount = 5, next = null),
                    ),
                ),
            ),
        )
        val result = AdventureValidator.validate(season)
        assertFalse(result.isValid)
        assertTrue(result.errors.any { it.contains("educational") })
    }

    @Test
    fun `accepts equal educational settings across story branches`() {
        val season = minimalSeason().copy(
            episodes = listOf(
                episode(
                    id = "ep1",
                    nodes = listOf(
                        AdventureNode(
                            id = "start",
                            type = AdventureNodeType.STORY,
                            title = "Fork",
                            dialogue = listOf(DialogueLine("scout", "Pick a path.")),
                            choices = listOf(
                                StoryChoice("a", "Left", setsFlag = "took_left", nextNodeId = "enc"),
                                StoryChoice("b", "Right", setsFlag = "took_right", nextNodeId = "enc"),
                            ),
                        ),
                        encounterNode("enc", questionCount = 3, next = "boss"),
                        bossNode("boss", next = null),
                    ),
                ),
            ),
        )
        val result = AdventureValidator.validate(season)
        assertTrue(result.errors.joinToString(), result.isValid)
    }

    @Test
    fun `rejects unknown character speakers`() {
        val season = minimalSeason().copy(
            episodes = listOf(
                episode(
                    id = "ep1",
                    nodes = listOf(
                        AdventureNode(
                            id = "start",
                            type = AdventureNodeType.STORY,
                            title = "Hello",
                            dialogue = listOf(DialogueLine("ghost", "Boo")),
                            nextNodeId = null,
                        ),
                    ),
                ),
            ),
        )
        val result = AdventureValidator.validate(season)
        assertFalse(result.isValid)
        assertTrue(result.errors.any { it.contains("unknown speaker") })
    }

    private fun minimalSeason(): AdventureSeason =
        AdventureSeason(
            id = "season_1",
            title = "The Lost Lexicon",
            theme = "A word-stealing fog threatens the islands.",
            characters = listOf(
                AdventureCharacter("scout", "Scout", "🧭"),
                AdventureCharacter("marina", "Marina", "⚓"),
            ),
            episodes = listOf(episode("ep1")),
        )

    private fun episode(
        id: String,
        islandId: String = "definition_dock",
        nodes: List<AdventureNode> = listOf(
            storyNode("start", next = "prep"),
            prepNode("prep", next = "enc1"),
            encounterNode("enc1", questionCount = 3, next = "enc2"),
            encounterNode("enc2", questionCount = 3, next = "discovery"),
            AdventureNode(
                id = "discovery",
                type = AdventureNodeType.DISCOVERY,
                title = "Hidden Clue",
                optional = true,
                nextNodeId = "camp",
                encounterQuestionCount = 3,
            ),
            AdventureNode(
                id = "camp",
                type = AdventureNodeType.CAMP,
                title = "Camp",
                dialogue = listOf(DialogueLine("scout", "Rest up.")),
                nextNodeId = "boss",
            ),
            bossNode("boss", next = null),
        ),
    ): AdventureEpisode =
        AdventureEpisode(
            id = id,
            islandId = islandId,
            title = "Episode $id",
            synopsis = "Find the missing words.",
            startNodeId = nodes.first().id,
            nodes = nodes,
        )

    private fun storyNode(id: String, next: String?) =
        AdventureNode(
            id = id,
            type = AdventureNodeType.STORY,
            title = "Story $id",
            dialogue = listOf(DialogueLine("scout", "Hello")),
            nextNodeId = next,
        )

    private fun prepNode(id: String, next: String?) =
        AdventureNode(
            id = id,
            type = AdventureNodeType.PREPARATION,
            title = "Prepare",
            preparationReviewTarget = 5,
            nextNodeId = next,
        )

    private fun encounterNode(id: String, questionCount: Int, next: String?) =
        AdventureNode(
            id = id,
            type = AdventureNodeType.ENCOUNTER,
            title = "Encounter $id",
            encounterQuestionCount = questionCount,
            nextNodeId = next,
        )

    private fun bossNode(id: String, next: String?) =
        AdventureNode(
            id = id,
            type = AdventureNodeType.BOSS,
            title = "Boss $id",
            encounterQuestionCount = 5,
            nextNodeId = next,
        )
}

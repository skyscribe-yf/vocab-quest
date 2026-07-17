package com.vocablearn.domain.adventure

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdventureEngineTest {

    private val episode = AdventureEpisode(
        id = "ep1",
        islandId = "definition_dock",
        title = "Fog at the Dock",
        synopsis = "Words vanish into mist.",
        startNodeId = "start",
        nodes = listOf(
            AdventureNode(
                id = "start",
                type = AdventureNodeType.STORY,
                title = "Arrival",
                dialogue = listOf(DialogueLine("scout", "The fog stole the signs.")),
                choices = listOf(
                    StoryChoice("help", "Help Marina", setsFlag = "helped_marina", nextNodeId = "prep"),
                    StoryChoice("scout", "Scout alone", setsFlag = "scouted_alone", nextNodeId = "prep"),
                ),
            ),
            AdventureNode(
                id = "prep",
                type = AdventureNodeType.PREPARATION,
                title = "Gather words",
                preparationReviewTarget = 5,
                nextNodeId = "enc1",
            ),
            AdventureNode(
                id = "enc1",
                type = AdventureNodeType.ENCOUNTER,
                title = "Bridge of Clues",
                encounterQuestionCount = 3,
                nextNodeId = "camp",
            ),
            AdventureNode(
                id = "camp",
                type = AdventureNodeType.CAMP,
                title = "Campfire",
                dialogue = listOf(
                    DialogueLine("scout", "Thanks for the help.", requiresFlags = listOf("helped_marina")),
                    DialogueLine("scout", "Going alone was brave.", requiresFlags = listOf("scouted_alone")),
                    DialogueLine("scout", "Rest before the boss."),
                ),
                nextNodeId = "boss",
            ),
            AdventureNode(
                id = "boss",
                type = AdventureNodeType.BOSS,
                title = "Fog Warden",
                encounterQuestionCount = 5,
                nextNodeId = null,
            ),
        ),
    )

    @Test
    fun `fresh progress starts at the episode start node`() {
        val progress = AdventureProgressState.empty("season_1")
        val started = AdventureEngine.startEpisode(progress, episode, startedAt = 1_000L)

        assertEquals("ep1", started.currentEpisodeId)
        assertEquals("start", started.currentNodeId)
        assertEquals(1_000L, started.episodeStartedAt)
        assertTrue(started.completedNodeIds.isEmpty())
    }

    @Test
    fun `choice is idempotent and sets a story flag without changing educational settings`() {
        val progress = AdventureEngine.startEpisode(
            AdventureProgressState.empty("season_1"),
            episode,
            startedAt = 1L,
        )
        val afterFirst = AdventureEngine.applyChoice(episode, progress, "help")
        val afterSecond = AdventureEngine.applyChoice(episode, afterFirst, "help")

        assertEquals(setOf("helped_marina"), afterFirst.choiceFlags)
        assertEquals(afterFirst, afterSecond)
        assertEquals("prep", afterFirst.currentNodeId)
        assertTrue("start" in afterFirst.completedNodeIds)
    }

    @Test
    fun `preparation completes only when review target is met`() {
        val progress = AdventureEngine.startEpisode(
            AdventureProgressState.empty("season_1"),
            episode,
            startedAt = 1L,
        ).let { AdventureEngine.applyChoice(episode, it, "help") }

        assertFalse(AdventureEngine.isNodeSatisfied(requireNode("prep"), progress, reviewsSinceStart = 4))
        assertTrue(AdventureEngine.isNodeSatisfied(requireNode("prep"), progress, reviewsSinceStart = 5))

        val advanced = AdventureEngine.completeNode(episode, progress, "prep", reviewsSinceStart = 5)
        assertEquals("enc1", advanced.currentNodeId)
        assertTrue("prep" in advanced.completedNodeIds)
    }

    @Test
    fun `preparation does not advance when target is unmet`() {
        val progress = AdventureEngine.startEpisode(
            AdventureProgressState.empty("season_1"),
            episode,
            startedAt = 1L,
        ).let { AdventureEngine.applyChoice(episode, it, "help") }

        val same = AdventureEngine.completeNode(episode, progress, "prep", reviewsSinceStart = 2)
        assertEquals(progress, same)
    }

    @Test
    fun `visible dialogue filters by choice flags`() {
        val helped = AdventureProgressState(
            seasonId = "season_1",
            currentEpisodeId = "ep1",
            currentNodeId = "camp",
            episodeStartedAt = 1L,
            completedNodeIds = setOf("start", "prep", "enc1"),
            choiceFlags = setOf("helped_marina"),
        )
        val alone = helped.copy(choiceFlags = setOf("scouted_alone"))

        assertEquals(
            listOf("Thanks for the help.", "Rest before the boss."),
            AdventureEngine.visibleDialogue(requireNode("camp"), helped).map { it.text },
        )
        assertEquals(
            listOf("Going alone was brave.", "Rest before the boss."),
            AdventureEngine.visibleDialogue(requireNode("camp"), alone).map { it.text },
        )
    }

    @Test
    fun `completing the final boss marks the episode complete`() {
        val progress = AdventureProgressState(
            seasonId = "season_1",
            currentEpisodeId = "ep1",
            currentNodeId = "boss",
            episodeStartedAt = 1L,
            completedNodeIds = setOf("start", "prep", "enc1", "camp"),
            choiceFlags = setOf("helped_marina"),
        )
        val done = AdventureEngine.completeNode(episode, progress, "boss")

        assertTrue("boss" in done.completedNodeIds)
        assertTrue("ep1" in done.completedEpisodeIds)
        assertNull(done.currentNodeId)
        assertEquals("ep1", done.currentEpisodeId)
    }

    @Test
    fun `optional discovery can be skipped`() {
        val withDiscovery = episode.copy(
            nodes = episode.nodes.toMutableList().also { nodes ->
                val campIndex = nodes.indexOfFirst { it.id == "camp" }
                nodes.add(
                    campIndex,
                    AdventureNode(
                        id = "discovery",
                        type = AdventureNodeType.DISCOVERY,
                        title = "Hidden Shell",
                        optional = true,
                        encounterQuestionCount = 3,
                        nextNodeId = "camp",
                    ),
                )
                val enc = nodes.first { it.id == "enc1" }
                nodes[nodes.indexOf(enc)] = enc.copy(nextNodeId = "discovery")
            },
        )
        val progress = AdventureProgressState(
            seasonId = "season_1",
            currentEpisodeId = "ep1",
            currentNodeId = "discovery",
            episodeStartedAt = 1L,
            completedNodeIds = setOf("start", "prep", "enc1"),
            choiceFlags = emptySet(),
        )

        val skipped = AdventureEngine.skipOptionalNode(withDiscovery, progress, "discovery")
        assertEquals("camp", skipped.currentNodeId)
        assertFalse("discovery" in skipped.completedNodeIds)
        assertTrue("discovery" in skipped.skippedNodeIds)
    }

    @Test
    fun `next action describes the current node`() {
        val atPrep = AdventureProgressState(
            seasonId = "season_1",
            currentEpisodeId = "ep1",
            currentNodeId = "prep",
            episodeStartedAt = 1L,
            completedNodeIds = setOf("start"),
            choiceFlags = setOf("helped_marina"),
        )
        val action = AdventureEngine.nextAction(episode, atPrep, reviewsSinceStart = 2)
        assertEquals(AdventureNextAction.Type.PREPARE, action.type)
        assertEquals("prep", action.nodeId)
        assertEquals(2, action.preparationDone)
        assertEquals(5, action.preparationTarget)
    }

    private fun requireNode(id: String): AdventureNode =
        episode.nodes.first { it.id == id }
}

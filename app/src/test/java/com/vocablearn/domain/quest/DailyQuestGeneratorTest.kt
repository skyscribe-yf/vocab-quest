package com.vocablearn.domain.quest

import com.vocablearn.domain.Xp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyQuestGeneratorTest {

    private val decks = listOf(
        DeckRef(1L, "Science"),
        DeckRef(2L, "Daily Life"),
    )

    @Test
    fun `same seed generates the same lineup`() {
        val first = DailyQuestGenerator.generate(seed = 3_101L, dailyGoal = 10, decks = decks)
        val second = DailyQuestGenerator.generate(seed = 3_101L, dailyGoal = 10, decks = decks)

        assertEquals(first, second)
    }

    @Test
    fun `lineup varies across different seeds`() {
        val lineups = (1L..20L)
            .map { seed -> DailyQuestGenerator.generate(seed, dailyGoal = 10, decks = decks) }
            .toSet()

        assertTrue(lineups.size > 1)
    }

    @Test
    fun `always generates three unique quest types with a sure-win first`() {
        repeat(20) { day ->
            val quests = DailyQuestGenerator.generate(day.toLong(), dailyGoal = 10, decks = decks)

            assertEquals(DailyQuestGenerator.COUNT, quests.size)
            assertEquals(listOf(0, 1, 2), quests.map { it.slot })
            assertEquals(QuestType.REVIEW_COUNT, quests.first().type)
            assertEquals(5, quests.first().target)
            assertEquals(quests.size, quests.map { it.type }.toSet().size)
            assertTrue(quests.all { it.xpReward == Xp.QUEST_COMPLETE })
        }
    }

    @Test
    fun `sure-win target and title scale from the daily goal`() {
        listOf(5 to 3, 10 to 5, 20 to 10).forEach { (dailyGoal, expectedTarget) ->
            val quest = DailyQuestGenerator.generate(1L, dailyGoal, decks)[0]

            assertEquals(expectedTarget, quest.target)
            assertEquals("Practice $expectedTarget words", quest.title)
            assertEquals(Xp.QUEST_COMPLETE, quest.xpReward)
        }
    }

    @Test
    fun `correct target scales and new words target stays fixed`() {
        listOf(5 to 3, 10 to 6, 20 to 12).forEach { (dailyGoal, expectedCorrectTarget) ->
            val quests = DailyQuestGenerator.generate(1L, dailyGoal, emptyList())

            assertEquals(
                expectedCorrectTarget,
                quests.single { it.type == QuestType.CORRECT_COUNT }.target,
            )
            assertEquals(3, quests.single { it.type == QuestType.NEW_WORDS }.target)
        }
    }

    @Test
    fun `deck focus is excluded when no decks exist`() {
        repeat(20) { seed ->
            val quests = DailyQuestGenerator.generate(seed.toLong(), 10, emptyList())

            assertEquals(listOf(0, 1, 2), quests.map { it.slot })
            assertEquals(
                setOf(QuestType.REVIEW_COUNT, QuestType.CORRECT_COUNT, QuestType.NEW_WORDS),
                quests.map { it.type }.toSet(),
            )
        }
    }

    @Test
    fun `deck focus uses an available deck`() {
        val deckQuests = (1L..50L)
            .flatMap { seed -> DailyQuestGenerator.generate(seed, 10, decks) }
            .filter { it.type == QuestType.DECK_FOCUS }

        assertTrue(deckQuests.isNotEmpty())
        assertTrue(deckQuests.all { quest ->
            decks.any { deck ->
                quest.deckId == deck.id &&
                    quest.title == "Practice 5 from ${deck.name}" &&
                    quest.target == 5
            }
        })
    }

    @Test
    fun `evaluate maps each quest type to its daily statistic`() {
        val quests = listOf(
            quest(slot = 0, type = QuestType.REVIEW_COUNT),
            quest(slot = 1, type = QuestType.CORRECT_COUNT),
            quest(slot = 2, type = QuestType.NEW_WORDS),
            quest(slot = 3, type = QuestType.DECK_FOCUS, deckId = 2L),
            quest(slot = 4, type = QuestType.DECK_FOCUS, deckId = 99L),
        )
        val stats = DailyStats(
            reviews = 7,
            correct = 5,
            newWords = 2,
            perDeckReviews = mapOf(2L to 4),
        )

        val progress = DailyQuestGenerator.evaluate(quests, stats)

        assertEquals(listOf(7, 5, 2, 4, 0), progress.map { it.done })
    }

    private fun quest(
        slot: Int,
        type: QuestType,
        deckId: Long? = null,
    ) = DailyQuest(
        slot = slot,
        type = type,
        title = type.name,
        emoji = "⭐",
        target = 10,
        xpReward = Xp.QUEST_COMPLETE,
        deckId = deckId,
    )
}

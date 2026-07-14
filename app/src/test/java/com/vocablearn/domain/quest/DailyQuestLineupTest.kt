package com.vocablearn.domain.quest

import org.junit.Assert.assertEquals
import org.junit.Test

class DailyQuestLineupTest {

    @Test
    fun `same day keeps cached lineup when generation inputs change`() {
        val cachedQuests = listOf(quest("Original", target = 5))
        val cached = DailyQuestLineup(epochDay = 100, quests = cachedQuests)
        val changedCandidate = listOf(quest("Changed", target = 10))

        val resolved = DailyQuestLineup.resolve(
            epochDay = 100,
            cached = cached,
            candidate = changedCandidate,
        )

        assertEquals(cached, resolved)
    }

    @Test
    fun `new day replaces cached lineup with new candidate`() {
        val cached = DailyQuestLineup(
            epochDay = 100,
            quests = listOf(quest("Yesterday", target = 5)),
        )
        val today = listOf(quest("Today", target = 10))

        val resolved = DailyQuestLineup.resolve(
            epochDay = 101,
            cached = cached,
            candidate = today,
        )

        assertEquals(DailyQuestLineup(epochDay = 101, quests = today), resolved)
    }

    private fun quest(title: String, target: Int) = DailyQuest(
        slot = 0,
        type = QuestType.REVIEW_COUNT,
        title = title,
        emoji = "⚔️",
        target = target,
        xpReward = 15L,
    )
}

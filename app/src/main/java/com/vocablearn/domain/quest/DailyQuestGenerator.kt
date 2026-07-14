package com.vocablearn.domain.quest

import com.vocablearn.domain.Xp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

object DailyQuestGenerator {
    const val COUNT = 3
    const val DECK_FOCUS_TARGET = 5

    /** Generates a stable lineup for the supplied day-and-user [seed]. */
    fun generate(
        seed: Long,
        dailyGoal: Int,
        decks: List<DeckRef>,
    ): List<DailyQuest> {
        val random = Random(seed)
        val sureWinTarget = max(3, dailyGoal / 2)
        val sureWin = DailyQuest(
            slot = 0,
            type = QuestType.REVIEW_COUNT,
            title = "Practice $sureWinTarget words",
            emoji = "⚔️",
            target = sureWinTarget,
            xpReward = Xp.QUEST_COMPLETE,
        )
        val pool = buildList {
            add(QuestType.CORRECT_COUNT)
            add(QuestType.NEW_WORDS)
            if (decks.isNotEmpty()) add(QuestType.DECK_FOCUS)
        }.shuffled(random)
        val remaining = pool.take(COUNT - 1).mapIndexed { index, type ->
            createQuest(
                slot = index + 1,
                type = type,
                dailyGoal = dailyGoal,
                decks = decks,
                random = random,
            )
        }

        return listOf(sureWin) + remaining
    }

    /** Pairs generated quests with progress measured from [stats]. */
    fun evaluate(
        quests: List<DailyQuest>,
        stats: DailyStats,
    ): List<QuestProgress> = quests.map { quest ->
        val done = when (quest.type) {
            QuestType.REVIEW_COUNT -> stats.reviews
            QuestType.CORRECT_COUNT -> stats.correct
            QuestType.NEW_WORDS -> stats.newWords
            QuestType.DECK_FOCUS -> stats.perDeckReviews[quest.deckId] ?: 0
        }
        QuestProgress(quest, done)
    }

    private fun createQuest(
        slot: Int,
        type: QuestType,
        dailyGoal: Int,
        decks: List<DeckRef>,
        random: Random,
    ): DailyQuest = when (type) {
        QuestType.REVIEW_COUNT -> DailyQuest(
            slot = slot,
            type = type,
            title = "Practice $dailyGoal words",
            emoji = "⚔️",
            target = dailyGoal,
            xpReward = Xp.QUEST_COMPLETE,
        )

        QuestType.CORRECT_COUNT -> {
            val target = max(3, (dailyGoal * 0.6).roundToInt())
            DailyQuest(
                slot = slot,
                type = type,
                title = "Get $target answers right",
                emoji = "🎯",
                target = target,
                xpReward = Xp.QUEST_COMPLETE,
            )
        }

        QuestType.NEW_WORDS -> DailyQuest(
            slot = slot,
            type = type,
            title = "Learn 3 new words",
            emoji = "🌱",
            target = 3,
            xpReward = Xp.QUEST_COMPLETE,
        )

        QuestType.DECK_FOCUS -> {
            val deck = decks[random.nextInt(decks.size)]
            DailyQuest(
                slot = slot,
                type = type,
                title = "Practice $DECK_FOCUS_TARGET from ${deck.name}",
                emoji = "📚",
                target = DECK_FOCUS_TARGET,
                xpReward = Xp.QUEST_COMPLETE,
                deckId = deck.id,
            )
        }
    }
}

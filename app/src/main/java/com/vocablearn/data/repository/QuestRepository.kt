package com.vocablearn.data.repository

import androidx.room.withTransaction
import com.vocablearn.data.SettingsManager
import com.vocablearn.data.local.DeckDao
import com.vocablearn.data.local.ReviewLogDao
import com.vocablearn.data.local.VocabDatabase
import com.vocablearn.domain.Xp
import com.vocablearn.domain.quest.DailyQuest
import com.vocablearn.domain.quest.DailyQuestGenerator
import com.vocablearn.domain.quest.DailyStats
import com.vocablearn.domain.quest.DeckRef
import com.vocablearn.domain.quest.QuestDay
import com.vocablearn.domain.quest.QuestProgress
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class QuestClaim(
    val xp: Long,
    val completed: List<DailyQuest>,
    val comboMet: Boolean,
)

data class QuestSnapshot(
    val epochDay: Int,
    val progress: List<QuestProgress>,
)

@Singleton
class QuestRepository @Inject constructor(
    private val reviewLogDao: ReviewLogDao,
    private val deckDao: DeckDao,
    private val settings: SettingsManager,
    private val database: VocabDatabase,
    private val clock: Clock,
) {
    private val mutex = Mutex()

    /** Returns today's stable quest lineup paired with live progress. */
    suspend fun todayQuests(userId: Long): List<QuestProgress> =
        todayQuestSnapshot(userId).progress

    /** Captures the local quest day and its progress under one mutex/day calculation. */
    suspend fun todayQuestSnapshot(userId: Long): QuestSnapshot = mutex.withLock {
        val now = clock.instant()
        val day = QuestDay.from(now)
        QuestSnapshot(
            epochDay = day.epochDay,
            progress = todayQuestsUnlocked(userId, day, now.toEpochMilli()),
        )
    }

    private suspend fun todayQuestsUnlocked(
        userId: Long,
        day: QuestDay,
        nowMillis: Long,
    ): List<QuestProgress> {
        val candidate = DailyQuestGenerator.generate(
            seed = day.epochDay * 31L + userId,
            dailyGoal = settings.dailyGoalNow(userId),
            decks = deckDao.questEligibleNow(
                userId = userId,
                now = nowMillis,
                minimumWords = DailyQuestGenerator.DECK_FOCUS_TARGET,
            )
                .map { DeckRef(it.id, it.name) },
        )
        val quests = settings.getOrCreateQuestLineup(
            userId = userId,
            epochDay = day.epochDay,
            candidate = candidate,
        )
        return DailyQuestGenerator.evaluate(quests, statsToday(userId, day))
    }

    /** Claims newly completed quest and combo rewards once per day. */
    suspend fun claimCompleted(userId: Long): QuestClaim = mutex.withLock {
        val now = clock.instant()
        val day = QuestDay.from(now)
        val progress = todayQuestsUnlocked(userId, day, now.toEpochMilli())
        var xp = 0L
        val completed = buildList {
            progress.forEach { item ->
                if (item.complete && settings.tryClaimQuest(userId, item.quest.slot, day.epochDay)) {
                    xp += item.quest.xpReward
                    add(item.quest)
                }
            }
        }
        val comboMet = progress.size == DailyQuestGenerator.COUNT &&
            progress.all { it.complete } &&
            settings.tryClaimQuestCombo(userId, day.epochDay)
        if (comboMet) xp += Xp.QUEST_COMBO

        return QuestClaim(
            xp = xp,
            completed = completed,
            comboMet = comboMet,
        )
    }

    private suspend fun statsToday(userId: Long, day: QuestDay): DailyStats =
        database.withTransaction {
            DailyStats(
                reviews = reviewLogDao.countForQuestDay(
                    userId,
                    day.startMillis,
                    day.endMillis,
                ),
                correct = reviewLogDao.correctForQuestDay(
                    userId,
                    day.startMillis,
                    day.endMillis,
                ),
                newWords = reviewLogDao.newWordsForQuestDay(
                    userId,
                    day.startMillis,
                    day.endMillis,
                ),
                perDeckReviews = reviewLogDao.perDeckCountForQuestDay(
                    userId,
                    day.startMillis,
                    day.endMillis,
                ).associate { it.deckId to it.cnt },
            )
        }
}

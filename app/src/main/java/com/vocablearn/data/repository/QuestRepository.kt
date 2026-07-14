package com.vocablearn.data.repository

import androidx.room.withTransaction
import com.vocablearn.data.RewardClaimOutcome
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
import kotlinx.serialization.Serializable

data class QuestClaim(
    val xp: Long,
    val completed: List<DailyQuest>,
    val comboMet: Boolean,
)

/** Durable candidate rewards prepared before a settlement mutates DataStore. */
@Serializable
data class QuestClaimPlan(
    val epochDay: Int,
    val completed: List<DailyQuest>,
    val comboEligible: Boolean,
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
        claimPlanUnlocked(
            userId = userId,
            sessionKey = LEGACY_SESSION_KEY,
            plan = prepareCompletedClaimsUnlocked(userId),
            recoverOwnedClaims = false,
        )
    }

    /**
     * Freezes currently eligible rewards before a durable session settlement claims DataStore.
     * The returned plan can be safely persisted and replayed after process death.
     */
    suspend fun prepareCompletedClaims(userId: Long): QuestClaimPlan = mutex.withLock {
        prepareCompletedClaimsUnlocked(userId)
    }

    /**
     * Claims a previously persisted plan. Replays by [sessionKey] include rewards it already
     * owns, which lets the caller finish a Room XP credit interrupted after the DataStore edit.
     */
    suspend fun claimPrepared(
        userId: Long,
        sessionKey: String,
        plan: QuestClaimPlan,
    ): QuestClaim = mutex.withLock {
        claimPlanUnlocked(
            userId = userId,
            sessionKey = sessionKey,
            plan = plan,
            recoverOwnedClaims = true,
        )
    }

    private suspend fun prepareCompletedClaimsUnlocked(userId: Long): QuestClaimPlan {
        val now = clock.instant()
        val day = QuestDay.from(now)
        val progress = todayQuestsUnlocked(userId, day, now.toEpochMilli())
        val completed = progress.filter { it.complete }.map { it.quest }
        return QuestClaimPlan(
            epochDay = day.epochDay,
            completed = completed,
            comboEligible = progress.size == DailyQuestGenerator.COUNT && progress.all { it.complete },
        )
    }

    private suspend fun claimPlanUnlocked(
        userId: Long,
        sessionKey: String,
        plan: QuestClaimPlan,
        recoverOwnedClaims: Boolean,
    ): QuestClaim {
        var xp = 0L
        val completed = buildList {
            plan.completed.forEach { quest ->
                val outcome = settings.claimQuestForSession(
                    userId = userId,
                    slot = quest.slot,
                    sessionKey = sessionKey,
                    todayEpochDay = plan.epochDay,
                )
                if (outcome == RewardClaimOutcome.CLAIMED || (recoverOwnedClaims && outcome.isOwnedByCaller)) {
                    xp += quest.xpReward
                    add(quest)
                }
            }
        }
        val comboOutcome = if (plan.comboEligible) {
            settings.claimQuestComboForSession(
                userId = userId,
                sessionKey = sessionKey,
                todayEpochDay = plan.epochDay,
            )
        } else {
            RewardClaimOutcome.UNAVAILABLE
        }
        val comboMet = comboOutcome == RewardClaimOutcome.CLAIMED ||
            (recoverOwnedClaims && comboOutcome.isOwnedByCaller)
        if (comboMet) xp += Xp.QUEST_COMBO

        return QuestClaim(
            xp = xp,
            completed = completed,
            comboMet = comboMet,
        )
    }

    private companion object {
        const val LEGACY_SESSION_KEY = "legacy"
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

package com.vocablearn.data.repository

import androidx.room.withTransaction
import com.vocablearn.data.local.AchievementDao
import com.vocablearn.data.local.AchievementEntity
import com.vocablearn.data.local.DayCount
import com.vocablearn.data.local.LearnerEventDao
import com.vocablearn.data.local.LearnerEventEntity
import com.vocablearn.data.local.ProgressDao
import com.vocablearn.data.local.ReviewLogDao
import com.vocablearn.data.local.ReviewLogEntity
import com.vocablearn.data.local.SessionCompletionReceiptDao
import com.vocablearn.data.local.SessionCompletionReceiptEntity
import com.vocablearn.data.local.UserWordProgressEntity
import com.vocablearn.data.local.VocabDatabase
import com.vocablearn.data.local.WordWithProgress
import com.vocablearn.data.SettingsManager
import com.vocablearn.data.p2p.DeviceIdentityStore
import com.vocablearn.data.p2p.SyncIds
import com.vocablearn.data.p2p.sync.ReviewEventPayload
import com.vocablearn.domain.Badge
import com.vocablearn.domain.NextStep
import com.vocablearn.domain.NextStepRecommender
import com.vocablearn.domain.ReviewGrade
import com.vocablearn.domain.Sm2
import com.vocablearn.domain.Xp
import com.vocablearn.domain.curriculum.LearnScope
import com.vocablearn.domain.curriculum.UnitCatalog
import com.vocablearn.domain.practice.PracticeMode
import com.vocablearn.domain.quest.DailyQuest
import com.vocablearn.domain.quest.QuestDay
import com.vocablearn.domain.reward.BoostRules
import com.vocablearn.domain.reward.BoostType
import com.vocablearn.domain.reward.RewardEconomy
import com.vocablearn.domain.reward.StarSource
import com.vocablearn.domain.sync.SyncRecordKind
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.coroutines.flow.Flow
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class ReviewResult(val xpEarned: Long, val unlockedBadge: Badge?)
data class SessionResult(
    val bonusXp: Long,
    val unlockedBadge: Badge?,
    val dailyGoalMet: Boolean = false,
    val completedQuests: List<DailyQuest> = emptyList(),
    val questComboMet: Boolean = false,
)

/** One Home-dashboard refresh, computed from a single pass over the learner's data. */
data class DashboardBaseline(
    val nextStep: NextStep,
    val dueToday: Int,
    val learned: Int,
    val mastered: Int,
    val todayReviews: Int,
    val todayCorrect: Int,
    val forecast: List<DayCount>,
    val currentUnitUnseen: Int,
)

/** Frozen before a durable session mutates DataStore so recovery can replay the same claims. */
@Serializable
internal data class CrossStoreClaimPlan(
    val goalEpochDay: Int? = null,
    val questPlan: QuestClaimPlan? = null,
)

@Serializable
internal data class CrossStoreSessionReward(
    val bonusXp: Long,
    val dailyGoalMet: Boolean,
    val completedQuests: List<DailyQuest>,
    val questComboMet: Boolean,
)

@Singleton
class ReviewRepository @Inject constructor(
    private val progressDao: ProgressDao,
    private val reviewLogDao: ReviewLogDao,
    private val achievementDao: AchievementDao,
    private val userRepo: UserRepository,
    private val settings: SettingsManager,
    private val questRepo: QuestRepository,
    private val database: VocabDatabase,
    private val sessionCompletionReceiptDao: SessionCompletionReceiptDao,
    private val transactionRunner: TrailTransactionRunner,
    private val rewardRepo: RewardRepository,
    private val learnerEventDao: LearnerEventDao,
    private val identityStore: DeviceIdentityStore,
    private val clock: Clock,
) {
    private val receiptJson = Json { ignoreUnknownKeys = false }
    private val eventJson = Json { encodeDefaults = true }

    fun observeProgress(userId: Long): Flow<List<UserWordProgressEntity>> = progressDao.observeAllForUser(userId)
    fun observeAchievements(userId: Long): Flow<List<AchievementEntity>> = achievementDao.observeFor(userId)

    suspend fun dueQueue(userId: Long, limit: Int = 20): List<WordWithProgress> =
        progressDao.dueQueue(userId, System.currentTimeMillis(), limit)

    suspend fun reviewQueue(userId: Long, limit: Int = 30): List<WordWithProgress> =
        progressDao.reviewQueue(userId, System.currentTimeMillis(), limit)

    suspend fun newQueue(userId: Long, limit: Int = 10): List<WordWithProgress> =
        progressDao.newQueue(userId, limit)

    suspend fun newQueue(userId: Long, limit: Int, scope: LearnScope): List<WordWithProgress> =
        when (scope) {
            is LearnScope.Textbook -> progressDao.newQueueByTags(userId, scope.tags, limit)
            LearnScope.MyWords -> progressDao.newQueueOwned(userId, limit)
        }

    suspend fun newRemaining(userId: Long, scope: LearnScope): Int =
        when (scope) {
            is LearnScope.Textbook -> progressDao.newCountByTags(userId, scope.tags)
            LearnScope.MyWords -> progressDao.newCountOwned(userId)
        }

    suspend fun dueCount(userId: Long): Int = progressDao.dueCount(userId, System.currentTimeMillis())
    suspend fun nextDueAt(userId: Long): Long? = progressDao.nextDueAt(userId, System.currentTimeMillis())
    /**
     * Words due per local calendar day for the next [days] days. Bucketing happens here, not in
     * SQL, because `dueAt / 86400000` splits days on UTC boundaries — a UTC+8 learner would see
     * their forecast shifted by eight hours (and DST days would be wrong even at UTC).
     */
    suspend fun dueForecast(userId: Long, days: Int = 14): List<DayCount> {
        val zone = ZoneId.systemDefault()
        val today = todayDay().epochDay
        val endDay = today + days
        return progressDao.upcomingDueInstants(userId, clock.millis())
            .groupingBy { Instant.ofEpochMilli(it).atZone(zone).toLocalDate().toEpochDay().toInt() }
            .eachCount()
            .asSequence()
            .filter { it.key in today until endDay }
            .sortedBy { it.key }
            .map { (day, count) -> DayCount(dayBucket = day, cnt = count) }
            .toList()
    }

    suspend fun masteredCount(userId: Long): Int = progressDao.countMastered(
        userId = userId,
        state = UserWordProgressEntity.STATE_REVIEW,
        minRepetitions = Sm2.MASTERED_MIN_REPETITIONS,
        minIntervalDays = Sm2.MASTERED_MIN_INTERVAL_DAYS,
    )
    suspend fun learnedCount(userId: Long): Int = progressDao.learnedCount(userId)
    suspend fun newRemaining(totalWords: Int, userId: Long): Int =
        (totalWords - learnedCount(userId)).coerceAtLeast(0)

    /** Submit one review grade; persists SM-2 state, logs the review, awards XP, and unlocks achievements. */
    suspend fun submitReview(
        userId: Long,
        word: WordWithProgress,
        grade: ReviewGrade,
        xpBoostActive: Boolean = false,
        mode: PracticeMode? = null,
    ): ReviewResult =
        database.withTransaction {
            submitReviewInTransaction(userId, word, grade, xpBoostActive, mode)
        }

    /**
     * Shared atomic grading core for regular sessions and Word Isles trails.
     * Callers must already be executing in the same [VocabDatabase] transaction.
     * [mode] is a mode-weighted XP hint (design §P3) — omit it for call sites that don't know
     * the practice mode; XP falls back to the base rate. It never changes SM-2 scheduling.
     */
    internal suspend fun submitReviewInTransaction(
        userId: Long,
        word: WordWithProgress,
        grade: ReviewGrade,
        xpBoostActive: Boolean = false,
        mode: PracticeMode? = null,
    ): ReviewResult {
        val now = System.currentTimeMillis()
        val current = if (word.state == UserWordProgressEntity.STATE_NEW && word.repetitions == 0) null
                      else progressDao.get(userId, word.wordId)
        val effectiveGrade = promoteToEasyIfMastered(current, grade)
        val updated = Sm2.schedule(
            current = current,
            userId = userId,
            wordId = word.wordId,
            grade = effectiveGrade,
            now = now,
            difficulty = word.difficulty,
        )
        progressDao.upsert(updated)
        reviewLogDao.insert(
            ReviewLogEntity(
                userId = userId,
                wordId = word.wordId,
                reviewedAt = now,
                grade = effectiveGrade.quality,
                correct = effectiveGrade.correct,
            ),
        )

        val isNew = current == null
        val xp = BoostRules.applyXpBoost(Xp.forGrade(effectiveGrade, isNew, mode), xpBoostActive)
        userRepo.addXp(userId, xp, source = "review")
        appendReviewEvents(userId, word, effectiveGrade, now)
        if (effectiveGrade.correct) {
            rewardRepo.grantStars(
                userId,
                RewardEconomy.starsForCorrectAnswer(),
                StarSource.REVIEW_CORRECT,
                receiptKey = null, // many per session; ledger without receipt is fine
            )
        }

        // Check badge unlocks
        val badge: Badge? = checkBadgeUnlocks(userId)
        return ReviewResult(xp, badge)
    }

    /**
     * A clean recall of a word the scheduler already considers well-retained earns EASY rather
     * than GOOD, so its interval grows at 1.3x instead of the base rate. Without this the
     * quality-5 branch of [Sm2.schedule] was unreachable: every correct answer was GOOD, so
     * `ReviewGrade.EASY` never occurred and its interval bonus was dead code.
     *
     * Only GOOD is promoted — HARD means a near-miss and must keep its shorter interval.
     */
    private fun promoteToEasyIfMastered(
        current: UserWordProgressEntity?,
        grade: ReviewGrade,
    ): ReviewGrade {
        if (grade != ReviewGrade.GOOD || current == null) return grade
        val retained = current.repetitions >= Sm2.MASTERED_MIN_REPETITIONS &&
            current.intervalDays >= Sm2.MASTERED_MIN_INTERVAL_DAYS
        return if (retained) ReviewGrade.EASY else grade
    }

    /** Ends a session. A [completionKey] makes both Room and DataStore-backed rewards recoverable. */
    suspend fun finishSession(
        userId: Long,
        allCorrect: Boolean,
        completionKey: String? = null,
    ): SessionResult {
        if (completionKey == null) {
            val room = settleRoomSessionRewards(userId, allCorrect)
            val crossStore = settleDataStoreSessionClaims(userId)
            return SessionResult(
                bonusXp = room.bonusXp + crossStore.bonusXp,
                unlockedBadge = room.unlockedBadge,
                dailyGoalMet = crossStore.dailyGoalMet,
                completedQuests = crossStore.completedQuests,
                questComboMet = crossStore.questComboMet,
            )
        }

        reconcileCompletedCrossStoreClaims(userId)
        val receipt = transactionRunner.inTransaction {
            sessionCompletionReceiptDao.get(userId, completionKey) ?: run {
                val reward = settleRoomSessionRewards(userId, allCorrect, completionKey)
                val created = SessionCompletionReceiptEntity(
                    userId = userId,
                    sessionKey = completionKey,
                    roomBonusXp = reward.bonusXp,
                    unlockedBadgeKey = reward.unlockedBadge?.key,
                )
                sessionCompletionReceiptDao.insert(created)
                created
            }
        }
        val crossStore = settleKeyedDataStoreClaims(userId, completionKey, receipt)
        return SessionResult(
            bonusXp = receipt.roomBonusXp + crossStore.bonusXp,
            unlockedBadge = receipt.unlockedBadgeKey?.let(Badge::fromKey),
            dailyGoalMet = crossStore.dailyGoalMet,
            completedQuests = crossStore.completedQuests,
            questComboMet = crossStore.questComboMet,
        )
    }

    private suspend fun settleRoomSessionRewards(
        userId: Long,
        allCorrect: Boolean,
        completionKey: String? = null,
    ): RoomSessionReward {
        var bonus = 0L
        var badge: Badge? = null
        if (allCorrect) {
            bonus += Xp.PERFECT_SESSION
            if (unlockAchievement(userId, Badge.PERFECT_DAY.key)) badge = Badge.PERFECT_DAY
        }
        val streak = userRepo.touchStreak(userId) {
            rewardRepo.tryConsumeBoost(userId, BoostType.STREAK_SHIELD)
        }
        if (streak > 1) {
            bonus += Xp.STREAK_DAY_BONUS
        }
        // Check streak badges (highest tier first)
        if (streak >= 30 && unlockAchievement(userId, Badge.UNSTOPPABLE.key) && badge == null) badge = Badge.UNSTOPPABLE
        if (streak >= 7 && unlockAchievement(userId, Badge.ON_FIRE.key) && badge == null) badge = Badge.ON_FIRE
        if (streak >= 3 && unlockAchievement(userId, Badge.HOT_STREAK.key) && badge == null) badge = Badge.HOT_STREAK
        if (bonus > 0) userRepo.addXp(userId, bonus)
        if (completionKey != null) {
            rewardRepo.grantStars(
                userId,
                RewardEconomy.starsForSessionBonus(),
                StarSource.SESSION_BONUS,
                receiptKey = "session-stars:$completionKey",
            )
        }
        return RoomSessionReward(bonusXp = bonus, unlockedBadge = badge)
    }

    private suspend fun settleDataStoreSessionClaims(userId: Long): CrossStoreSessionReward {
        var bonus = 0L
        var goalMet = false
        val target = settings.dailyGoalNow(userId)
        if (todayReviews(userId) >= target && settings.tryClaimGoalBonus(userId)) {
            bonus += Xp.DAILY_GOAL_BONUS
            goalMet = true
        }

        // ponytail: ordinary unkeyed sessions predate durable settlement; pass a completion key
        // from their persistent session owner to use the receipt-backed recovery path above.
        val questClaim = questRepo.claimCompleted(userId)
        bonus += questClaim.xp
        if (bonus > 0) userRepo.addXp(userId, bonus)
        return CrossStoreSessionReward(
            bonusXp = bonus,
            dailyGoalMet = goalMet,
            completedQuests = questClaim.completed,
            questComboMet = questClaim.comboMet,
        )
    }

    private suspend fun settleKeyedDataStoreClaims(
        userId: Long,
        completionKey: String,
        initialReceipt: SessionCompletionReceiptEntity,
    ): CrossStoreSessionReward {
        initialReceipt.crossStoreResultJson?.let(::decodeCrossStoreResult)?.let { return it }

        val receipt = if (initialReceipt.crossStorePlanJson != null) {
            initialReceipt
        } else {
            val planJson = receiptJson.encodeToString(prepareCrossStoreClaimPlan(userId))
            transactionRunner.inTransaction {
                sessionCompletionReceiptDao.persistCrossStorePlanIfAbsent(userId, completionKey, planJson)
                requireNotNull(sessionCompletionReceiptDao.get(userId, completionKey))
            }
        }
        receipt.crossStoreResultJson?.let(::decodeCrossStoreResult)?.let { return it }
        val plan = decodeCrossStorePlan(requireNotNull(receipt.crossStorePlanJson))
        val attempted = claimCrossStorePlan(userId, completionKey, plan)
        val resultJson = receiptJson.encodeToString(attempted)

        return transactionRunner.inTransaction {
            val latest = requireNotNull(sessionCompletionReceiptDao.get(userId, completionKey))
            latest.crossStoreResultJson?.let(::decodeCrossStoreResult) ?: run {
                if (attempted.bonusXp > 0L) userRepo.addXp(userId, attempted.bonusXp)
                sessionCompletionReceiptDao.updateCrossStoreResultIfAbsent(userId, completionKey, resultJson)
                requireNotNull(sessionCompletionReceiptDao.get(userId, completionKey)).crossStoreResultJson
                    ?.let(::decodeCrossStoreResult)
                    ?: attempted
            }
        }
    }

    private suspend fun prepareCrossStoreClaimPlan(userId: Long): CrossStoreClaimPlan {
        val goalEpochDay = todayDay().epochDay
        val goalEligible = todayReviews(userId) >= settings.dailyGoalNow(userId)
        val questPlan = questRepo.prepareCompletedClaims(userId)
        return CrossStoreClaimPlan(
            goalEpochDay = goalEpochDay.takeIf { goalEligible },
            questPlan = questPlan.takeIf {
                it.completed.isNotEmpty() || it.comboEligible
            },
        )
    }

    private suspend fun claimCrossStorePlan(
        userId: Long,
        completionKey: String,
        plan: CrossStoreClaimPlan,
    ): CrossStoreSessionReward {
        val goalMet = plan.goalEpochDay?.let { epochDay ->
            settings.claimGoalBonusForSession(userId, completionKey, epochDay).isOwnedByCaller
        } ?: false
        val questClaim = plan.questPlan?.let {
            questRepo.claimPrepared(userId, completionKey, it)
        } ?: QuestClaim(0L, emptyList(), false)
        return CrossStoreSessionReward(
            bonusXp = (if (goalMet) Xp.DAILY_GOAL_BONUS else 0L) + questClaim.xp,
            dailyGoalMet = goalMet,
            completedQuests = questClaim.completed,
            questComboMet = questClaim.comboMet,
        )
    }

    /**
     * Rebuilds DataStore claim ownership after a Room-only backup restore. Completed receipts
     * already include their Room XP, so they reserve claims without awarding anything again.
     */
    private suspend fun reconcileCompletedCrossStoreClaims(userId: Long) {
        sessionCompletionReceiptDao.completedCrossStoreReceiptsForUser(userId).forEach { receipt ->
            val plan = decodeCrossStorePlan(requireNotNull(receipt.crossStorePlanJson))
            val result = decodeCrossStoreResult(requireNotNull(receipt.crossStoreResultJson))
            if (result.dailyGoalMet) {
                settings.claimGoalBonusForSession(
                    userId,
                    receipt.sessionKey,
                    requireNotNull(plan.goalEpochDay),
                )
            }
            val questPlan = plan.questPlan
            if (questPlan != null) {
                result.completedQuests.forEach { quest ->
                    settings.claimQuestForSession(
                        userId = userId,
                        slot = quest.slot,
                        sessionKey = receipt.sessionKey,
                        todayEpochDay = questPlan.epochDay,
                    )
                }
                if (result.questComboMet) {
                    settings.claimQuestComboForSession(
                        userId = userId,
                        sessionKey = receipt.sessionKey,
                        todayEpochDay = questPlan.epochDay,
                    )
                }
            }
        }
    }

    private fun decodeCrossStorePlan(raw: String): CrossStoreClaimPlan =
        try {
            receiptJson.decodeFromString(raw)
        } catch (error: Exception) {
            throw IllegalStateException("Invalid durable session claim plan", error)
        }

    private fun decodeCrossStoreResult(raw: String): CrossStoreSessionReward =
        try {
            receiptJson.decodeFromString(raw)
        } catch (error: Exception) {
            throw IllegalStateException("Invalid durable session claim result", error)
        }

    suspend fun unlockAchievement(userId: Long, key: String): Boolean {
        if (achievementDao.has(userId, key)) return false
        achievementDao.unlock(AchievementEntity(userId = userId, key = key))
        userRepo.addXp(userId, Xp.ACHIEVEMENT_UNLOCK)
        return true
    }

    suspend fun achievementCount(userId: Long): Int = achievementDao.count(userId)
    suspend fun todayReviews(userId: Long): Int = reviewLogDao.countSince(userId, todayDay().startMillis)
    suspend fun todayCorrect(userId: Long): Int = reviewLogDao.correctSince(userId, todayDay().startMillis)

    /**
     * Wipes one learner's learning record: SM-2 states, review history, badges, XP/streak,
     * Word Isles stars + any in-flight trail, session receipts, and the P2P event log.
     * Rewards (stars/boosts/flair), settings, decks, and words stay; quest claims already
     * settled for today keep their ownership so nothing can be double-claimed.
     * // ponytail: P2P family peers keep their copy of pre-reset events; a reset is a
     * local-device operation and is not synced.
     */
    suspend fun resetAllLearning(userId: Long) = transactionRunner.inTransaction {
        progressDao.resetForUser(userId)
        reviewLogDao.deleteForUser(userId)
        achievementDao.deleteForUser(userId)
        userRepo.resetStats(userId)
        database.trailDao().deleteSessionForInvalidation(userId)
        database.trailDao().deleteStepsForUser(userId)
        database.trailDao().deleteIslandProgressForUser(userId)
        sessionCompletionReceiptDao.deleteForUser(userId)
        learnerEventDao.deleteForUser(userId)
    }

    /** The forgetting-curve-driven "what should I learn next" recommendation. */
    suspend fun recommendNext(userId: Long): NextStep = dashboardBaseline(userId).nextStep

    /**
     * Everything the Home dashboard needs from this repository, in one pass. The dashboard is
     * re-read on every resume and at least every 15 minutes, and it previously asked for the
     * same numbers from several places: `recommendNext` internally ran its own due/new/due-at
     * lookups, the ViewModel then asked for the same ones again, and `todayReviews` — which
     * walks the review log for today — was queried twice (review count + daily-goal ring).
     */
    suspend fun dashboardBaseline(userId: Long): DashboardBaseline {
        val scope = UnitCatalog.scopeFor(UnitCatalog.resolve(settings.currentUnitIdNow(userId)))
        val due = dueCount(userId)
        val newInUnit = newRemaining(userId, scope)
        val reviews = todayReviews(userId)
        return DashboardBaseline(
            nextStep = NextStepRecommender.recommend(
                dueReviews = due,
                newAvailable = newInUnit,
                nextDueAt = nextDueAt(userId),
                isStreakAtRisk = isStreakAtRisk(userId),
            ),
            dueToday = due,
            learned = learnedCount(userId),
            mastered = masteredCount(userId),
            todayReviews = reviews,
            todayCorrect = todayCorrect(userId),
            forecast = dueForecast(userId, 14),
            currentUnitUnseen = newInUnit,
        )
    }

    private suspend fun appendReviewEvents(
        userId: Long,
        word: WordWithProgress,
        grade: ReviewGrade,
        now: Long,
    ) {
        // XP_EVENT is emitted inside UserRepository.addXp so all XP paths stay idempotent.
        val deviceId = runCatching { identityStore.ensureDeviceId() }.getOrDefault("local")
        learnerEventDao.insert(
            LearnerEventEntity(
                eventId = UUID.randomUUID().toString(),
                userId = userId,
                kind = SyncRecordKind.REVIEW_EVENT.name,
                payloadJson = eventJson.encodeToString(
                    ReviewEventPayload(
                        wordSyncId = SyncIds.word(word.wordId),
                        wordId = word.wordId,
                        gradeQuality = grade.quality,
                        reviewedAt = now,
                    ),
                ),
                createdAt = now,
                deviceId = deviceId,
                lamport = now,
            ),
        )
    }

    private suspend fun checkBadgeUnlocks(userId: Long): Badge? {
        val user = userRepo.get(userId) ?: return null
        val totalReviews = reviewLogDao.countSince(userId, 0) // all-time
        if (totalReviews == 1 && unlockAchievement(userId, Badge.FIRST_STEPS.key)) return Badge.FIRST_STEPS

        val learned = progressDao.learnedCount(userId)
        if (learned >= 50 && unlockAchievement(userId, Badge.COLLECTOR.key)) return Badge.COLLECTOR

        if (user.totalXp >= 1000 && unlockAchievement(userId, Badge.CENTURION.key)) return Badge.CENTURION

        return null
    }

    private suspend fun isStreakAtRisk(userId: Long): Boolean {
        val user = userRepo.get(userId) ?: return false
        if (user.streakDays == 0) return false
        return user.lastStreakDay < todayDay().epochDay
    }

    private fun todayDay(): QuestDay = QuestDay.from(clock, ZoneId.systemDefault())

    private data class RoomSessionReward(
        val bonusXp: Long,
        val unlockedBadge: Badge?,
    )

}

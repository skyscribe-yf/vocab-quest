package com.vocablearn.data.repository

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vocablearn.data.SettingsManager
import com.vocablearn.data.RewardClaimOutcome
import com.vocablearn.data.local.SessionCompletionReceiptEntity
import com.vocablearn.data.local.UserEntity
import com.vocablearn.data.local.VocabDatabase
import com.vocablearn.data.local.WordEntity
import com.vocablearn.data.p2p.DeviceIdentityStore
import com.vocablearn.domain.ReviewGrade
import com.vocablearn.domain.Xp
import com.vocablearn.domain.quest.QuestDay
import com.vocablearn.domain.wordisles.WordIsles
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TrailRepositoryCompletionAndroidTest {

    private lateinit var database: VocabDatabase
    private lateinit var settingsScope: CoroutineScope
    private lateinit var settingsFile: File
    private lateinit var settings: SettingsManager
    private lateinit var trailRepository: TrailRepository
    private lateinit var reviewRepository: ReviewRepository
    private var learnerId = 0L

    @Before
    fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, VocabDatabase::class.java).build()
        settingsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        settingsFile = File(
            context.cacheDir,
            "trail-completion-${UUID.randomUUID()}.preferences_pb",
        )
        settings = SettingsManager(
            PreferenceDataStoreFactory.create(scope = settingsScope) { settingsFile },
        )
        learnerId = database.userDao().insert(UserEntity(name = "Learner", avatarSeed = "learner"))
        settings.setDailyGoal(learnerId, 6)
        repeat(WordIsles.TRAIL_QUESTION_COUNT) { index ->
            database.wordDao().insert(
                WordEntity(
                    text = "word-$index",
                    definition = "definition-$index",
                    example = "word-$index belongs in this sentence.",
                ),
            )
        }

        val transactionRunner = RoomTrailTransactionRunner(database)
        reviewRepository = ReviewRepository(
            progressDao = database.progressDao(),
            reviewLogDao = database.reviewLogDao(),
            achievementDao = database.achievementDao(),
            userRepo = UserRepository(
                database.userDao(),
                database.learnerSettingsDao(),
                database.learnerEventDao(),
                DeviceIdentityStore(database.deviceMetaDao()),
            ),
            settings = settings,
            questRepo = QuestRepository(
                reviewLogDao = database.reviewLogDao(),
                deckDao = database.deckDao(),
                settings = settings,
                database = database,
                clock = clock,
            ),
            database = database,
            sessionCompletionReceiptDao = database.sessionCompletionReceiptDao(),
            transactionRunner = transactionRunner,
            rewardRepo = RewardRepository(
                rewardDao = database.rewardDao(),
                transactionRunner = transactionRunner,
                clock = clock,
                learnerEventDao = database.learnerEventDao(),
                identityStore = DeviceIdentityStore(database.deviceMetaDao()),
            ),
            learnerEventDao = database.learnerEventDao(),
            identityStore = DeviceIdentityStore(database.deviceMetaDao()),
            clock = Clock.systemDefaultZone(),
        )
        trailRepository = TrailRepository(
            trailDao = database.trailDao(),
            reviewRepository = reviewRepository,
            wordRepository = WordRepository(
                database.wordDao(),
                database.deckDao(),
                database.progressDao(),
                database.reviewLogDao(),
                transactionRunner,
                database,
            ),
            settings = settings,
            transactionRunner = transactionRunner,
            clock = clock,
        )
    }

    @After
    fun tearDown() {
        database.close()
        settingsScope.cancel()
        settingsFile.delete()
    }

    @Test
    fun twoConcurrentCompletionsAwardOneReceiptOneIslandIncrementAndOneRoomReward() = runBlocking {
        preparePerfectTrail()
        preclaimCrossStoreQuestRewards()
        val completionKey = requireNotNull(database.trailDao().activeSession(learnerId)).sessionKey
        val xpBeforeCompletion = requireNotNull(database.userDao().byId(learnerId)).totalXp
        val achievementsBeforeCompletion = database.achievementDao().count(learnerId)

        val outcomes = simultaneousCompletions()

        assertEquals(1, outcomes.count { it is TrailCompletionResult.Completed })
        assertEquals(1, outcomes.count { it == TrailCompletionResult.NotReady })
        assertNull(database.trailDao().activeTrail(learnerId))

        val receipts = database.backupDao().exportSnapshot().completionReceipts
            .filter { it.userId == learnerId && it.sessionKey == completionKey }
        assertEquals(1, receipts.size)
        val receipt = receipts.single()
        assertEquals(Xp.PERFECT_SESSION, receipt.roomBonusXp)

        val progress = database.trailDao().islandProgressForUser(learnerId).single()
        assertEquals("definition_dock", progress.islandId)
        assertEquals(3, progress.totalStars)
        assertEquals(1, progress.completedTrails)
        assertEquals(3, database.trailDao().totalStars(learnerId))

        val xpAfterCompletion = requireNotNull(database.userDao().byId(learnerId)).totalXp
        assertEquals(
            Xp.PERFECT_SESSION + Xp.ACHIEVEMENT_UNLOCK,
            xpAfterCompletion - xpBeforeCompletion,
        )
        assertEquals(
            achievementsBeforeCompletion + 1,
            database.achievementDao().count(learnerId),
        )
    }

    @Test
    fun keyedSettlementRecoversDataStoreClaimOnceAndSkipsItAfterReceiptCompletion() = runBlocking {
        val completionKey = "recover-after-datastore-claim"
        val day = UserRepository.todayEpochDay()
        database.sessionCompletionReceiptDao().insert(
            SessionCompletionReceiptEntity(
                userId = learnerId,
                sessionKey = completionKey,
                roomBonusXp = 0L,
                crossStorePlanJson = Json.encodeToString(
                    CrossStoreClaimPlan(goalEpochDay = day),
                ),
            ),
        )
        assertEquals(
            RewardClaimOutcome.CLAIMED,
            settings.claimGoalBonusForSession(learnerId, completionKey, day),
        )
        val xpBeforeRecovery = requireNotNull(database.userDao().byId(learnerId)).totalXp

        val recovered = reviewRepository.finishSession(
            userId = learnerId,
            allCorrect = false,
            completionKey = completionKey,
        )
        val retried = reviewRepository.finishSession(
            userId = learnerId,
            allCorrect = false,
            completionKey = completionKey,
        )

        assertEquals(Xp.DAILY_GOAL_BONUS, recovered.bonusXp)
        assertEquals(Xp.DAILY_GOAL_BONUS, retried.bonusXp)
        assertEquals(
            xpBeforeRecovery + Xp.DAILY_GOAL_BONUS,
            requireNotNull(database.userDao().byId(learnerId)).totalXp,
        )
        assertTrue(
            requireNotNull(database.sessionCompletionReceiptDao().get(learnerId, completionKey))
                .crossStoreResultJson != null,
        )
    }

    @Test
    fun restoredCompletedReceiptReservesDailyClaimBeforeANewTrailSettles() = runBlocking {
        val day = UserRepository.todayEpochDay()
        val planJson = Json.encodeToString(CrossStoreClaimPlan(goalEpochDay = day))
        database.sessionCompletionReceiptDao().insert(
            SessionCompletionReceiptEntity(
                userId = learnerId,
                sessionKey = "restored-trail-a",
                roomBonusXp = 0L,
                crossStorePlanJson = planJson,
                crossStoreResultJson = Json.encodeToString(
                    CrossStoreSessionReward(
                        bonusXp = Xp.DAILY_GOAL_BONUS,
                        dailyGoalMet = true,
                        completedQuests = emptyList(),
                        questComboMet = false,
                    ),
                ),
            ),
        )
        database.sessionCompletionReceiptDao().insert(
            SessionCompletionReceiptEntity(
                userId = learnerId,
                sessionKey = "new-trail-b",
                roomBonusXp = 0L,
                crossStorePlanJson = planJson,
            ),
        )
        val user = requireNotNull(database.userDao().byId(learnerId))
        database.userDao().update(user.copy(totalXp = Xp.DAILY_GOAL_BONUS))

        val result = reviewRepository.finishSession(
            userId = learnerId,
            allCorrect = false,
            completionKey = "new-trail-b",
        )

        assertEquals(0L, result.bonusXp)
        assertEquals(
            Xp.DAILY_GOAL_BONUS,
            requireNotNull(database.userDao().byId(learnerId)).totalXp,
        )
        assertEquals(
            RewardClaimOutcome.OWNED,
            settings.claimGoalBonusForSession(learnerId, "restored-trail-a", day),
        )
        assertEquals(
            RewardClaimOutcome.OWNED_BY_OTHER,
            settings.claimGoalBonusForSession(learnerId, "new-trail-b", day),
        )
    }

    private suspend fun preparePerfectTrail() {
        assertTrue(
            trailRepository.getOrCreateTrail(learnerId, "definition_dock") is TrailLoadResult.Active,
        )
        repeat(WordIsles.TRAIL_QUESTION_COUNT) { position ->
            val active = trailRepository.loadActiveTrail(learnerId) as TrailLoadResult.Active
            assertEquals(position, active.trail.currentPosition)
            assertTrue(
                trailRepository.answerCurrentQuestion(
                    userId = learnerId,
                    position = position,
                    grade = ReviewGrade.GOOD,
                ) is TrailAnswerResult.Graded,
            )
            if (position < WordIsles.TRAIL_QUESTION_COUNT - 1) {
                assertTrue(trailRepository.advanceFromFeedback(learnerId, position))
            }
        }
    }

    private suspend fun preclaimCrossStoreQuestRewards() {
        val day = QuestDay.from(clock.instant()).epochDay
        repeat(3) { slot ->
            assertTrue(settings.tryClaimQuest(learnerId, slot, day))
        }
        assertTrue(settings.tryClaimQuestCombo(learnerId, day))
    }

    private suspend fun simultaneousCompletions(): List<TrailCompletionResult> = coroutineScope {
        val waiting = AtomicInteger()
        val allWaiting = CompletableDeferred<Unit>()
        val start = CompletableDeferred<Unit>()
        val completions = List(2) {
            async(Dispatchers.Default) {
                if (waiting.incrementAndGet() == 2) allWaiting.complete(Unit)
                start.await()
                trailRepository.completeTrail(learnerId)
            }
        }
        allWaiting.await()
        start.complete(Unit)
        completions.awaitAll()
    }

    private companion object {
        val clock: Clock = Clock.fixed(Instant.parse("2026-01-15T12:00:00Z"), ZoneOffset.UTC)
    }
}

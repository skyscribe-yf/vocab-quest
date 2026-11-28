package com.vocablearn.data.local

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vocablearn.data.SettingsManager
import com.vocablearn.data.p2p.DeviceIdentityStore
import com.vocablearn.data.repository.QuestRepository
import com.vocablearn.data.repository.RewardRepository
import com.vocablearn.data.repository.ReviewRepository
import com.vocablearn.data.repository.RoomTrailTransactionRunner
import com.vocablearn.data.repository.UserRepository
import com.vocablearn.domain.Xp
import kotlinx.coroutines.runBlocking
import java.time.Clock
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TrailDaoQuestTest {

    private lateinit var database: VocabDatabase
    private lateinit var trailDao: TrailDao
    private var learnerId = 0L
    private var siblingId = 0L

    @Before
    fun setUp() = runBlocking {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            VocabDatabase::class.java,
        ).build()
        trailDao = database.trailDao()
        learnerId = database.userDao().insert(UserEntity(name = "Learner", avatarSeed = "learner"))
        siblingId = database.userDao().insert(UserEntity(name = "Sibling", avatarSeed = "sibling"))
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun activeTrailsAreUserScopedOrderedAndLimitedToOneSessionPerUser() = runBlocking {
        trailDao.insertTrail(session(learnerId, islandId = "definition_dock"), steps(learnerId).reversed())
        trailDao.insertTrail(session(siblingId, islandId = "synonym_shore"), steps(siblingId))

        val learnerTrail = requireNotNull(trailDao.activeTrail(learnerId))
        assertEquals("definition_dock", learnerTrail.session.islandId)
        assertEquals((0 until 5).toList(), learnerTrail.steps.map { it.position })
        assertEquals("synonym_shore", requireNotNull(trailDao.activeTrail(siblingId)).session.islandId)

        try {
            trailDao.insertSession(session(learnerId, islandId = "listening_lagoon"))
            throw AssertionError("A second active session should violate the user primary key")
        } catch (_: SQLiteConstraintException) {
            // Expected: userId is the active_trails primary key.
        }
    }

    @Test
    fun conditionalAnswerUpdateSucceedsOnceThenFailsAndAbandonDeletesOnlyThatUsersTrail() = runBlocking {
        trailDao.insertTrail(session(learnerId), steps(learnerId))
        trailDao.insertTrail(session(siblingId), steps(siblingId))

        assertEquals(
            1,
            trailDao.markAnsweredIfCurrent(
                userId = learnerId,
                position = 0,
                gradeQuality = 4,
                correct = true,
                xpEarned = 8L,
                answeredAt = 100L,
            ),
        )
        assertEquals(
            0,
            trailDao.markAnsweredIfCurrent(
                userId = learnerId,
                position = 0,
                gradeQuality = 4,
                correct = true,
                xpEarned = 8L,
                answeredAt = 101L,
            ),
        )
        assertEquals(1, trailDao.abandonTrail(learnerId))

        assertNull(trailDao.activeTrail(learnerId))
        assertTrue(trailDao.activeSteps(learnerId).isEmpty())
        assertEquals(5, requireNotNull(trailDao.activeTrail(siblingId)).steps.size)
    }

    @Test
    fun settlingTrailCannotBeAbandonedWhileItsCompletionIsReserved() = runBlocking {
        trailDao.insertTrail(
            session(
                learnerId,
                phase = "SETTLING",
                currentPosition = 4,
                sessionKey = "reserved-key",
            ),
            steps(learnerId),
        )

        assertEquals(0, trailDao.abandonTrail(learnerId))
        assertEquals("SETTLING", requireNotNull(trailDao.activeTrail(learnerId)).session.phase)
        assertEquals(5, trailDao.activeSteps(learnerId).size)
    }

    @Test
    fun recoveryInvalidationClearsCorruptSettlingTrailForReplacement() = runBlocking {
        trailDao.insertTrail(
            session(
                learnerId,
                phase = "SETTLING",
                currentPosition = 4,
                sessionKey = "corrupt-key",
            ),
            steps(learnerId),
        )

        assertEquals(0, trailDao.abandonTrail(learnerId))
        assertEquals(1, trailDao.invalidateTrailForRecovery(learnerId))
        assertNull(trailDao.activeTrail(learnerId))
        assertTrue(trailDao.activeSteps(learnerId).isEmpty())

        trailDao.insertTrail(session(learnerId, sessionKey = "replacement-key"), steps(learnerId))
        assertEquals("replacement-key", requireNotNull(trailDao.activeTrail(learnerId)).session.sessionKey)
    }

    @Test
    fun islandProgressUpsertAccumulatesStarsPerUserOnly() = runBlocking {
        trailDao.incrementIslandProgress(learnerId, "definition_dock", 3)
        trailDao.incrementIslandProgress(learnerId, "definition_dock", 2)
        trailDao.incrementIslandProgress(siblingId, "definition_dock", 1)

        assertEquals(5, trailDao.totalStars(learnerId))
        assertEquals(1, trailDao.totalStars(siblingId))
        val learnerProgress = trailDao.islandProgressForUser(learnerId).single()
        assertEquals(5, learnerProgress.totalStars)
        assertEquals(2, learnerProgress.completedTrails)
    }

    @Test
    fun totalStarsIgnoresRowsForUnknownIslandIds() = runBlocking {
        trailDao.incrementIslandProgress(learnerId, "definition_dock", 3)
        trailDao.insertIslandProgress(
            IslandProgressEntity(
                userId = learnerId,
                islandId = "fake_island",
                totalStars = 99,
                completedTrails = 33,
            ),
        )

        assertEquals(3, trailDao.totalStars(learnerId))
    }

    @Test
    fun keyedReceiptSettlementAwardsNonzeroXpAndSettlingFinalizationAwardsStarsOnce() = runBlocking {
        val settings = SettingsManager.from(ApplicationProvider.getApplicationContext())
        val transactionRunner = RoomTrailTransactionRunner(database)
        val reviewRepository = ReviewRepository(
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
                clock = Clock.systemUTC(),
            ),
            database = database,
            sessionCompletionReceiptDao = database.sessionCompletionReceiptDao(),
            transactionRunner = transactionRunner,
            rewardRepo = RewardRepository(
                rewardDao = database.rewardDao(),
                transactionRunner = transactionRunner,
                clock = Clock.systemUTC(),
                learnerEventDao = database.learnerEventDao(),
                identityStore = DeviceIdentityStore(database.deviceMetaDao()),
            ),
            learnerEventDao = database.learnerEventDao(),
            identityStore = DeviceIdentityStore(database.deviceMetaDao()),
            clock = Clock.systemDefaultZone(),
        )
        reviewRepository.finishSession(learnerId, allCorrect = true, completionKey = "stable-trail-key")
        reviewRepository.finishSession(learnerId, allCorrect = true, completionKey = "stable-trail-key")

        trailDao.insertTrail(
            session(
                learnerId,
                phase = "SETTLING",
                currentPosition = 4,
                sessionKey = "stable-trail-key",
            ),
            steps(learnerId),
        )
        val firstDelete = database.withTransaction {
            trailDao.deleteSettlingTrailIfCurrent(learnerId, 4, "stable-trail-key").also { deleted ->
                if (deleted == 1) {
                    trailDao.deleteStepsForUser(learnerId)
                    trailDao.incrementIslandProgress(learnerId, "definition_dock", 3)
                }
            }
        }
        val retryDelete = database.withTransaction {
            trailDao.deleteSettlingTrailIfCurrent(learnerId, 4, "stable-trail-key").also { deleted ->
                if (deleted == 1) trailDao.incrementIslandProgress(learnerId, "definition_dock", 3)
            }
        }

        assertEquals(1, firstDelete)
        assertEquals(0, retryDelete)
        assertEquals(3, trailDao.totalStars(learnerId))
        assertEquals(
            Xp.PERFECT_SESSION + Xp.ACHIEVEMENT_UNLOCK,
            requireNotNull(database.userDao().byId(learnerId)).totalXp,
        )
        assertEquals(
            1,
            database.backupDao().exportSnapshot().completionReceipts.count {
                it.userId == learnerId && it.sessionKey == "stable-trail-key"
            },
        )
        assertEquals(
            Xp.PERFECT_SESSION,
            requireNotNull(
                database.sessionCompletionReceiptDao().get(learnerId, "stable-trail-key"),
            ).roomBonusXp,
        )
    }

    private fun session(
        userId: Long,
        islandId: String = "definition_dock",
        phase: String = "QUESTION",
        currentPosition: Int = 0,
        sessionKey: String = "trail-$userId",
    ) = ActiveTrailEntity(
        userId = userId,
        islandId = islandId,
        currentPosition = currentPosition,
        phase = phase,
        createdAt = 1L,
        updatedAt = 1L,
        sessionKey = sessionKey,
    )

    private fun steps(userId: Long): List<ActiveTrailStepEntity> =
        (0 until 5).map { position ->
            ActiveTrailStepEntity(
                userId = userId,
                position = position,
                wordId = position + 1L,
                questionJson = """{"wordId":${position + 1}}""",
            )
        }
}

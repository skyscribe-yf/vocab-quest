package com.vocablearn.data.repository

import com.vocablearn.data.SettingsManager
import com.vocablearn.data.RewardClaimOutcome
import com.vocablearn.data.local.AchievementDao
import com.vocablearn.data.local.LearnerEventDao
import com.vocablearn.data.local.ProgressDao
import com.vocablearn.data.local.ReviewLogDao
import com.vocablearn.data.local.SessionCompletionReceiptDao
import com.vocablearn.data.local.SessionCompletionReceiptEntity
import com.vocablearn.data.local.VocabDatabase
import com.vocablearn.data.p2p.DeviceIdentityStore
import com.vocablearn.domain.Xp
import com.vocablearn.domain.reward.RewardEconomy
import com.vocablearn.domain.reward.StarSource
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.mockk
import java.time.Clock
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class ReviewRepositoryCompletionReceiptTest {

    @Test
    fun keyedFinishSettlesRoomRewardsOnceAndRetriesDataStoreClaims() = runTest {
        val receiptDao = mockk<SessionCompletionReceiptDao>()
        val userRepository = mockk<UserRepository>()
        val settings = mockk<SettingsManager>()
        val reviewLogDao = mockk<ReviewLogDao>()
        val questRepository = mockk<QuestRepository>()
        val rewardRepository = mockk<RewardRepository>()
        var receipt: SessionCompletionReceiptEntity? = null
        coEvery { receiptDao.completedCrossStoreReceiptsForUser(USER_ID) } returns emptyList()
        coEvery { receiptDao.get(USER_ID, SESSION_KEY) } answers { receipt }
        coEvery { receiptDao.insert(any()) } answers {
            receipt = firstArg()
            Unit
        }
        coEvery { userRepository.touchStreak(USER_ID, any(), any()) } returns 1
        coEvery { settings.dailyGoalNow(USER_ID) } returns 10
        coEvery { reviewLogDao.countSince(USER_ID, any()) } returns 0
        coEvery { questRepository.prepareCompletedClaims(USER_ID) } returns
            QuestClaimPlan(epochDay = GOAL_DAY, completed = emptyList(), comboEligible = false)
        coEvery {
            receiptDao.persistCrossStorePlanIfAbsent(USER_ID, SESSION_KEY, any())
        } answers {
            receipt = requireNotNull(receipt).copy(crossStorePlanJson = thirdArg())
            1
        }
        coEvery {
            receiptDao.updateCrossStoreResultIfAbsent(USER_ID, SESSION_KEY, any())
        } answers {
            receipt = requireNotNull(receipt).copy(crossStoreResultJson = thirdArg())
            1
        }
        coEvery {
            rewardRepository.grantStars(
                USER_ID,
                RewardEconomy.starsForSessionBonus(),
                StarSource.SESSION_BONUS,
                "session-stars:$SESSION_KEY",
            )
        } returns true
        val repository = ReviewRepository(
            progressDao = mockk<ProgressDao>(),
            reviewLogDao = reviewLogDao,
            achievementDao = mockk<AchievementDao>(),
            userRepo = userRepository,
            settings = settings,
            questRepo = questRepository,
            database = mockk<VocabDatabase>(),
            sessionCompletionReceiptDao = receiptDao,
            transactionRunner = ImmediateTransactionRunner,
            rewardRepo = rewardRepository,
            learnerEventDao = mockk<LearnerEventDao>(relaxed = true),
            identityStore = mockk<DeviceIdentityStore>(relaxed = true),
            clock = Clock.systemDefaultZone(),
        )

        val first = repository.finishSession(USER_ID, allCorrect = false, completionKey = SESSION_KEY)
        val retry = repository.finishSession(USER_ID, allCorrect = false, completionKey = SESSION_KEY)

        assertEquals(0L, first.bonusXp)
        assertEquals(0L, retry.bonusXp)
        coVerify(exactly = 1) { userRepository.touchStreak(USER_ID, any(), any()) }
        coVerify(exactly = 1) { receiptDao.insert(any()) }
        coVerify(exactly = 1) { questRepository.prepareCompletedClaims(USER_ID) }
        coVerify(exactly = 0) { questRepository.claimCompleted(USER_ID) }
        coVerify(exactly = 1) {
            rewardRepository.grantStars(
                USER_ID,
                RewardEconomy.starsForSessionBonus(),
                StarSource.SESSION_BONUS,
                "session-stars:$SESSION_KEY",
            )
        }
    }

    @Test
    fun keyedFinishRecoversItsOwnedGoalClaimAndCreditsRoomXpOnce() = runTest {
        val receiptDao = mockk<SessionCompletionReceiptDao>()
        val userRepository = mockk<UserRepository>()
        val settings = mockk<SettingsManager>()
        val reviewLogDao = mockk<ReviewLogDao>()
        val questRepository = mockk<QuestRepository>()
        var receipt = SessionCompletionReceiptEntity(
            userId = USER_ID,
            sessionKey = SESSION_KEY,
            roomBonusXp = 0L,
            crossStorePlanJson = Json.encodeToString(
                CrossStoreClaimPlan(goalEpochDay = GOAL_DAY),
            ),
        )
        coEvery { receiptDao.completedCrossStoreReceiptsForUser(USER_ID) } returns emptyList()
        coEvery { receiptDao.get(USER_ID, SESSION_KEY) } answers { receipt }
        coEvery {
            receiptDao.updateCrossStoreResultIfAbsent(USER_ID, SESSION_KEY, any())
        } answers {
            receipt = receipt.copy(crossStoreResultJson = thirdArg())
            1
        }
        coEvery {
            settings.claimGoalBonusForSession(USER_ID, SESSION_KEY, GOAL_DAY)
        } returns RewardClaimOutcome.OWNED
        coEvery { userRepository.addXp(USER_ID, Xp.DAILY_GOAL_BONUS, any()) } returns Unit
        val repository = ReviewRepository(
            progressDao = mockk<ProgressDao>(),
            reviewLogDao = reviewLogDao,
            achievementDao = mockk<AchievementDao>(),
            userRepo = userRepository,
            settings = settings,
            questRepo = questRepository,
            database = mockk<VocabDatabase>(),
            sessionCompletionReceiptDao = receiptDao,
            transactionRunner = ImmediateTransactionRunner,
            rewardRepo = mockk<RewardRepository>(),
            learnerEventDao = mockk<LearnerEventDao>(relaxed = true),
            identityStore = mockk<DeviceIdentityStore>(relaxed = true),
            clock = Clock.systemDefaultZone(),
        )

        val recovered = repository.finishSession(USER_ID, allCorrect = false, completionKey = SESSION_KEY)
        val retry = repository.finishSession(USER_ID, allCorrect = false, completionKey = SESSION_KEY)

        assertEquals(Xp.DAILY_GOAL_BONUS, recovered.bonusXp)
        assertEquals(Xp.DAILY_GOAL_BONUS, retry.bonusXp)
        coVerify(exactly = 1) { userRepository.addXp(USER_ID, Xp.DAILY_GOAL_BONUS, any()) }
        coVerify(exactly = 1) {
            settings.claimGoalBonusForSession(USER_ID, SESSION_KEY, GOAL_DAY)
        }
    }

    @Test
    fun keyedFinishRebuildsCompletedReceiptClaimsBeforeSettlingANewReceipt() = runTest {
        val receiptDao = mockk<SessionCompletionReceiptDao>()
        val userRepository = mockk<UserRepository>()
        val settings = mockk<SettingsManager>()
        val reviewLogDao = mockk<ReviewLogDao>()
        val questRepository = mockk<QuestRepository>()
        val planJson = Json.encodeToString(CrossStoreClaimPlan(goalEpochDay = GOAL_DAY))
        val priorReceipt = SessionCompletionReceiptEntity(
            userId = USER_ID,
            sessionKey = "trail-a",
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
        )
        var currentReceipt = SessionCompletionReceiptEntity(
            userId = USER_ID,
            sessionKey = "trail-b",
            roomBonusXp = 0L,
            crossStorePlanJson = planJson,
        )
        coEvery { receiptDao.completedCrossStoreReceiptsForUser(USER_ID) } returns listOf(priorReceipt)
        coEvery { receiptDao.get(USER_ID, "trail-b") } answers { currentReceipt }
        coEvery {
            receiptDao.updateCrossStoreResultIfAbsent(USER_ID, "trail-b", any())
        } answers {
            currentReceipt = currentReceipt.copy(crossStoreResultJson = thirdArg())
            1
        }
        coEvery {
            settings.claimGoalBonusForSession(USER_ID, "trail-a", GOAL_DAY)
        } returns RewardClaimOutcome.CLAIMED
        coEvery {
            settings.claimGoalBonusForSession(USER_ID, "trail-b", GOAL_DAY)
        } returns RewardClaimOutcome.OWNED_BY_OTHER
        val repository = ReviewRepository(
            progressDao = mockk<ProgressDao>(),
            reviewLogDao = reviewLogDao,
            achievementDao = mockk<AchievementDao>(),
            userRepo = userRepository,
            settings = settings,
            questRepo = questRepository,
            database = mockk<VocabDatabase>(),
            sessionCompletionReceiptDao = receiptDao,
            transactionRunner = ImmediateTransactionRunner,
            rewardRepo = mockk<RewardRepository>(),
            learnerEventDao = mockk<LearnerEventDao>(relaxed = true),
            identityStore = mockk<DeviceIdentityStore>(relaxed = true),
            clock = Clock.systemDefaultZone(),
        )

        val result = repository.finishSession(USER_ID, allCorrect = false, completionKey = "trail-b")

        assertEquals(0L, result.bonusXp)
        coVerifyOrder {
            settings.claimGoalBonusForSession(USER_ID, "trail-a", GOAL_DAY)
            settings.claimGoalBonusForSession(USER_ID, "trail-b", GOAL_DAY)
        }
    }

    private object ImmediateTransactionRunner : TrailTransactionRunner {
        override suspend fun <T> inTransaction(block: suspend () -> T): T = block()
    }

    private companion object {
        const val USER_ID = 7L
        const val SESSION_KEY = "trail-session-key"
        const val GOAL_DAY = 20_000
    }
}

package com.vocablearn.data.repository

import com.vocablearn.data.local.AchievementDao
import com.vocablearn.data.local.LearnerEventDao
import com.vocablearn.data.local.ProgressDao
import com.vocablearn.data.local.ReviewLogDao
import com.vocablearn.data.local.SessionCompletionReceiptDao
import com.vocablearn.data.local.TrailDao
import com.vocablearn.data.local.VocabDatabase
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.confirmVerified
import io.mockk.mockk
import java.time.Clock
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class ReviewRepositoryResetTest {

    @Test
    fun `resetAllLearning wipes every learning table for the user in one transaction`() = runTest {
        val progressDao = mockk<ProgressDao>(relaxed = true)
        val reviewLogDao = mockk<ReviewLogDao>(relaxed = true)
        val achievementDao = mockk<AchievementDao>(relaxed = true)
        val receiptDao = mockk<SessionCompletionReceiptDao>(relaxed = true)
        val eventDao = mockk<LearnerEventDao>(relaxed = true)
        val userRepo = mockk<UserRepository>(relaxed = true)
        val trailDao = mockk<TrailDao>(relaxed = true)
        val database = mockk<VocabDatabase>()
        coEvery { database.trailDao() } returns trailDao
        var txCalls = 0
        val runner = object : TrailTransactionRunner {
            override suspend fun <T> inTransaction(block: suspend () -> T): T {
                txCalls++
                return block()
            }
        }

        val repository = ReviewRepository(
            progressDao = progressDao,
            reviewLogDao = reviewLogDao,
            achievementDao = achievementDao,
            userRepo = userRepo,
            settings = mockk(relaxed = true),
            questRepo = mockk(relaxed = true),
            database = database,
            sessionCompletionReceiptDao = receiptDao,
            transactionRunner = runner,
            rewardRepo = mockk(relaxed = true),
            learnerEventDao = eventDao,
            identityStore = mockk(relaxed = true),
            clock = Clock.systemDefaultZone(),
        )

        repository.resetAllLearning(USER_ID)

        assertEquals(1, txCalls)
        coVerify(exactly = 1) { progressDao.resetForUser(USER_ID) }
        coVerify(exactly = 1) { reviewLogDao.deleteForUser(USER_ID) }
        coVerify(exactly = 1) { achievementDao.deleteForUser(USER_ID) }
        coVerify(exactly = 1) { userRepo.resetStats(USER_ID) }
        coVerify(exactly = 1) { trailDao.deleteSessionForInvalidation(USER_ID) }
        coVerify(exactly = 1) { trailDao.deleteStepsForUser(USER_ID) }
        coVerify(exactly = 1) { trailDao.deleteIslandProgressForUser(USER_ID) }
        coVerify(exactly = 1) { receiptDao.deleteForUser(USER_ID) }
        coVerify(exactly = 1) { eventDao.deleteForUser(USER_ID) }
        confirmVerified(
            progressDao,
            reviewLogDao,
            achievementDao,
            receiptDao,
            eventDao,
            userRepo,
            trailDao,
        )
    }

    private companion object {
        const val USER_ID = 7L
    }
}

package com.vocablearn.data.repository

import com.vocablearn.data.SettingsManager
import com.vocablearn.data.local.AchievementDao
import com.vocablearn.data.local.LearnerEventDao
import com.vocablearn.data.local.ProgressDao
import com.vocablearn.data.local.ReviewLogDao
import com.vocablearn.data.local.SessionCompletionReceiptDao
import com.vocablearn.data.local.UserWordProgressEntity
import com.vocablearn.data.local.VocabDatabase
import com.vocablearn.data.local.WordWithProgress
import com.vocablearn.data.p2p.DeviceIdentityStore
import com.vocablearn.domain.ReviewGrade
import com.vocablearn.domain.Xp
import com.vocablearn.domain.reward.BoostRules
import com.vocablearn.domain.reward.RewardEconomy
import com.vocablearn.domain.reward.StarSource
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import java.time.Clock
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class ReviewRepositoryGradingTest {

    @Test
    fun `submitReview grants stars on correct and applies xp multiplier when boosted`() = runTest {
        val harness = harness()
        coEvery { harness.rewardRepo.grantStars(USER_ID, RewardEconomy.starsForCorrectAnswer(), StarSource.REVIEW_CORRECT, null) } returns true

        val result = harness.repository.submitReviewInTransaction(USER_ID, word(), ReviewGrade.GOOD, xpBoostActive = true)

        val expectedXp = BoostRules.applyXpBoost(Xp.forGrade(ReviewGrade.GOOD, isNew = false), active = true)
        assertEquals(expectedXp, result.xpEarned)
        coVerify(exactly = 1) { harness.userRepo.addXp(USER_ID, expectedXp, any()) }
        coVerify(exactly = 1) {
            harness.rewardRepo.grantStars(USER_ID, RewardEconomy.starsForCorrectAnswer(), StarSource.REVIEW_CORRECT, null)
        }
    }

    @Test
    fun `submitReview does not boost xp when boost inactive`() = runTest {
        val harness = harness()
        coEvery { harness.rewardRepo.grantStars(any(), any(), any(), any()) } returns true

        val result = harness.repository.submitReviewInTransaction(USER_ID, word(), ReviewGrade.GOOD, xpBoostActive = false)

        assertEquals(Xp.forGrade(ReviewGrade.GOOD, isNew = false), result.xpEarned)
        coVerify(exactly = 1) { harness.userRepo.addXp(USER_ID, Xp.forGrade(ReviewGrade.GOOD, isNew = false), any()) }
    }

    @Test
    fun `submitReview does not grant stars on an incorrect grade`() = runTest {
        val harness = harness()

        harness.repository.submitReviewInTransaction(USER_ID, word(), ReviewGrade.AGAIN, xpBoostActive = false)

        coVerify(exactly = 0) { harness.rewardRepo.grantStars(any(), any(), any(), any()) }
    }

    private fun word(): WordWithProgress = WordWithProgress(
        wordId = WORD_ID,
        text = "apple",
        phonetic = "",
        partOfSpeech = "noun",
        definition = "a fruit",
        example = "",
        exampleTranslation = "",
        difficulty = 1,
        easeFactor = 2.5,
        intervalDays = 6,
        repetitions = 1,
        state = UserWordProgressEntity.STATE_REVIEW,
        dueAt = 0L,
        lapses = 0,
    )

    private fun harness(): Harness {
        val progressDao = mockk<ProgressDao>()
        val reviewLogDao = mockk<ReviewLogDao>()
        val achievementDao = mockk<AchievementDao>()
        val userRepo = mockk<UserRepository>()
        val rewardRepo = mockk<RewardRepository>()

        coEvery { progressDao.get(USER_ID, WORD_ID) } returns
            UserWordProgressEntity(userId = USER_ID, wordId = WORD_ID, repetitions = 1, state = UserWordProgressEntity.STATE_REVIEW)
        coEvery { progressDao.upsert(any()) } returns Unit
        coEvery { reviewLogDao.insert(any()) } returns 1L
        coEvery { reviewLogDao.countSince(USER_ID, any()) } returns 0
        coEvery { progressDao.learnedCount(USER_ID) } returns 0
        coEvery { userRepo.get(USER_ID) } returns null
        coEvery { userRepo.addXp(USER_ID, any(), any()) } returns Unit
        val learnerEventDao = mockk<LearnerEventDao>()
        val identityStore = mockk<DeviceIdentityStore>()
        coEvery { learnerEventDao.insert(any()) } returns 1L
        coEvery { identityStore.ensureDeviceId() } returns "device-1"

        val repository = ReviewRepository(
            progressDao = progressDao,
            reviewLogDao = reviewLogDao,
            achievementDao = achievementDao,
            userRepo = userRepo,
            settings = mockk<SettingsManager>(),
            questRepo = mockk<QuestRepository>(),
            database = mockk<VocabDatabase>(),
            sessionCompletionReceiptDao = mockk<SessionCompletionReceiptDao>(),
            transactionRunner = ImmediateTransactionRunner,
            rewardRepo = rewardRepo,
            learnerEventDao = learnerEventDao,
            identityStore = identityStore,
            clock = Clock.systemDefaultZone(),
        )
        return Harness(repository, userRepo, rewardRepo)
    }

    private data class Harness(
        val repository: ReviewRepository,
        val userRepo: UserRepository,
        val rewardRepo: RewardRepository,
    )

    private object ImmediateTransactionRunner : TrailTransactionRunner {
        override suspend fun <T> inTransaction(block: suspend () -> T): T = block()
    }

    private companion object {
        const val USER_ID = 7L
        const val WORD_ID = 42L
    }
}

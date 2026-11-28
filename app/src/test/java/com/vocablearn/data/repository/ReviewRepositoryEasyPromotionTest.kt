package com.vocablearn.data.repository

import com.vocablearn.data.SettingsManager
import com.vocablearn.data.local.AchievementDao
import com.vocablearn.data.local.LearnerEventDao
import com.vocablearn.data.local.ProgressDao
import com.vocablearn.data.local.ReviewLogDao
import com.vocablearn.data.local.ReviewLogEntity
import com.vocablearn.data.local.SessionCompletionReceiptDao
import com.vocablearn.data.local.UserWordProgressEntity
import com.vocablearn.data.local.VocabDatabase
import com.vocablearn.data.local.WordWithProgress
import com.vocablearn.data.p2p.DeviceIdentityStore
import com.vocablearn.domain.ReviewGrade
import com.vocablearn.domain.Sm2
import io.mockk.coEvery
import io.mockk.mockk
import io.mockk.slot
import java.time.Clock
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * `ReviewGrade.EASY` used to be unreachable: every correct answer was graded GOOD, so SM-2's
 * quality-5 branch (the 1.3x interval bonus) never ran. A clean recall of a well-retained word
 * is now promoted to EASY at the single grading entry point.
 */
class ReviewRepositoryEasyPromotionTest {

    @Test
    fun `a clean recall of a retained word is graded EASY`() = runTest {
        val harness = harness()
        coEvery { harness.progressDao.get(USER_ID, WORD_ID) } returns retained()
        val logged = slot<ReviewLogEntity>()
        coEvery { harness.reviewLogDao.insert(capture(logged)) } returns 1L

        harness.repository.submitReviewInTransaction(USER_ID, word(), ReviewGrade.GOOD)

        assertEquals(ReviewGrade.EASY.quality, logged.captured.grade)
        assertEquals(true, logged.captured.correct)
    }

    @Test
    fun `the interval scheduled for a retained word is wider than GOOD alone would produce`() = runTest {
        val harness = harness()
        val current = retained()
        coEvery { harness.progressDao.get(USER_ID, WORD_ID) } returns current
        val saved = slot<UserWordProgressEntity>()
        coEvery { harness.progressDao.upsert(capture(saved)) } returns Unit

        harness.repository.submitReviewInTransaction(USER_ID, word(), ReviewGrade.GOOD)

        val asGood = Sm2.schedule(current.copy(), USER_ID, WORD_ID, ReviewGrade.GOOD, current.lastReviewedAt, word().difficulty)
        org.junit.Assert.assertTrue(
            "EASY (${saved.captured.intervalDays}d) should space wider than GOOD (${asGood.intervalDays}d)",
            saved.captured.intervalDays > asGood.intervalDays,
        )
    }

    @Test
    fun `a not-yet-retained word still grades GOOD`() = runTest {
        val harness = harness()
        val fresh = UserWordProgressEntity(
            userId = USER_ID,
            wordId = WORD_ID,
            repetitions = 1,
            intervalDays = 6,
            state = UserWordProgressEntity.STATE_REVIEW,
        )
        coEvery { harness.progressDao.get(USER_ID, WORD_ID) } returns fresh
        val logged = slot<ReviewLogEntity>()
        coEvery { harness.reviewLogDao.insert(capture(logged)) } returns 1L

        harness.repository.submitReviewInTransaction(USER_ID, word(), ReviewGrade.GOOD)

        assertEquals(ReviewGrade.GOOD.quality, logged.captured.grade)
    }

    @Test
    fun `a near miss keeps HARD even on a retained word`() = runTest {
        val harness = harness()
        coEvery { harness.progressDao.get(USER_ID, WORD_ID) } returns retained()
        val logged = slot<ReviewLogEntity>()
        coEvery { harness.reviewLogDao.insert(capture(logged)) } returns 1L

        harness.repository.submitReviewInTransaction(USER_ID, word(), ReviewGrade.HARD)

        assertEquals(ReviewGrade.HARD.quality, logged.captured.grade)
    }

    @Test
    fun `a wrong answer keeps AGAIN even on a retained word`() = runTest {
        val harness = harness()
        coEvery { harness.progressDao.get(USER_ID, WORD_ID) } returns retained()
        val logged = slot<ReviewLogEntity>()
        coEvery { harness.reviewLogDao.insert(capture(logged)) } returns 1L

        harness.repository.submitReviewInTransaction(USER_ID, word(), ReviewGrade.AGAIN)

        assertEquals(ReviewGrade.AGAIN.quality, logged.captured.grade)
    }

    private fun retained() = UserWordProgressEntity(
        userId = USER_ID,
        wordId = WORD_ID,
        easeFactor = 2.5,
        repetitions = Sm2.MASTERED_MIN_REPETITIONS,
        intervalDays = Sm2.MASTERED_MIN_INTERVAL_DAYS,
        state = UserWordProgressEntity.STATE_REVIEW,
    )

    private fun word(): WordWithProgress = WordWithProgress(
        wordId = WORD_ID,
        text = "apple",
        phonetic = "",
        partOfSpeech = "noun",
        definition = "a fruit",
        example = "",
        exampleTranslation = "",
        difficulty = 3,
        easeFactor = 2.5,
        intervalDays = 6,
        repetitions = 2,
        state = UserWordProgressEntity.STATE_REVIEW,
        dueAt = 0L,
        lapses = 0,
    )

    private data class Harness(
        val repository: ReviewRepository,
        val progressDao: ProgressDao,
        val reviewLogDao: ReviewLogDao,
    )

    private fun harness(): Harness {
        val progressDao = mockk<ProgressDao>(relaxed = true)
        val reviewLogDao = mockk<ReviewLogDao>(relaxed = true)
        val rewardRepo = mockk<RewardRepository>(relaxed = true)
        val userRepo = mockk<UserRepository>(relaxed = true)
        coEvery { userRepo.get(any()) } returns null
        val repository = ReviewRepository(
            progressDao = progressDao,
            reviewLogDao = reviewLogDao,
            achievementDao = mockk<AchievementDao>(relaxed = true),
            userRepo = userRepo,
            settings = mockk<SettingsManager>(relaxed = true),
            questRepo = mockk<QuestRepository>(relaxed = true),
            database = mockk<VocabDatabase>(relaxed = true),
            sessionCompletionReceiptDao = mockk<SessionCompletionReceiptDao>(relaxed = true),
            transactionRunner = ImmediateRunner,
            rewardRepo = rewardRepo,
            learnerEventDao = mockk<LearnerEventDao>(relaxed = true),
            identityStore = mockk<DeviceIdentityStore>(relaxed = true),
            clock = Clock.systemDefaultZone(),
        )
        return Harness(repository, progressDao, reviewLogDao)
    }

    private object ImmediateRunner : TrailTransactionRunner {
        override suspend fun <T> inTransaction(block: suspend () -> T): T = block()
    }

    private companion object {
        const val USER_ID = 1L
        const val WORD_ID = 10L
    }
}

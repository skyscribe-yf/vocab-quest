package com.vocablearn.data.p2p.sync

import com.vocablearn.data.local.LearnerEventDao
import com.vocablearn.data.local.LearnerEventEntity
import com.vocablearn.data.local.ProgressDao
import com.vocablearn.data.local.RewardDao
import com.vocablearn.data.local.RewardStarBalanceEntity
import com.vocablearn.data.local.UserDao
import com.vocablearn.data.local.UserEntity
import com.vocablearn.data.local.UserWordProgressEntity
import com.vocablearn.domain.ReviewGrade
import com.vocablearn.domain.sync.SyncRecordKind
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class EventProjectorTest {

    private val json = Json { encodeDefaults = true }

    @Test
    fun rebuildUserReplaysReviewsThroughSm2AndSumsXpStarsStreak() = runTest {
        val learnerEventDao = mockk<LearnerEventDao>()
        val progressDao = mockk<ProgressDao>()
        val userDao = mockk<UserDao>()
        val rewardDao = mockk<RewardDao>()
        val progressSlot = slot<UserWordProgressEntity>()
        coEvery { progressDao.upsert(capture(progressSlot)) } returns Unit
        coEvery { userDao.byId(USER_ID) } returns
            UserEntity(id = USER_ID, name = "Kid", avatarSeed = "a", totalXp = 0, streakDays = 0, lastStreakDay = 0)
        coEvery { userDao.update(any()) } returns Unit
        coEvery { userDao.setStreak(USER_ID, any(), any()) } returns Unit
        coEvery { rewardDao.balance(USER_ID) } returns RewardStarBalanceEntity(USER_ID, 0)
        coEvery { rewardDao.upsertBalance(any()) } returns Unit

        coEvery { learnerEventDao.forUserKind(USER_ID, SyncRecordKind.REVIEW_EVENT.name) } returns listOf(
            event(
                SyncRecordKind.REVIEW_EVENT,
                json.encodeToString(
                    ReviewEventPayload(
                        wordSyncId = "word:1",
                        wordId = WORD_ID,
                        gradeQuality = ReviewGrade.GOOD.quality,
                        reviewedAt = 1_000L,
                    ),
                ),
                createdAt = 1_000L,
            ),
            event(
                SyncRecordKind.REVIEW_EVENT,
                json.encodeToString(
                    ReviewEventPayload(
                        wordSyncId = "word:1",
                        wordId = WORD_ID,
                        gradeQuality = ReviewGrade.EASY.quality,
                        reviewedAt = 2_000L,
                    ),
                ),
                createdAt = 2_000L,
            ),
        )
        coEvery { learnerEventDao.forUserKind(USER_ID, SyncRecordKind.XP_EVENT.name) } returns listOf(
            event(SyncRecordKind.XP_EVENT, json.encodeToString(XpEventPayload(10, "a")), 1_100L),
            event(SyncRecordKind.XP_EVENT, json.encodeToString(XpEventPayload(5, "b")), 2_100L),
        )
        coEvery { learnerEventDao.forUserKind(USER_ID, SyncRecordKind.STAR_EVENT.name) } returns listOf(
            event(SyncRecordKind.STAR_EVENT, json.encodeToString(StarEventPayload(3, "REVIEW_CORRECT")), 1_200L),
            event(SyncRecordKind.STAR_EVENT, json.encodeToString(StarEventPayload(-1, "SHOP_SPEND")), 2_200L),
        )
        coEvery { learnerEventDao.forUserKind(USER_ID, SyncRecordKind.STREAK_EVENT.name) } returns listOf(
            event(
                SyncRecordKind.STREAK_EVENT,
                json.encodeToString(StreakEventPayload(streakDays = 2, epochDay = 10)),
                createdAt = 1_300L,
            ),
            event(
                SyncRecordKind.STREAK_EVENT,
                json.encodeToString(StreakEventPayload(streakDays = 3, epochDay = 11)),
                createdAt = 2_300L,
            ),
        )

        EventProjector(learnerEventDao, progressDao, userDao, rewardDao).rebuildUser(USER_ID)

        assertEquals(WORD_ID, progressSlot.captured.wordId)
        assertEquals(USER_ID, progressSlot.captured.userId)
        assertEquals(2, progressSlot.captured.repetitions)
        coVerify { userDao.update(match { it.totalXp == 15L }) }
        coVerify { rewardDao.upsertBalance(RewardStarBalanceEntity(USER_ID, 2)) }
        coVerify { userDao.setStreak(USER_ID, 3, 11) }
    }

    @Test
    fun rebuildUserIsIdempotentWhenProjectionsAlreadyMatch() = runTest {
        val learnerEventDao = mockk<LearnerEventDao>()
        val progressDao = mockk<ProgressDao>(relaxed = true)
        val userDao = mockk<UserDao>()
        val rewardDao = mockk<RewardDao>()
        coEvery { learnerEventDao.forUserKind(USER_ID, SyncRecordKind.REVIEW_EVENT.name) } returns emptyList()
        coEvery { learnerEventDao.forUserKind(USER_ID, SyncRecordKind.XP_EVENT.name) } returns listOf(
            event(SyncRecordKind.XP_EVENT, json.encodeToString(XpEventPayload(20, "x")), 1L),
        )
        coEvery { learnerEventDao.forUserKind(USER_ID, SyncRecordKind.STAR_EVENT.name) } returns listOf(
            event(SyncRecordKind.STAR_EVENT, json.encodeToString(StarEventPayload(4, "x")), 1L),
        )
        coEvery { learnerEventDao.forUserKind(USER_ID, SyncRecordKind.STREAK_EVENT.name) } returns listOf(
            event(
                SyncRecordKind.STREAK_EVENT,
                json.encodeToString(StreakEventPayload(1, 5)),
                createdAt = 1L,
            ),
        )
        coEvery { userDao.byId(USER_ID) } returns
            UserEntity(id = USER_ID, name = "Kid", avatarSeed = "a", totalXp = 20, streakDays = 1, lastStreakDay = 5)
        coEvery { rewardDao.balance(USER_ID) } returns RewardStarBalanceEntity(USER_ID, 4)

        EventProjector(learnerEventDao, progressDao, userDao, rewardDao).rebuildUser(USER_ID)

        coVerify(exactly = 0) { userDao.update(any()) }
        coVerify(exactly = 0) { rewardDao.upsertBalance(any()) }
        coVerify(exactly = 0) { userDao.setStreak(any(), any(), any()) }
    }

    private fun event(kind: SyncRecordKind, payload: String, createdAt: Long) = LearnerEventEntity(
        eventId = "e-$createdAt",
        userId = USER_ID,
        kind = kind.name,
        payloadJson = payload,
        createdAt = createdAt,
        deviceId = "d1",
        lamport = createdAt,
    )


    @Test
    fun rebuildKeepsLocalXpWhenEventLogLooksTruncated() = runTest {
        val learnerEventDao = mockk<LearnerEventDao>()
        val progressDao = mockk<ProgressDao>(relaxed = true)
        val userDao = mockk<UserDao>()
        val rewardDao = mockk<RewardDao>(relaxed = true)
        coEvery { learnerEventDao.forUserKind(USER_ID, any()) } returns emptyList()
        coEvery { learnerEventDao.forUserKind(USER_ID, SyncRecordKind.XP_EVENT.name) } returns listOf(
            event(SyncRecordKind.XP_EVENT, json.encodeToString(XpEventPayload(10, "x")), 1L),
        )
        // The device already holds 500 XP but only one event survived: the log is incomplete,
        // so the rebuild must not zero the learner's progress.
        coEvery { userDao.byId(USER_ID) } returns
            UserEntity(id = USER_ID, name = "Kid", avatarSeed = "a", totalXp = 500, streakDays = 0, lastStreakDay = 0)

        EventProjector(learnerEventDao, progressDao, userDao, rewardDao).rebuildUser(USER_ID)

        coVerify(exactly = 0) { userDao.update(any()) }
    }

    @Test
    fun rebuildStarsAppliesLowerSumOnlyWhenSpendingIsInTheLog() = runTest {
        val learnerEventDao = mockk<LearnerEventDao>()
        val progressDao = mockk<ProgressDao>(relaxed = true)
        val userDao = mockk<UserDao>(relaxed = true)
        val rewardDao = mockk<RewardDao>()
        coEvery { rewardDao.upsertBalance(any()) } returns Unit
        coEvery { learnerEventDao.forUserKind(USER_ID, any()) } returns emptyList()
        coEvery { userDao.byId(USER_ID) } returns
            UserEntity(id = USER_ID, name = "Kid", avatarSeed = "a", totalXp = 0, streakDays = 0, lastStreakDay = 0)

        // No spending in the log but the sum is lower than the local balance: keep the balance.
        coEvery { learnerEventDao.forUserKind(USER_ID, SyncRecordKind.STAR_EVENT.name) } returns listOf(
            event(SyncRecordKind.STAR_EVENT, json.encodeToString(StarEventPayload(2, "x")), 1L),
        )
        coEvery { rewardDao.balance(USER_ID) } returns RewardStarBalanceEntity(USER_ID, 9)
        EventProjector(learnerEventDao, progressDao, userDao, rewardDao).rebuildUser(USER_ID)
        coVerify(exactly = 0) { rewardDao.upsertBalance(any()) }

        // Spending in the log explains the lower sum: apply it.
        coEvery { learnerEventDao.forUserKind(USER_ID, SyncRecordKind.STAR_EVENT.name) } returns listOf(
            event(SyncRecordKind.STAR_EVENT, json.encodeToString(StarEventPayload(12, "x")), 1L),
            event(SyncRecordKind.STAR_EVENT, json.encodeToString(StarEventPayload(-10, "SHOP_SPEND")), 2L),
        )
        EventProjector(learnerEventDao, progressDao, userDao, rewardDao).rebuildUser(USER_ID)
        coVerify { rewardDao.upsertBalance(RewardStarBalanceEntity(USER_ID, 2)) }
    }

    private companion object {
        const val USER_ID = 7L
        const val WORD_ID = 42L
    }
}
package com.vocablearn.data.repository

import com.vocablearn.data.local.ProgressDao
import com.vocablearn.data.local.ReviewLogDao
import com.vocablearn.data.local.ReviewLogEntity
import com.vocablearn.data.local.UserDao
import com.vocablearn.data.local.UserEntity
import com.vocablearn.data.local.UserWordProgressEntity
import io.mockk.coEvery
import io.mockk.mockk
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FamilyProgressRepositoryTest {

    private val zone = ZoneId.of("UTC")
    private val clock = Clock.fixed(Instant.parse("2026-07-20T15:00:00Z"), ZoneOffset.UTC)

    @Test
    fun snapshotProducesSevenLocalDaysIncludingZeros() = runBlocking {
        val userDao = mockk<UserDao>()
        val reviewLogDao = mockk<ReviewLogDao>()
        val progressDao = mockk<ProgressDao>()
        val user = UserEntity(id = 1L, name = "Ada", avatarSeed = "fox", streakDays = 4)
        coEvery { userDao.allNow() } returns listOf(user)
        coEvery { reviewLogDao.between(1L, any(), any()) } returns listOf(
            log(1L, wordId = 10L, reviewedAt = dayMillis(2026, 7, 18, 10), correct = true),
            log(1L, wordId = 11L, reviewedAt = dayMillis(2026, 7, 20, 9), correct = false),
            log(1L, wordId = 11L, reviewedAt = dayMillis(2026, 7, 20, 11), correct = true),
        )
        coEvery { reviewLogDao.newWordsForQuestDay(1L, any(), any()) } returns 2
        coEvery { progressDao.learnedCount(1L) } returns 12
        coEvery { progressDao.countMastered(1L, UserWordProgressEntity.STATE_REVIEW, any(), any()) } returns 5
        coEvery { progressDao.dueCount(1L, clock.millis()) } returns 3

        val snapshot = FamilyProgressRepository(userDao, reviewLogDao, progressDao, clock)
            .snapshot(zone)

        assertEquals(LocalDate.of(2026, 7, 14).toEpochDay().toInt(), snapshot.weekStartEpochDay)
        assertEquals(LocalDate.of(2026, 7, 20).toEpochDay().toInt(), snapshot.weekEndEpochDay)
        assertEquals(1, snapshot.learners.size)
        val learner = snapshot.learners.single()
        assertEquals(7, learner.days.size)
        assertEquals(
            listOf(14, 15, 16, 17, 18, 19, 20).map {
                LocalDate.of(2026, 7, it).toEpochDay().toInt()
            },
            learner.days.map { it.epochDay },
        )
        assertEquals(listOf(0, 0, 0, 0, 1, 0, 2), learner.days.map { it.reviewCount })
        assertEquals(3, learner.reviewCount)
        assertEquals(2, learner.correctCount)
        assertEquals(66, learner.accuracyPercent)
        assertEquals(2, learner.activeDays)
        assertEquals(2, learner.newWords)
        assertEquals(12, learner.learned)
        assertEquals(5, learner.mastered)
        assertEquals(3, learner.dueNow)
        assertTrue(learner.hasReviews)
    }

    @Test
    fun noReviewLearnerReportsHasReviewsFalse() = runBlocking {
        val userDao = mockk<UserDao>()
        val reviewLogDao = mockk<ReviewLogDao>()
        val progressDao = mockk<ProgressDao>()
        val user = UserEntity(id = 2L, name = "Bo", avatarSeed = "owl", streakDays = 0)
        coEvery { userDao.allNow() } returns listOf(user)
        coEvery { reviewLogDao.between(2L, any(), any()) } returns emptyList()
        coEvery { reviewLogDao.newWordsForQuestDay(2L, any(), any()) } returns 0
        coEvery { progressDao.learnedCount(2L) } returns 0
        coEvery { progressDao.countMastered(2L, UserWordProgressEntity.STATE_REVIEW, any(), any()) } returns 0
        coEvery { progressDao.dueCount(2L, clock.millis()) } returns 0

        val learner = FamilyProgressRepository(userDao, reviewLogDao, progressDao, clock)
            .snapshot(zone)
            .learners
            .single()

        assertFalse(learner.hasReviews)
        assertNull(learner.accuracyPercent)
        assertEquals(0, learner.activeDays)
        assertTrue(learner.days.all { !it.hasReviews && it.accuracyPercent == null })
    }

    @Test
    fun snapshotIsolatesLearnersAndPreservesCreationOrder() = runBlocking {
        val userDao = mockk<UserDao>()
        val reviewLogDao = mockk<ReviewLogDao>()
        val progressDao = mockk<ProgressDao>()
        val first = UserEntity(id = 1L, name = "Ada", avatarSeed = "fox", createdAt = 1L)
        val second = UserEntity(id = 2L, name = "Bo", avatarSeed = "owl", createdAt = 2L)
        coEvery { userDao.allNow() } returns listOf(first, second)
        coEvery { reviewLogDao.between(1L, any(), any()) } returns listOf(
            log(1L, wordId = 10L, reviewedAt = dayMillis(2026, 7, 19, 8), correct = true),
        )
        coEvery { reviewLogDao.between(2L, any(), any()) } returns emptyList()
        coEvery { reviewLogDao.newWordsForQuestDay(1L, any(), any()) } returns 1
        coEvery { reviewLogDao.newWordsForQuestDay(2L, any(), any()) } returns 0
        coEvery { progressDao.learnedCount(1L) } returns 4
        coEvery { progressDao.learnedCount(2L) } returns 0
        coEvery { progressDao.countMastered(1L, UserWordProgressEntity.STATE_REVIEW, any(), any()) } returns 2
        coEvery { progressDao.countMastered(2L, UserWordProgressEntity.STATE_REVIEW, any(), any()) } returns 0
        coEvery { progressDao.dueCount(1L, clock.millis()) } returns 1
        coEvery { progressDao.dueCount(2L, clock.millis()) } returns 0

        val learners = FamilyProgressRepository(userDao, reviewLogDao, progressDao, clock)
            .snapshot(zone)
            .learners

        assertEquals(listOf(1L, 2L), learners.map { it.userId })
        assertEquals(1, learners[0].reviewCount)
        assertEquals(0, learners[1].reviewCount)
        assertEquals(1, learners[0].newWords)
        assertEquals(0, learners[1].newWords)
    }

    private fun dayMillis(year: Int, month: Int, day: Int, hour: Int): Long =
        LocalDate.of(year, month, day)
            .atTime(hour, 0)
            .toInstant(ZoneOffset.UTC)
            .toEpochMilli()

    private fun log(
        userId: Long,
        wordId: Long,
        reviewedAt: Long,
        correct: Boolean,
    ) = ReviewLogEntity(
        userId = userId,
        wordId = wordId,
        reviewedAt = reviewedAt,
        grade = if (correct) 4 else 0,
        correct = correct,
    )
}

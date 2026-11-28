package com.vocablearn.data.repository

import com.vocablearn.data.local.ProgressDao
import com.vocablearn.data.local.ReviewLogDao
import com.vocablearn.data.local.UserDao
import com.vocablearn.data.local.UserEntity
import com.vocablearn.data.local.UserWordProgressEntity
import com.vocablearn.domain.Sm2
import com.vocablearn.domain.quest.QuestDay
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** One local calendar day of review activity inside the seven-day window. */
data class DailyActivity(
    val epochDay: Int,
    val dayLabel: String,
    val reviewCount: Int,
    val correctCount: Int,
) {
    val hasReviews: Boolean get() = reviewCount > 0
    val accuracyPercent: Int?
        get() = if (hasReviews) ((correctCount * 100L) / reviewCount).toInt() else null
}

/** Seven-day activity plus current learning status for one on-device learner. */
data class LearnerWeeklyProgress(
    val userId: Long,
    val name: String,
    val avatarSeed: String,
    val streakDays: Int,
    val reviewCount: Int,
    val correctCount: Int,
    val activeDays: Int,
    val newWords: Int,
    val learned: Int,
    val mastered: Int,
    val dueNow: Int,
    val days: List<DailyActivity>,
) {
    val hasReviews: Boolean get() = reviewCount > 0
    val accuracyPercent: Int?
        get() = if (hasReviews) ((correctCount * 100L) / reviewCount).toInt() else null
}

/** Snapshot of every learner's weekly progress on this device. */
data class FamilyProgressSnapshot(
    val weekStartEpochDay: Int,
    val weekEndEpochDay: Int,
    val learners: List<LearnerWeeklyProgress>,
)

@Singleton
class FamilyProgressRepository @Inject constructor(
    private val userDao: UserDao,
    private val reviewLogDao: ReviewLogDao,
    private val progressDao: ProgressDao,
    private val clock: Clock,
) {
    suspend fun snapshot(zone: ZoneId = ZoneId.systemDefault()): FamilyProgressSnapshot {
        val today = QuestDay.from(clock, zone)
        val weekStartEpochDay = today.epochDay - (WINDOW_DAYS - 1)
        val weekStartDate = LocalDate.ofEpochDay(weekStartEpochDay.toLong())
        val weekStartMillis = weekStartDate.atStartOfDay(zone).toInstant().toEpochMilli()
        val weekEndExclusive = today.endMillis
        val now = clock.millis()

        val dayWindows = (0 until WINDOW_DAYS).map { offset ->
            val date = weekStartDate.plusDays(offset.toLong())
            val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
            val end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            DayWindow(
                epochDay = date.toEpochDay().toInt(),
                dayLabel = date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                startInclusive = start,
                endExclusive = end,
            )
        }

        val learners = userDao.allNow().map { user ->
            buildLearner(user, weekStartMillis, weekEndExclusive, dayWindows, now)
        }
        return FamilyProgressSnapshot(
            weekStartEpochDay = weekStartEpochDay,
            weekEndEpochDay = today.epochDay,
            learners = learners,
        )
    }

    private suspend fun buildLearner(
        user: UserEntity,
        weekStartMillis: Long,
        weekEndExclusive: Long,
        dayWindows: List<DayWindow>,
        now: Long,
    ): LearnerWeeklyProgress {
        val logs = reviewLogDao.between(user.id, weekStartMillis, weekEndExclusive)
        val days = dayWindows.map { window ->
            val dayLogs = logs.filter {
                it.reviewedAt >= window.startInclusive && it.reviewedAt < window.endExclusive
            }
            DailyActivity(
                epochDay = window.epochDay,
                dayLabel = window.dayLabel,
                reviewCount = dayLogs.size,
                correctCount = dayLogs.count { it.correct },
            )
        }
        val reviewCount = days.sumOf { it.reviewCount }
        val correctCount = days.sumOf { it.correctCount }
        return LearnerWeeklyProgress(
            userId = user.id,
            name = user.name,
            avatarSeed = user.avatarSeed,
            streakDays = user.streakDays,
            reviewCount = reviewCount,
            correctCount = correctCount,
            activeDays = days.count { it.hasReviews },
            newWords = reviewLogDao.newWordsForQuestDay(user.id, weekStartMillis, weekEndExclusive),
            learned = progressDao.learnedCount(user.id),
            mastered = progressDao.countMastered(
                userId = user.id,
                state = UserWordProgressEntity.STATE_REVIEW,
                minRepetitions = Sm2.MASTERED_MIN_REPETITIONS,
                minIntervalDays = Sm2.MASTERED_MIN_INTERVAL_DAYS,
            ),
            dueNow = progressDao.dueCount(user.id, now),
            days = days,
        )
    }

    private data class DayWindow(
        val epochDay: Int,
        val dayLabel: String,
        val startInclusive: Long,
        val endExclusive: Long,
    )

    companion object {
        const val WINDOW_DAYS = 7
    }
}

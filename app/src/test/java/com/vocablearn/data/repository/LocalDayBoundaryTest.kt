package com.vocablearn.data.repository

import com.vocablearn.data.local.DayCount
import com.vocablearn.data.local.ProgressDao
import com.vocablearn.data.local.UserWordProgressEntity
import com.vocablearn.data.local.WordWithProgress
import com.vocablearn.domain.quest.QuestDay
import io.mockk.coEvery
import io.mockk.mockk
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Streaks, quests, the daily goal and the daily chest must agree on where a day starts.
 *
 * The bug these lock down: `lastStreakDay` was bucketed from raw UTC millis
 * (`millis / 86_400_000`) while quests used the local calendar day. At UTC+8 that put the
 * streak's day boundary at 08:00 local time, so two sessions in one local morning could
 * extend the streak twice — and award `STREAK_DAY_BONUS` twice.
 */
class LocalDayBoundaryTest {

    @Test
    fun `streak day matches the local calendar day at 07 local in UTC+8`() {
        val zone = ZoneId.of("Asia/Shanghai")
        val clock = Clock.fixed(Instant.parse("2026-07-14T23:30:00Z"), ZoneId.of("UTC"))

        val streakDay = UserRepository.todayEpochDay(clock.instant(), zone)
        val questDay = QuestDay.from(clock, zone).epochDay

        assertEquals(questDay, streakDay)
        assertEquals(LocalDate.of(2026, 7, 15).toEpochDay().toInt(), streakDay)
    }

    @Test
    fun `early morning and later morning in UTC+8 are the same streak day`() {
        val zone = ZoneId.of("Asia/Shanghai")
        // 07:00 and 09:00 local on the same calendar day. Under the old UTC-millis bucketing
        // these fell into different UTC days (20648 and 20649), so a learner who practised
        // before 08:00 local extended their streak twice in one morning.
        val earlyMorning = Instant.parse("2026-07-14T23:00:00Z")
        val laterMorning = Instant.parse("2026-07-15T01:00:00Z")

        assertEquals(
            UserRepository.todayEpochDay(earlyMorning, zone),
            UserRepository.todayEpochDay(laterMorning, zone),
        )
        assertEquals(LocalDate.of(2026, 7, 15).toEpochDay().toInt(), UserRepository.todayEpochDay(earlyMorning, zone))
        assertEquals(
            "the naive UTC bucket would have split these into two days",
            (earlyMorning.toEpochMilli() / 86_400_000L) + 1,
            laterMorning.toEpochMilli() / 86_400_000L,
        )
    }

    @Test
    fun `the day rolls at local midnight not at UTC midnight`() {
        val zone = ZoneId.of("Asia/Shanghai")
        val beforeMidnight = Clock.fixed(Instant.parse("2026-07-13T15:59:59Z"), zone)
        val afterMidnight = Clock.fixed(Instant.parse("2026-07-13T16:00:00Z"), zone)

        assertEquals(
            UserRepository.todayEpochDay(beforeMidnight.instant(), zone) + 1,
            UserRepository.todayEpochDay(afterMidnight.instant(), zone),
        )
    }

    @Test
    fun `forecast buckets by local day so the chart does not shift by the UTC offset`() = runTest {
        val zone = ZoneId.of("Asia/Shanghai")
        val now = Instant.parse("2026-07-14T02:00:00Z")
        val clock = Clock.fixed(now, zone)
        val today = QuestDay.from(clock, zone).epochDay
        val tomorrowLocalNoon = LocalDate.ofEpochDay(today.toLong() + 1)
            .atTime(12, 0)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

        val progressDao = mockk<ProgressDao>()
        coEvery { progressDao.upcomingDueInstants(any(), any()) } returns listOf(tomorrowLocalNoon)
        val repository = ReviewRepository(
            progressDao = progressDao,
            reviewLogDao = mockk(relaxed = true),
            achievementDao = mockk(relaxed = true),
            userRepo = mockk(relaxed = true),
            settings = mockk(relaxed = true),
            questRepo = mockk(relaxed = true),
            database = mockk(relaxed = true),
            sessionCompletionReceiptDao = mockk(relaxed = true),
            transactionRunner = ImmediateRunner,
            rewardRepo = mockk(relaxed = true),
            learnerEventDao = mockk(relaxed = true),
            identityStore = mockk(relaxed = true),
            clock = clock,
        )

        val forecast = repository.dueForecast(USER_ID, days = 14)

        assertEquals(listOf(DayCount(dayBucket = today + 1, cnt = 1)), forecast)
    }

    @Test
    fun `forecast excludes days outside the requested window`() = runTest {
        val zone = ZoneId.of("Asia/Shanghai")
        val clock = Clock.fixed(Instant.parse("2026-07-14T02:00:00Z"), zone)
        val today = QuestDay.from(clock, zone).epochDay
        fun localNoon(offset: Long): Long = LocalDate.ofEpochDay(today.toLong() + offset)
            .atTime(12, 0)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

        val progressDao = mockk<ProgressDao>()
        coEvery { progressDao.upcomingDueInstants(any(), any()) } returns
            listOf(localNoon(0), localNoon(2), localNoon(30))
        val repository = ReviewRepository(
            progressDao = progressDao,
            reviewLogDao = mockk(relaxed = true),
            achievementDao = mockk(relaxed = true),
            userRepo = mockk(relaxed = true),
            settings = mockk(relaxed = true),
            questRepo = mockk(relaxed = true),
            database = mockk(relaxed = true),
            sessionCompletionReceiptDao = mockk(relaxed = true),
            transactionRunner = ImmediateRunner,
            rewardRepo = mockk(relaxed = true),
            learnerEventDao = mockk(relaxed = true),
            identityStore = mockk(relaxed = true),
            clock = clock,
        )

        val forecast = repository.dueForecast(USER_ID, days = 14)

        assertEquals(listOf(today, today + 2), forecast.map { it.dayBucket })
    }

    private object ImmediateRunner : TrailTransactionRunner {
        override suspend fun <T> inTransaction(block: suspend () -> T): T = block()
    }

    private companion object {
        const val USER_ID = 1L
    }
}

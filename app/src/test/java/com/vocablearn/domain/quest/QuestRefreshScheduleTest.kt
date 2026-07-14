package com.vocablearn.domain.quest

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class QuestRefreshScheduleTest {

    @Test
    fun `delay reaches a nearby local midnight`() {
        val zone = ZoneId.of("Asia/Shanghai")
        val now = Instant.parse("2026-07-13T15:59:30Z")

        val delay = QuestRefreshSchedule.delayMillis(now, zone)

        assertEquals(30_000L, delay)
    }

    @Test
    fun `delay is capped at fifteen minutes far from midnight`() {
        val delay = QuestRefreshSchedule.delayMillis(
            instant = Instant.parse("2026-07-13T12:00:00Z"),
            zone = ZoneId.of("UTC"),
        )

        assertEquals(15L * 60 * 1_000, delay)
    }

    @Test
    fun `sub-millisecond midnight delay uses nonzero minimum`() {
        val delay = QuestRefreshSchedule.delayMillis(
            instant = Instant.parse("2026-07-13T23:59:59.999999999Z"),
            zone = ZoneId.of("UTC"),
        )

        assertEquals(QuestRefreshSchedule.MIN_DELAY_MILLIS, delay)
    }

    @Test
    fun `local epoch day rolls at the supplied zone midnight`() {
        val zone = ZoneId.of("Asia/Shanghai")
        val before = QuestRefreshSchedule.epochDay(
            Instant.parse("2026-07-13T15:59:59.999Z"),
            zone,
        )
        val after = QuestRefreshSchedule.epochDay(
            Instant.parse("2026-07-13T16:00:00Z"),
            zone,
        )

        assertEquals(LocalDate.of(2026, 7, 13).toEpochDay().toInt(), before)
        assertEquals(LocalDate.of(2026, 7, 14).toEpochDay().toInt(), after)
    }
}

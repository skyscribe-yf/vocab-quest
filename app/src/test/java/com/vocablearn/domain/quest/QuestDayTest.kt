package com.vocablearn.domain.quest

import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class QuestDayTest {

    @Test
    fun `snapshot uses the supplied timezone for day bounds`() {
        val zone = ZoneId.of("Asia/Shanghai")
        val clock = Clock.fixed(Instant.parse("2026-07-13T22:30:00Z"), ZoneId.of("UTC"))

        val day = QuestDay.from(clock, zone)

        assertEquals(LocalDate.of(2026, 7, 14).toEpochDay().toInt(), day.epochDay)
        assertEquals(Instant.parse("2026-07-13T16:00:00Z").toEpochMilli(), day.startMillis)
        assertEquals(Instant.parse("2026-07-14T16:00:00Z").toEpochMilli(), day.endMillis)
    }

    @Test
    fun `spring-forward day spans 23 hours`() {
        val zone = ZoneId.of("America/New_York")
        val clock = Clock.fixed(Instant.parse("2026-03-08T12:00:00Z"), ZoneId.of("UTC"))

        val day = QuestDay.from(clock, zone)

        assertEquals(Instant.parse("2026-03-08T05:00:00Z").toEpochMilli(), day.startMillis)
        assertEquals(Instant.parse("2026-03-09T04:00:00Z").toEpochMilli(), day.endMillis)
        assertEquals(23L * 60 * 60 * 1_000, day.endMillis - day.startMillis)
    }

    @Test
    fun `fall-back day spans 25 hours`() {
        val zone = ZoneId.of("America/New_York")
        val clock = Clock.fixed(Instant.parse("2026-11-01T12:00:00Z"), ZoneId.of("UTC"))

        val day = QuestDay.from(clock, zone)

        assertEquals(Instant.parse("2026-11-01T04:00:00Z").toEpochMilli(), day.startMillis)
        assertEquals(Instant.parse("2026-11-02T05:00:00Z").toEpochMilli(), day.endMillis)
        assertEquals(25L * 60 * 60 * 1_000, day.endMillis - day.startMillis)
    }

    @Test
    fun `snapshots immediately around local midnight roll bounds and stamp together`() {
        val zone = ZoneId.of("Asia/Shanghai")
        val before = QuestDay.from(
            Clock.fixed(Instant.parse("2026-07-13T15:59:59.999Z"), ZoneId.of("UTC")),
            zone,
        )
        val after = QuestDay.from(
            Clock.fixed(Instant.parse("2026-07-13T16:00:00Z"), ZoneId.of("UTC")),
            zone,
        )

        assertEquals(LocalDate.of(2026, 7, 13).toEpochDay().toInt(), before.epochDay)
        assertEquals(LocalDate.of(2026, 7, 14).toEpochDay().toInt(), after.epochDay)
        assertEquals(before.endMillis, after.startMillis)
        assertEquals(Instant.parse("2026-07-13T16:00:00Z").toEpochMilli(), after.startMillis)
        assertEquals(Instant.parse("2026-07-14T16:00:00Z").toEpochMilli(), after.endMillis)
    }
}

package com.vocablearn.domain.quest

import java.time.Duration
import java.time.Instant
import java.time.ZoneId

object QuestRefreshSchedule {
    const val MIN_DELAY_MILLIS = 1_000L
    const val MAX_DELAY_MILLIS = 15L * 60 * 1_000

    fun delayMillis(
        instant: Instant,
        zone: ZoneId,
    ): Long {
        val nextMidnight = instant.atZone(zone)
            .toLocalDate()
            .plusDays(1)
            .atStartOfDay(zone)
            .toInstant()
        return Duration.between(instant, nextMidnight)
            .toMillis()
            .coerceIn(MIN_DELAY_MILLIS, MAX_DELAY_MILLIS)
    }

    fun epochDay(
        instant: Instant,
        zone: ZoneId,
    ): Int = QuestDay.from(instant, zone).epochDay
}

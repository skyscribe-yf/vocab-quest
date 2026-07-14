package com.vocablearn.domain.quest

import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** One local calendar day used consistently for quest generation, progress, and claims. */
data class QuestDay(
    val epochDay: Int,
    val startMillis: Long,
    val endMillis: Long,
) {
    companion object {
        fun from(
            clock: Clock,
            zone: ZoneId = ZoneId.systemDefault(),
        ): QuestDay = from(clock.instant(), zone)

        fun from(
            instant: Instant,
            zone: ZoneId = ZoneId.systemDefault(),
        ): QuestDay {
            val date = instant.atZone(zone).toLocalDate()
            return QuestDay(
                epochDay = date.toEpochDay().toInt(),
                startMillis = date.atStartOfDay(zone).toInstant().toEpochMilli(),
                endMillis = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),
            )
        }
    }
}

package com.vocablearn.domain.sync

import kotlinx.serialization.Serializable

/** Lamport clock helpers for last-writer-wins metadata merges. */
object LamportClock {
    fun next(local: Long, remote: Long): Long = maxOf(local, remote) + 1L

    fun wins(
        localCounter: Long,
        localDeviceId: String,
        remoteCounter: Long,
        remoteDeviceId: String,
    ): Boolean = when {
        remoteCounter > localCounter -> true
        remoteCounter < localCounter -> false
        else -> remoteDeviceId < localDeviceId
    }
}

@Serializable
enum class SyncRecordKind {
    USER,
    DECK,
    WORD,
    LEARNER_SETTINGS,
    REVIEW_EVENT,
    XP_EVENT,
    STAR_EVENT,
    BOOST_EVENT,
    STREAK_EVENT,
    ACHIEVEMENT_EVENT,
    ISLAND_EVENT,
    RACE_SUMMARY,
    TOMBSTONE,
}

@Serializable
data class SyncTombstone(
    val syncId: String,
    val kind: SyncRecordKind,
    val deletedAt: Long,
    val deviceId: String,
    val lamport: Long,
)

@Serializable
data class SyncManifestEntry(
    val syncId: String,
    val kind: SyncRecordKind,
    val lamport: Long,
    val deviceId: String,
    val updatedAt: Long,
    val deleted: Boolean = false,
)

object SyncMerge {
    /** Immutable events: keep both when ids differ; duplicate id is a no-op. */
    fun <T> unionById(local: List<T>, remote: List<T>, idOf: (T) -> String): List<T> {
        val map = LinkedHashMap<String, T>()
        local.forEach { map[idOf(it)] = it }
        remote.forEach { item -> map.putIfAbsent(idOf(item), item) }
        return map.values.toList()
    }

    /**
     * Orders [items] by [keyOf] and drops everything up to and including [resumeAfter], so a
     * caller can stream them as keyset pages. No cursor returns everything, in order.
     */
    fun <T> orderForPaging(items: List<T>, keyOf: (T) -> String, resumeAfter: String?): List<T> {
        val sorted = items.sortedBy(keyOf)
        if (resumeAfter == null) return sorted
        val from = sorted.indexOfFirst { keyOf(it) > resumeAfter }
        return if (from < 0) emptyList() else sorted.subList(from, sorted.size)
    }

    /**
     * LWW on (lamport, deviceId). Equal counters fall back to the lexicographically smaller
     * device id, so a tombstone at the same counter as a live write can lose to it; a delete
     * only reliably wins with a strictly greater counter.
     */
    fun shouldApplyRemote(
        localLamport: Long?,
        localDeviceId: String?,
        localDeleted: Boolean,
        remoteLamport: Long,
        remoteDeviceId: String,
        remoteDeleted: Boolean,
    ): Boolean {
        if (localLamport == null) return true
        return LamportClock.wins(
            localCounter = localLamport,
            localDeviceId = localDeviceId.orEmpty(),
            remoteCounter = remoteLamport,
            remoteDeviceId = remoteDeviceId,
        )
    }
}

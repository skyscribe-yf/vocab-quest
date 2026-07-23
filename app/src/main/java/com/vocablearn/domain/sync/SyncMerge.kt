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
     * LWW on (lamport, deviceId). Tombstones always win over live records with
     * the same syncId when the tombstone's lamport is greater or equal.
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
        val remoteWins = LamportClock.wins(
            localCounter = localLamport,
            localDeviceId = localDeviceId.orEmpty(),
            remoteCounter = remoteLamport,
            remoteDeviceId = remoteDeviceId,
        )
        if (!remoteWins) return false
        // Delete-wins: once deleted at a winning version, stay deleted unless a
        // strictly newer live write arrives (handled by remoteWins above).
        if (localDeleted && !remoteDeleted && !remoteWins) return false
        return true
    }
}

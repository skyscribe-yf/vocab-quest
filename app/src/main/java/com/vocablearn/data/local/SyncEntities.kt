package com.vocablearn.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * Append-only learner event used for multi-master family sync.
 * Local projections (progress, XP, stars, …) are rebuilt from these rows.
 */
@Serializable
@Entity(
    tableName = "learner_events",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["userId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("userId"),
        Index("kind"),
        Index("createdAt"),
        Index(value = ["userId", "kind", "createdAt"]),
    ],
)
data class LearnerEventEntity(
    @PrimaryKey val eventId: String,
    val userId: Long,
    /** Matches [com.vocablearn.domain.sync.SyncRecordKind] name for event kinds. */
    val kind: String,
    val payloadJson: String,
    val createdAt: Long,
    val deviceId: String,
    val lamport: Long,
)

/**
 * Manifest projection of [LearnerEventEntity]: the fields [com.vocablearn.data.p2p.sync.SyncEngine]
 * needs to advertise what this device holds, without loading every event's payload.
 */
data class LearnerEventManifestRow(
    val eventId: String,
    val kind: String,
    val lamport: Long,
    val deviceId: String,
    val createdAt: Long,
)

@Serializable
@Entity(
    tableName = "learner_settings",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["userId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class LearnerSettingsEntity(
    @PrimaryKey val userId: Long,
    val syncId: String,
    val dailyGoal: Int = 10,
    val practiceStyle: String = "MIXED",
    val questLineupJson: String? = null,
    val questHighWaterDay: Int = 0,
    val lamport: Long = 0L,
    val deviceId: String = "",
    val updatedAt: Long = 0L,
)

@Serializable
@Entity(tableName = "sync_tombstones", indices = [Index("kind"), Index("deletedAt")])
data class SyncTombstoneEntity(
    @PrimaryKey val syncId: String,
    val kind: String,
    val deletedAt: Long,
    val deviceId: String,
    val lamport: Long,
)

@Serializable
@Entity(
    tableName = "race_summaries",
    indices = [Index("startedAt"), Index("finishedAt")],
)
data class RaceSummaryEntity(
    @PrimaryKey val raceId: String,
    val level: String,
    val startedAt: Long,
    val finishedAt: Long,
    val standingsJson: String,
    val deviceId: String,
    val lamport: Long,
)

/** Trusted family peer (public-key pin). Private keys stay in Android Keystore. */
@Serializable
@Entity(tableName = "family_members")
data class FamilyMemberEntity(
    @PrimaryKey val deviceId: String,
    val familyId: String,
    val displayName: String,
    val publicKeyPin: String,
    val pairedAt: Long,
    val lastSeenAt: Long = 0L,
    val revoked: Boolean = false,
)

@Serializable
@Entity(tableName = "device_meta")
data class DeviceMetaEntity(
    @PrimaryKey val key: String,
    val value: String,
)

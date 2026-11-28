package com.vocablearn.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LearnerEventDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(event: LearnerEventEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(events: List<LearnerEventEntity>): List<Long>

    @Query("SELECT * FROM learner_events WHERE eventId = :eventId")
    suspend fun byId(eventId: String): LearnerEventEntity?

    @Query(
        """SELECT * FROM learner_events
           WHERE userId = :userId AND kind = :kind
           ORDER BY createdAt ASC, eventId ASC""",
    )
    suspend fun forUserKind(userId: Long, kind: String): List<LearnerEventEntity>

    @Query(
        """SELECT * FROM learner_events
           WHERE userId = :userId
           ORDER BY createdAt ASC, eventId ASC""",
    )
    suspend fun forUser(userId: Long): List<LearnerEventEntity>

    @Query("SELECT * FROM learner_events ORDER BY createdAt ASC, eventId ASC")
    suspend fun all(): List<LearnerEventEntity>

    /**
     * Sync-manifest fields only, skipping payloadJson (which the manifest never reads and
     * which dominates the table's size as review history grows).
     */
    @Query("SELECT eventId, kind, lamport, deviceId, createdAt FROM learner_events")
    suspend fun manifestRows(): List<LearnerEventManifestRow>

    @Query("SELECT EXISTS(SELECT 1 FROM learner_events WHERE eventId = :eventId)")
    suspend fun exists(eventId: String): Boolean

    @Query("DELETE FROM learner_events")
    suspend fun deleteAll()

    @Query("DELETE FROM learner_events WHERE userId = :userId")
    suspend fun deleteForUser(userId: Long)
}

@Dao
interface LearnerSettingsDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(settings: LearnerSettingsEntity)

    @Query("SELECT * FROM learner_settings WHERE userId = :userId")
    suspend fun forUser(userId: Long): LearnerSettingsEntity?

    @Query("SELECT * FROM learner_settings WHERE userId = :userId")
    fun observe(userId: Long): Flow<LearnerSettingsEntity?>

    @Query("SELECT * FROM learner_settings ORDER BY userId ASC")
    suspend fun all(): List<LearnerSettingsEntity>

    @Query("DELETE FROM learner_settings")
    suspend fun deleteAll()
}

@Dao
interface SyncTombstoneDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(tombstone: SyncTombstoneEntity)

    @Query("SELECT * FROM sync_tombstones WHERE syncId = :syncId")
    suspend fun byId(syncId: String): SyncTombstoneEntity?

    @Query("SELECT * FROM sync_tombstones ORDER BY deletedAt ASC")
    suspend fun all(): List<SyncTombstoneEntity>

    @Query("DELETE FROM sync_tombstones")
    suspend fun deleteAll()
}

@Dao
interface RaceSummaryDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(summary: RaceSummaryEntity): Long

    @Query("SELECT * FROM race_summaries WHERE raceId = :raceId")
    suspend fun byId(raceId: String): RaceSummaryEntity?

    @Query("SELECT * FROM race_summaries ORDER BY finishedAt DESC")
    suspend fun all(): List<RaceSummaryEntity>

    @Query("DELETE FROM race_summaries")
    suspend fun deleteAll()
}

@Dao
interface FamilyMemberDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(member: FamilyMemberEntity)

    @Query("SELECT * FROM family_members WHERE deviceId = :deviceId")
    suspend fun byId(deviceId: String): FamilyMemberEntity?

    @Query("SELECT * FROM family_members WHERE revoked = 0 ORDER BY pairedAt ASC")
    suspend fun active(): List<FamilyMemberEntity>

    @Query("SELECT * FROM family_members WHERE revoked = 0 ORDER BY pairedAt ASC")
    fun observeActive(): Flow<List<FamilyMemberEntity>>

    @Query("SELECT * FROM family_members ORDER BY pairedAt ASC")
    suspend fun all(): List<FamilyMemberEntity>

    @Query(
        """UPDATE family_members
           SET revoked = 1, lastSeenAt = :at
           WHERE deviceId = :deviceId""",
    )
    suspend fun revoke(deviceId: String, at: Long): Int

    @Query("UPDATE family_members SET lastSeenAt = :at WHERE deviceId = :deviceId")
    suspend fun touch(deviceId: String, at: Long): Int

    @Query("DELETE FROM family_members")
    suspend fun deleteAll()
}

@Dao
interface DeviceMetaDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(meta: DeviceMetaEntity)

    @Query("SELECT value FROM device_meta WHERE key = :key")
    suspend fun get(key: String): String?

    @Query("DELETE FROM device_meta WHERE key = :key")
    suspend fun delete(key: String)

    @Query("DELETE FROM device_meta")
    suspend fun deleteAll()
}

package com.vocablearn.data.p2p.sync

import com.vocablearn.data.local.BackupDao
import com.vocablearn.data.local.DeckDao
import com.vocablearn.data.local.DeckEntity
import com.vocablearn.data.local.LearnerEventDao
import com.vocablearn.data.local.LearnerEventEntity
import com.vocablearn.data.local.LearnerSettingsDao
import com.vocablearn.data.local.LearnerSettingsEntity
import com.vocablearn.data.local.RaceSummaryDao
import com.vocablearn.data.local.RaceSummaryEntity
import com.vocablearn.data.local.SyncTombstoneDao
import com.vocablearn.data.local.SyncTombstoneEntity
import com.vocablearn.data.local.UserDao
import com.vocablearn.data.local.UserEntity
import com.vocablearn.data.local.VocabDatabase
import com.vocablearn.data.local.WordDao
import com.vocablearn.data.local.WordEntity
import com.vocablearn.data.p2p.DeviceIdentityStore
import com.vocablearn.data.p2p.protocol.SyncAckMessage
import com.vocablearn.data.p2p.protocol.SyncBatchMessage
import com.vocablearn.data.p2p.protocol.SyncManifestMessage
import com.vocablearn.data.p2p.protocol.P2pProtocol
import com.vocablearn.data.p2p.protocol.ProtocolLimits
import com.vocablearn.domain.sync.SyncManifestEntry
import com.vocablearn.domain.sync.SyncMerge
import com.vocablearn.domain.sync.SyncRecordKind
import androidx.room.withTransaction
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class SyncRecord(
    val kind: SyncRecordKind,
    val syncId: String,
    val lamport: Long,
    val deviceId: String,
    val updatedAt: Long,
    val deleted: Boolean = false,
    val payloadJson: String,
)

/**
 * Deterministic full-family sync: manifests + bounded batches, event union, LWW metadata.
 */
@Singleton
class SyncEngine @Inject constructor(
    private val database: VocabDatabase,
    private val userDao: UserDao,
    private val deckDao: DeckDao,
    private val wordDao: WordDao,
    private val learnerEventDao: LearnerEventDao,
    private val learnerSettingsDao: LearnerSettingsDao,
    private val tombstoneDao: SyncTombstoneDao,
    private val raceSummaryDao: RaceSummaryDao,
    private val backupDao: BackupDao,
    private val identity: DeviceIdentityStore,
    private val projector: EventProjector,
) {
    suspend fun buildManifest(): SyncManifestMessage {
        val deviceId = identity.ensureDeviceId()
        val entries = mutableListOf<SyncManifestEntry>()
        userDao.allNow().forEach { u ->
            if (u.syncId.isNotBlank()) {
                entries += SyncManifestEntry(u.syncId, SyncRecordKind.USER, u.lamport, u.syncDeviceId.ifBlank { deviceId }, u.createdAt)
            }
        }
        deckDao.allNow().forEach { d ->
            if (d.syncId.isNotBlank()) {
                entries += SyncManifestEntry(d.syncId, SyncRecordKind.DECK, d.lamport, d.syncDeviceId.ifBlank { deviceId }, d.createdAt)
            }
        }
        // words via backup snapshot for simplicity
        backupDao.words().forEach { w ->
            if (w.syncId.isNotBlank()) {
                entries += SyncManifestEntry(w.syncId, SyncRecordKind.WORD, w.lamport, w.syncDeviceId.ifBlank { deviceId }, 0L)
            }
        }
        learnerSettingsDao.all().forEach { s ->
            entries += SyncManifestEntry(s.syncId, SyncRecordKind.LEARNER_SETTINGS, s.lamport, s.deviceId.ifBlank { deviceId }, s.updatedAt)
        }
        learnerEventDao.manifestRows().forEach { e ->
            val kind = runCatching { SyncRecordKind.valueOf(e.kind) }.getOrNull() ?: return@forEach
            entries += SyncManifestEntry(e.eventId, kind, e.lamport, e.deviceId, e.createdAt)
        }
        tombstoneDao.all().forEach { t ->
            entries += SyncManifestEntry(
                t.syncId,
                runCatching { SyncRecordKind.valueOf(t.kind) }.getOrDefault(SyncRecordKind.TOMBSTONE),
                t.lamport,
                t.deviceId,
                t.deletedAt,
                deleted = true,
            )
        }
        raceSummaryDao.all().forEach { r ->
            entries += SyncManifestEntry(r.raceId, SyncRecordKind.RACE_SUMMARY, r.lamport, r.deviceId, r.finishedAt)
        }
        return SyncManifestMessage(
            messageId = UUID.randomUUID().toString(),
            sentAt = System.currentTimeMillis(),
            deviceId = deviceId,
            entries = entries,
        )
    }

    suspend fun recordsNeededByRemote(remote: SyncManifestMessage): SyncBatchMessage {
        val localEntries = buildManifest().entries.associateBy { it.syncId }
        val remoteMap = remote.entries.associateBy { it.syncId }
        // "local"/"remote" are from the asking device's point of view: send our record when the
        // copy the remote already has would lose to it (or is missing).
        val needed = localEntries.values.filter { ours ->
            val theirs = remoteMap[ours.syncId]
            theirs == null || SyncMerge.shouldApplyRemote(
                localLamport = theirs.lamport,
                localDeviceId = theirs.deviceId,
                localDeleted = theirs.deleted,
                remoteLamport = ours.lamport,
                remoteDeviceId = ours.deviceId,
                remoteDeleted = ours.deleted,
            )
        }
        // Keyset pagination: a batch is capped by ProtocolLimits.MAX_BATCH_RECORDS, so the
        // receiver keeps asking (hasMore) with the last syncId as cursor until the stream ends.
        val ordered = SyncMerge.orderForPaging(needed, { it.syncId }, remote.resumeAfter)
        val page = ordered.take(ProtocolLimits.MAX_BATCH_RECORDS)
        val records = page.mapNotNull { loadRecord(it) }
        return SyncBatchMessage(
            messageId = UUID.randomUUID().toString(),
            sentAt = System.currentTimeMillis(),
            deviceId = identity.ensureDeviceId(),
            recordsJson = records.map { P2pProtocol.json.encodeToString(SyncRecord.serializer(), it) },
            cursor = page.lastOrNull()?.syncId,
            hasMore = ordered.size > page.size,
        )
    }

    suspend fun applyBatch(batch: SyncBatchMessage): SyncAckMessage {
        val records = batch.recordsJson.map {
            P2pProtocol.json.decodeFromString(SyncRecord.serializer(), it)
        }
        database.withTransaction {
            records.forEach { applyRecord(it) }
            projector.rebuildAffected(records)
        }
        return SyncAckMessage(
            messageId = UUID.randomUUID().toString(),
            sentAt = System.currentTimeMillis(),
            deviceId = identity.ensureDeviceId(),
            cursor = batch.cursor,
            ok = true,
        )
    }

    private suspend fun loadRecord(entry: SyncManifestEntry): SyncRecord? {
        if (entry.deleted) {
            val t = tombstoneDao.byId(entry.syncId) ?: return null
            return SyncRecord(
                kind = SyncRecordKind.TOMBSTONE,
                syncId = t.syncId,
                lamport = t.lamport,
                deviceId = t.deviceId,
                updatedAt = t.deletedAt,
                deleted = true,
                payloadJson = P2pProtocol.json.encodeToString(
                    SyncTombstoneEntity.serializer(),
                    t,
                ),
            )
        }
        return when (entry.kind) {
            SyncRecordKind.USER -> userDao.allNow().find { it.syncId == entry.syncId }?.let {
                SyncRecord(entry.kind, entry.syncId, it.lamport, it.syncDeviceId, it.createdAt, false, P2pProtocol.json.encodeToString(UserEntity.serializer(), it))
            }
            SyncRecordKind.DECK -> deckDao.allNow().find { it.syncId == entry.syncId }?.let {
                SyncRecord(entry.kind, entry.syncId, it.lamport, it.syncDeviceId, it.createdAt, false, P2pProtocol.json.encodeToString(DeckEntity.serializer(), it))
            }
            SyncRecordKind.WORD -> backupDao.words().find { it.syncId == entry.syncId }?.let {
                SyncRecord(entry.kind, entry.syncId, it.lamport, it.syncDeviceId, 0L, false, P2pProtocol.json.encodeToString(WordEntity.serializer(), it))
            }
            SyncRecordKind.LEARNER_SETTINGS -> learnerSettingsDao.all().find { it.syncId == entry.syncId }?.let {
                SyncRecord(entry.kind, entry.syncId, it.lamport, it.deviceId, it.updatedAt, false, P2pProtocol.json.encodeToString(LearnerSettingsEntity.serializer(), it))
            }
            SyncRecordKind.RACE_SUMMARY -> raceSummaryDao.byId(entry.syncId)?.let {
                SyncRecord(entry.kind, entry.syncId, it.lamport, it.deviceId, it.finishedAt, false, P2pProtocol.json.encodeToString(RaceSummaryEntity.serializer(), it))
            }
            SyncRecordKind.REVIEW_EVENT,
            SyncRecordKind.XP_EVENT,
            SyncRecordKind.STAR_EVENT,
            SyncRecordKind.BOOST_EVENT,
            SyncRecordKind.STREAK_EVENT,
            SyncRecordKind.ACHIEVEMENT_EVENT,
            SyncRecordKind.ISLAND_EVENT,
            -> learnerEventDao.byId(entry.syncId)?.let {
                SyncRecord(entry.kind, entry.syncId, it.lamport, it.deviceId, it.createdAt, false, P2pProtocol.json.encodeToString(LearnerEventEntity.serializer(), it))
            }
            SyncRecordKind.TOMBSTONE -> null
        }
    }

    private suspend fun applyRecord(record: SyncRecord) {
        if (record.deleted || record.kind == SyncRecordKind.TOMBSTONE) {
            val t = P2pProtocol.json.decodeFromString(SyncTombstoneEntity.serializer(), record.payloadJson)
            val existing = tombstoneDao.byId(t.syncId)
            if (existing == null || SyncMerge.shouldApplyRemote(
                    existing.lamport, existing.deviceId, true, t.lamport, t.deviceId, true,
                )
            ) {
                tombstoneDao.upsert(t)
            }
            return
        }
        when (record.kind) {
            SyncRecordKind.USER -> {
                val remote = P2pProtocol.json.decodeFromString(UserEntity.serializer(), record.payloadJson)
                val local = userDao.allNow().find { it.syncId == remote.syncId }
                if (local == null) {
                    userDao.insert(remote.copy(id = 0))
                } else if (SyncMerge.shouldApplyRemote(
                        local.lamport, local.syncDeviceId, false, remote.lamport, remote.syncDeviceId, false,
                    )
                ) {
                    userDao.update(
                        local.copy(
                            name = remote.name,
                            avatarSeed = remote.avatarSeed,
                            lamport = remote.lamport,
                            syncDeviceId = remote.syncDeviceId,
                        ),
                    )
                }
            }
            SyncRecordKind.DECK -> {
                val remote = P2pProtocol.json.decodeFromString(DeckEntity.serializer(), record.payloadJson)
                val local = deckDao.allNow().find { it.syncId == remote.syncId }
                if (local == null) {
                    // Remap owner by syncId if needed — ponytail: insert with null owner when unresolved
                    deckDao.insert(remote.copy(id = 0, ownerUserId = remapOwner(remote.ownerUserId, remote)))
                } else if (SyncMerge.shouldApplyRemote(
                        local.lamport, local.syncDeviceId, false, remote.lamport, remote.syncDeviceId, false,
                    )
                ) {
                    deckDao.update(local.copy(name = remote.name, description = remote.description, lamport = remote.lamport, syncDeviceId = remote.syncDeviceId))
                }
            }
            SyncRecordKind.WORD -> {
                val remote = P2pProtocol.json.decodeFromString(WordEntity.serializer(), record.payloadJson)
                val local = backupDao.words().find { it.syncId == remote.syncId }
                if (local == null) {
                    val deckId = remapDeck(remote.deckId, remote)
                    wordDao.insert(remote.copy(id = 0, deckId = deckId, ownerUserId = remapOwnerUser(remote.ownerUserId)))
                } else if (SyncMerge.shouldApplyRemote(
                        local.lamport, local.syncDeviceId, false, remote.lamport, remote.syncDeviceId, false,
                    )
                ) {
                    wordDao.update(
                        local.copy(
                            text = remote.text,
                            definition = remote.definition,
                            phonetic = remote.phonetic,
                            partOfSpeech = remote.partOfSpeech,
                            example = remote.example,
                            exampleTranslation = remote.exampleTranslation,
                            difficulty = remote.difficulty,
                            tags = remote.tags,
                            lamport = remote.lamport,
                            syncDeviceId = remote.syncDeviceId,
                        ),
                    )
                }
            }
            SyncRecordKind.LEARNER_SETTINGS -> {
                val remote = P2pProtocol.json.decodeFromString(LearnerSettingsEntity.serializer(), record.payloadJson)
                val localUser = userDao.allNow().find { it.syncId == remote.syncId.removePrefix("settings:").let { sid ->
                    // settings syncId is settings:<uuid or local>
                    userDao.allNow().find { u -> u.syncId == remote.syncId.removePrefix("settings:") || SyncIdsMatch.settingsBelongs(u, remote) }?.syncId
                } }
                // Resolve user by matching settings syncId pattern settings:<userSyncId> or settings:<localId>
                val user = resolveUserForSettings(remote) ?: return
                val local = learnerSettingsDao.forUser(user.id)
                if (local == null || SyncMerge.shouldApplyRemote(
                        local.lamport, local.deviceId, false, remote.lamport, remote.deviceId, false,
                    )
                ) {
                    learnerSettingsDao.upsert(remote.copy(userId = user.id))
                }
            }
            SyncRecordKind.REVIEW_EVENT,
            SyncRecordKind.XP_EVENT,
            SyncRecordKind.STAR_EVENT,
            SyncRecordKind.BOOST_EVENT,
            SyncRecordKind.STREAK_EVENT,
            SyncRecordKind.ACHIEVEMENT_EVENT,
            SyncRecordKind.ISLAND_EVENT,
            -> {
                val remote = P2pProtocol.json.decodeFromString(LearnerEventEntity.serializer(), record.payloadJson)
                if (!learnerEventDao.exists(remote.eventId)) {
                    val user = userDao.allNow().find { it.id == remote.userId }
                        ?: userDao.allNow().find { it.syncId == extractUserSync(remote) }
                        ?: return
                    learnerEventDao.insert(remote.copy(userId = user.id))
                }
            }
            SyncRecordKind.RACE_SUMMARY -> {
                val remote = P2pProtocol.json.decodeFromString(RaceSummaryEntity.serializer(), record.payloadJson)
                if (raceSummaryDao.byId(remote.raceId) == null) {
                    raceSummaryDao.insert(remote)
                }
            }
            SyncRecordKind.TOMBSTONE -> Unit
        }
    }

    private suspend fun remapOwner(ownerUserId: Long?, remote: DeckEntity): Long? {
        if (ownerUserId == null) return null
        return remapOwnerUser(ownerUserId)
    }

    private suspend fun remapOwnerUser(ownerUserId: Long?): Long? {
        if (ownerUserId == null) return null
        // After insert-with-new-ids, owner remapping uses sync — ponytail: keep null if unknown
        return userDao.byId(ownerUserId)?.id
    }

    private suspend fun remapDeck(deckId: Long, remote: WordEntity): Long {
        deckDao.byId(deckId)?.let { return it.id }
        return deckDao.allNow().find { it.syncId == remote.syncId }?.id ?: deckId
    }

    private suspend fun resolveUserForSettings(remote: LearnerSettingsEntity): UserEntity? {
        val suffix = remote.syncId.removePrefix("settings:")
        return userDao.allNow().find { it.syncId == suffix || it.id.toString() == suffix || it.syncId == remote.syncId }
            ?: userDao.byId(remote.userId)
    }

    private fun extractUserSync(event: LearnerEventEntity): String? = null
}

private object SyncIdsMatch {
    fun settingsBelongs(user: UserEntity, settings: LearnerSettingsEntity): Boolean =
        settings.syncId == "settings:${user.syncId}" || settings.syncId == "settings:${user.id}"
}

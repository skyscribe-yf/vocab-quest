package com.vocablearn.data.repository

import com.vocablearn.data.local.LearnerEventDao
import com.vocablearn.data.local.LearnerEventEntity
import com.vocablearn.data.local.LearnerSettingsDao
import com.vocablearn.data.local.LearnerSettingsEntity
import com.vocablearn.data.local.UserDao
import com.vocablearn.data.local.UserEntity
import com.vocablearn.data.p2p.DeviceIdentityStore
import com.vocablearn.data.p2p.SyncIds
import com.vocablearn.data.p2p.sync.StreakEventPayload
import com.vocablearn.domain.AvatarCatalog
import com.vocablearn.domain.LocalAvatar
import com.vocablearn.data.p2p.sync.XpEventPayload
import com.vocablearn.domain.quest.QuestDay
import com.vocablearn.domain.sync.SyncRecordKind
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UserRepository @Inject constructor(
    private val userDao: UserDao,
    private val learnerSettingsDao: LearnerSettingsDao,
    private val learnerEventDao: LearnerEventDao,
    private val identityStore: DeviceIdentityStore,
) {
    private val eventJson = Json { encodeDefaults = true }

    fun observeAll(): Flow<List<UserEntity>> = userDao.observeAll()

    fun observeUser(id: Long): Flow<UserEntity?> = userDao.observeById(id)

    suspend fun get(id: Long): UserEntity? = userDao.byId(id)

    suspend fun create(name: String, avatarSeed: String): Long {
        val syncId = SyncIds.newUuid()
        val id = userDao.insert(
            UserEntity(
                name = name.trim(),
                avatarSeed = avatarSeed,
                syncId = syncId,
            ),
        )
        learnerSettingsDao.upsert(
            LearnerSettingsEntity(
                userId = id,
                syncId = SyncIds.settingsForUser(syncId),
                updatedAt = System.currentTimeMillis(),
            ),
        )
        return id
    }

    suspend fun rename(id: Long, name: String, avatarSeed: String) {
        val u = userDao.byId(id) ?: return
        userDao.update(u.copy(name = name.trim(), avatarSeed = avatarSeed))
    }

    suspend fun updateAvatar(id: Long, avatarKey: String) {
        if (!AvatarCatalog.contains(avatarKey)) return
        val user = userDao.byId(id) ?: return
        userDao.update(user.copy(avatarSeed = avatarKey))
    }

    /** Points the avatar at a locally-picked image stored by [AvatarImageStore]. */
    suspend fun updateAvatarImage(id: Long, fileName: String) {
        if (fileName.isBlank()) return
        val user = userDao.byId(id) ?: return
        userDao.update(user.copy(avatarSeed = LocalAvatar.key(fileName)))
    }

    suspend fun delete(id: Long) = userDao.delete(id)

    /** Zeroes the learning counters carried on the user row (XP + streak). */
    suspend fun resetStats(userId: Long) = userDao.resetStats(userId)

    suspend fun addXp(userId: Long, xp: Long, source: String = "xp") {
        if (xp == 0L) return
        userDao.addXp(userId, xp)
        appendXpEvent(userId, xp, source)
    }

    /**
     * Update the streak for [userId] given today's epoch day. Consecutive days extend the
     * streak; a gap resets it to 1 (today counts) unless [tryConsumeStreakShield] consumes a
     * shield, in which case the streak survives the gap. Same-day re-entry is a no-op.
     */
    suspend fun touchStreak(
        userId: Long,
        todayDay: Int = todayEpochDay(),
        tryConsumeStreakShield: suspend () -> Boolean = { false },
    ): Int {
        val u = userDao.byId(userId) ?: return 0
        if (u.lastStreakDay == todayDay) return u.streakDays
        val newStreak = when {
            u.lastStreakDay == todayDay - 1 -> u.streakDays + 1
            u.lastStreakDay > 0 && u.lastStreakDay < todayDay - 1 && tryConsumeStreakShield() -> u.streakDays
            else -> 1
        }
        userDao.setStreak(userId, newStreak, todayDay)
        appendStreakEvent(userId, newStreak, todayDay)
        return newStreak
    }

    private suspend fun appendXpEvent(userId: Long, xp: Long, source: String) {
        val now = System.currentTimeMillis()
        val deviceId = runCatching { identityStore.ensureDeviceId() }.getOrDefault("local")
        learnerEventDao.insert(
            LearnerEventEntity(
                eventId = UUID.randomUUID().toString(),
                userId = userId,
                kind = SyncRecordKind.XP_EVENT.name,
                payloadJson = eventJson.encodeToString(XpEventPayload(delta = xp, source = source)),
                createdAt = now,
                deviceId = deviceId,
                lamport = now,
            ),
        )
    }

    private suspend fun appendStreakEvent(userId: Long, streakDays: Int, epochDay: Int) {
        val now = System.currentTimeMillis()
        val deviceId = runCatching { identityStore.ensureDeviceId() }.getOrDefault("local")
        learnerEventDao.insert(
            LearnerEventEntity(
                eventId = UUID.randomUUID().toString(),
                userId = userId,
                kind = SyncRecordKind.STREAK_EVENT.name,
                payloadJson = eventJson.encodeToString(
                    StreakEventPayload(streakDays = streakDays, epochDay = epochDay),
                ),
                createdAt = now,
                deviceId = deviceId,
                lamport = now,
            ),
        )
    }

    companion object {
        /**
         * The learner's local calendar day. Streaks, quests, the daily goal and the daily chest
         * must all agree on where a day starts, so this delegates to [QuestDay] rather than
         * bucketing UTC millis — otherwise a UTC+8 learner's day flips at 08:00 local time.
         */
        fun todayEpochDay(
            instant: Instant = Instant.now(),
            zone: ZoneId = ZoneId.systemDefault(),
        ): Int = QuestDay.from(instant, zone).epochDay

        /** A deterministic emoji avatar from a string seed — no image assets needed. */
        fun avatarFor(seed: String): String = AvatarCatalog.forSeed(seed).emoji
    }
}

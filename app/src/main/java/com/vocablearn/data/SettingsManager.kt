package com.vocablearn.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.vocablearn.data.backup.SettingsSnapshot
import com.vocablearn.data.backup.UserSettingsPayload
import com.vocablearn.data.local.LearnerSettingsDao
import com.vocablearn.data.local.LearnerSettingsEntity
import com.vocablearn.data.local.UserDao
import com.vocablearn.data.p2p.DeviceIdentityStore
import com.vocablearn.data.p2p.SyncIds
import com.vocablearn.data.repository.UserRepository
import com.vocablearn.data.tts.MimoVoice
import com.vocablearn.domain.curriculum.UnitCatalog
import com.vocablearn.domain.practice.PracticeStyle
import com.vocablearn.domain.quest.DailyQuest
import com.vocablearn.domain.quest.DailyQuestGenerator
import com.vocablearn.domain.quest.DailyQuestLineup
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/**
 * Identifies whether a DataStore reward was just claimed, belongs to this durable settlement, or
 * has already been claimed elsewhere. [OWNED] is the recovery signal after a process death.
 */
enum class RewardClaimOutcome {
    CLAIMED,
    OWNED,
    OWNED_BY_OTHER,
    UNAVAILABLE,
    ;

    val isOwnedByCaller: Boolean
        get() = this == CLAIMED || this == OWNED
}

/** App/user settings not tied to the forgetting-curve DB — daily goal + reminder prefs. */
class SettingsManager(
    private val settingsStore: DataStore<Preferences>,
    private val learnerSettingsDao: LearnerSettingsDao? = null,
    private val userDao: UserDao? = null,
    private val identityStore: DeviceIdentityStore? = null,
) {
    private val reminderEnabledKey = booleanPreferencesKey("reminder_enabled")
    private val reminderHourKey = intPreferencesKey("reminder_hour")
    private val settingsGuideWantedKey = booleanPreferencesKey("settings_guide_wanted")
    private val mimoVoiceKey = stringPreferencesKey("mimo_voice")
    private fun goalKey(userId: Long) = intPreferencesKey("goal_$userId")
    private fun legacyGoalBonusDayKey(userId: Long) = intPreferencesKey("goal_bonus_day_$userId")
    private fun legacyGoalBonusOwnerKey(userId: Long) = stringPreferencesKey("goal_bonus_owner_$userId")
    // ponytail: per-day receipt ownership keys are retained indefinitely; prune keys once their
    // matching portable Room receipt ages out if settings growth becomes measurable.
    private fun goalBonusOwnerKey(userId: Long, epochDay: Int) =
        stringPreferencesKey("settlement_goal_owner_${userId}_$epochDay")
    private fun practiceStyleKey(userId: Long) = stringPreferencesKey("practice_style_$userId")
    private fun phoneticHintEnabledKey(userId: Long) = booleanPreferencesKey("phonetic_hint_enabled_$userId")
    private fun currentUnitKey(userId: Long) = stringPreferencesKey("current_unit_$userId")
    private fun completedPassagesKey(userId: Long) = stringPreferencesKey("completed_passages_$userId")
    private fun legacyQuestClaimDayKey(userId: Long) = intPreferencesKey("quest_claim_day_$userId")
    private fun legacyQuestClaimMaskKey(userId: Long) = intPreferencesKey("quest_claim_mask_$userId")
    private fun legacyQuestClaimOwnerKey(userId: Long, slot: Int) =
        stringPreferencesKey("quest_claim_owner_${userId}_$slot")
    private fun questClaimOwnerKey(userId: Long, epochDay: Int, slot: Int) =
        stringPreferencesKey("settlement_quest_owner_${userId}_${epochDay}_$slot")
    private fun legacyQuestComboDayKey(userId: Long) = intPreferencesKey("quest_combo_day_$userId")
    private fun legacyQuestComboOwnerKey(userId: Long) = stringPreferencesKey("quest_combo_owner_$userId")
    private fun questComboOwnerKey(userId: Long, epochDay: Int) =
        stringPreferencesKey("settlement_quest_combo_owner_${userId}_$epochDay")
    private fun questLineupKey(userId: Long) = stringPreferencesKey("quest_lineup_$userId")
    private fun questHighWaterDayKey(userId: Long) = intPreferencesKey("quest_high_water_day_$userId")

    val reminderEnabled: Flow<Boolean> = settingsStore.data.map { it[reminderEnabledKey] ?: false }
    val reminderHour: Flow<Int> = settingsStore.data.map { it[reminderHourKey] ?: DEFAULT_HOUR }
    /** When true, Profile shows the settings beginners' guide (default on for first visit). */
    val settingsGuideWanted: Flow<Boolean> =
        settingsStore.data.map { it[settingsGuideWantedKey] ?: true }
    /** Device-level provider voice; generated audio remains shared ephemeral output. */
    val mimoVoice: Flow<MimoVoice> = settingsStore.data.map { MimoVoice.fromWireName(it[mimoVoiceKey]) }

    fun dailyGoal(userId: Long): Flow<Int> = settingsStore.data.map { it[goalKey(userId)] ?: DEFAULT_GOAL }
    fun practiceStyle(userId: Long): Flow<PracticeStyle> = settingsStore.data.map { it.toPracticeStyle(userId) }

    /** When true, hear-then-spell (typed recall) prompts also show the phonetic spelling. */
    fun phoneticHintEnabled(userId: Long): Flow<Boolean> =
        settingsStore.data.map { it[phoneticHintEnabledKey(userId)] ?: false }

    suspend fun dailyGoalNow(userId: Long): Int = settingsStore.data.first()[goalKey(userId)] ?: DEFAULT_GOAL
    suspend fun practiceStyleNow(userId: Long): PracticeStyle = settingsStore.data.first().toPracticeStyle(userId)

    suspend fun phoneticHintEnabledNow(userId: Long): Boolean =
        settingsStore.data.first()[phoneticHintEnabledKey(userId)] ?: false

    suspend fun reminderEnabledNow(): Boolean = settingsStore.data.first()[reminderEnabledKey] ?: false

    suspend fun reminderHourNow(): Int = settingsStore.data.first()[reminderHourKey] ?: DEFAULT_HOUR

    suspend fun mimoVoiceNow(): MimoVoice = MimoVoice.fromWireName(settingsStore.data.first()[mimoVoiceKey])

    suspend fun setDailyGoal(userId: Long, goal: Int) {
        settingsStore.edit { it[goalKey(userId)] = goal }
        mirrorLearnerSettings(userId) { it.copy(dailyGoal = goal) }
    }

    suspend fun setPracticeStyle(userId: Long, style: PracticeStyle) {
        settingsStore.edit { it[practiceStyleKey(userId)] = style.name }
        mirrorLearnerSettings(userId) { it.copy(practiceStyle = style.name) }
    }

    suspend fun setPhoneticHintEnabled(userId: Long, enabled: Boolean) {
        settingsStore.edit { it[phoneticHintEnabledKey(userId)] = enabled }
    }

    fun currentUnitId(userId: Long): Flow<String> =
        settingsStore.data.map { UnitCatalog.resolve(it[currentUnitKey(userId)]).id }

    suspend fun currentUnitIdNow(userId: Long): String =
        UnitCatalog.resolve(settingsStore.data.first()[currentUnitKey(userId)]).id

    suspend fun setCurrentUnitId(userId: Long, unitId: String) {
        val resolved = UnitCatalog.resolve(unitId).id
        // ponytail: current unit is DataStore-only; skip Room LearnerSettings / P2P LWW.
        settingsStore.edit { it[currentUnitKey(userId)] = resolved }
    }

    suspend fun setReminderEnabled(enabled: Boolean) {
        settingsStore.edit { it[reminderEnabledKey] = enabled }
    }

    suspend fun setReminderHour(hour: Int) {
        settingsStore.edit { it[reminderHourKey] = hour }
    }

    suspend fun setSettingsGuideWanted(wanted: Boolean) {
        settingsStore.edit { it[settingsGuideWantedKey] = wanted }
    }

    suspend fun setMimoVoice(voice: MimoVoice) {
        settingsStore.edit { it[mimoVoiceKey] = voice.wireName }
    }

    fun completedPassageIds(userId: Long): Flow<Set<String>> =
        settingsStore.data.map { prefs ->
            prefs[completedPassagesKey(userId)]
                ?.split(',')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.toSet()
                ?: emptySet()
        }

    suspend fun completedPassageIdsNow(userId: Long): Set<String> =
        completedPassageIds(userId).first()

    suspend fun markPassageCompleted(userId: Long, passageId: String) {
        if (passageId.isBlank()) return
        settingsStore.edit { prefs ->
            val key = completedPassagesKey(userId)
            val existing = prefs[key]
                ?.split(',')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.toMutableSet()
                ?: mutableSetOf()
            existing += passageId
            prefs[key] = existing.sorted().joinToString(",")
        }
    }

    /**
     * Builds the portable settings payload for backup snapshot v9+ (Task 2.1). See
     * [restoreSettingsSnapshot] (Task 2.2) for the reverse, full-replace direction.
     */
    suspend fun exportSettingsSnapshot(userIds: List<Long>): SettingsSnapshot {
        val preferences = settingsStore.data.first()
        return SettingsSnapshot(
            reminderEnabled = preferences[reminderEnabledKey] ?: false,
            reminderHour = preferences[reminderHourKey] ?: DEFAULT_HOUR,
            settingsGuideWanted = preferences[settingsGuideWantedKey] ?: true,
            users = userIds.map { userId -> exportUserSettings(preferences, userId) },
        )
    }

    /**
     * Full-replace restore for backup snapshot v9+ (Task 2.2). Wipes every DataStore key —
     * goals, practice style, quest claims/lineups, completed passages, reminder + guide prefs —
     * and rewrites exactly what [snapshot] contains, so stale local prefs never merge with a
     * restored backup (per docs P2 design).
     */
    suspend fun restoreSettingsSnapshot(snapshot: SettingsSnapshot) {
        settingsStore.edit { prefs ->
            prefs.clear()
            prefs[reminderEnabledKey] = snapshot.reminderEnabled
            prefs[reminderHourKey] = snapshot.reminderHour
            prefs[settingsGuideWantedKey] = snapshot.settingsGuideWanted
            snapshot.users.forEach { payload -> writeUserSettings(prefs, payload) }
        }
    }

    private fun writeUserSettings(prefs: MutablePreferences, payload: UserSettingsPayload) {
        prefs[goalKey(payload.userId)] = payload.dailyGoal
        prefs[practiceStyleKey(payload.userId)] = payload.practiceStyle
        prefs[phoneticHintEnabledKey(payload.userId)] = payload.phoneticHintEnabled
        payload.currentUnitId?.let { prefs[currentUnitKey(payload.userId)] = it }
        if (payload.completedPassageIds.isNotEmpty()) {
            prefs[completedPassagesKey(payload.userId)] = payload.completedPassageIds.sorted().joinToString(",")
        }
        payload.questLineupJson?.let { prefs[questLineupKey(payload.userId)] = it }
        payload.questHighWaterDay?.let { prefs[questHighWaterDayKey(payload.userId)] = it }
        payload.settlementOwners.forEach { (key, value) -> prefs[stringPreferencesKey(key)] = value }
    }

    private fun exportUserSettings(preferences: Preferences, userId: Long): UserSettingsPayload {
        val ownerMarker = "_owner_${userId}_"
        val settlementOwners = preferences.asMap()
            .filterKeys { it.name.startsWith(SETTLEMENT_KEY_PREFIX) && it.name.contains(ownerMarker) }
            .entries
            .associate { (key, value) -> key.name to value.toString() }
        return UserSettingsPayload(
            userId = userId,
            dailyGoal = preferences[goalKey(userId)] ?: DEFAULT_GOAL,
            practiceStyle = preferences.toPracticeStyle(userId).name,
            phoneticHintEnabled = preferences[phoneticHintEnabledKey(userId)] ?: false,
            currentUnitId = preferences[currentUnitKey(userId)],
            completedPassageIds = preferences[completedPassagesKey(userId)]
                ?.split(',')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.sorted()
                ?: emptyList(),
            questLineupJson = preferences[questLineupKey(userId)],
            questHighWaterDay = preferences[questHighWaterDayKey(userId)],
            settlementOwners = settlementOwners,
        )
    }

    /** Returns true and stamps today if the goal bonus has NOT yet been awarded today. */
    suspend fun tryClaimGoalBonus(userId: Long, todayEpochDay: Int = UserRepository.todayEpochDay()): Boolean {
        return claimGoalBonusForSession(userId, LEGACY_CLAIM_OWNER, todayEpochDay) ==
            RewardClaimOutcome.CLAIMED
    }

    /**
     * Atomically assigns a goal reward to [sessionKey]. A retry by that key returns [OWNED], so
     * Room can complete an interrupted XP credit without a second DataStore mutation.
     */
    suspend fun claimGoalBonusForSession(
        userId: Long,
        sessionKey: String,
        todayEpochDay: Int = UserRepository.todayEpochDay(),
    ): RewardClaimOutcome {
        if (sessionKey.isBlank()) return RewardClaimOutcome.UNAVAILABLE
        var outcome = RewardClaimOutcome.UNAVAILABLE
        settingsStore.edit { preferences ->
            val ownerKey = goalBonusOwnerKey(userId, todayEpochDay)
            val owner = preferences[ownerKey]
            outcome = when {
                owner != null -> {
                    if (owner == sessionKey) {
                        RewardClaimOutcome.OWNED
                    } else {
                        RewardClaimOutcome.OWNED_BY_OTHER
                    }
                }

                preferences[legacyGoalBonusDayKey(userId)] == todayEpochDay -> {
                    if (preferences[legacyGoalBonusOwnerKey(userId)] == sessionKey) {
                        RewardClaimOutcome.OWNED
                    } else {
                        RewardClaimOutcome.OWNED_BY_OTHER
                    }
                }

                else -> {
                    preferences[ownerKey] = sessionKey
                    RewardClaimOutcome.CLAIMED
                }
            }
        }
        return outcome
    }

    /** Bits for quest slots already claimed today; resets implicitly on a new day. */
    suspend fun questClaimMaskToday(
        userId: Long,
        todayEpochDay: Int = UserRepository.todayEpochDay(),
    ): Int {
        val preferences = settingsStore.data.first()
        val durableMask = (0 until QUEST_SLOT_COUNT).fold(0) { mask, slot ->
            if (preferences[questClaimOwnerKey(userId, todayEpochDay, slot)] != null) {
                mask or (1 shl slot)
            } else {
                mask
            }
        }
        val legacyMask = if (preferences[legacyQuestClaimDayKey(userId)] == todayEpochDay) {
            (preferences[legacyQuestClaimMaskKey(userId)] ?: 0) and QUEST_CLAIM_MASK
        } else 0
        return durableMask or legacyMask
    }

    /** Atomically claims [slot] once for the current user and day. */
    suspend fun tryClaimQuest(
        userId: Long,
        slot: Int,
        todayEpochDay: Int = UserRepository.todayEpochDay(),
    ): Boolean =
        claimQuestForSession(
            userId,
            slot,
            LEGACY_CLAIM_OWNER,
            todayEpochDay,
            allowHistoricalRecovery = false,
        ) ==
            RewardClaimOutcome.CLAIMED

    /** Same quest claim as [tryClaimQuest], but supports idempotent recovery by [sessionKey]. */
    suspend fun claimQuestForSession(
        userId: Long,
        slot: Int,
        sessionKey: String,
        todayEpochDay: Int = UserRepository.todayEpochDay(),
        allowHistoricalRecovery: Boolean = true,
    ): RewardClaimOutcome {
        if (slot !in 0 until QUEST_SLOT_COUNT || sessionKey.isBlank()) return RewardClaimOutcome.UNAVAILABLE
        val bit = 1 shl slot
        var outcome = RewardClaimOutcome.UNAVAILABLE
        settingsStore.edit { preferences ->
            if (!allowHistoricalRecovery && !preferences.acceptQuestDay(userId, todayEpochDay)) return@edit
            val ownerKey = questClaimOwnerKey(userId, todayEpochDay, slot)
            val owner = preferences[ownerKey]
            outcome = when {
                owner != null && owner == sessionKey -> RewardClaimOutcome.OWNED
                owner != null -> RewardClaimOutcome.OWNED_BY_OTHER
                preferences[legacyQuestClaimDayKey(userId)] == todayEpochDay &&
                    (preferences[legacyQuestClaimMaskKey(userId)] ?: 0) and bit != 0 -> {
                    if (preferences[legacyQuestClaimOwnerKey(userId, slot)] == sessionKey) {
                        RewardClaimOutcome.OWNED
                    } else {
                        RewardClaimOutcome.OWNED_BY_OTHER
                    }
                }

                else -> {
                    preferences[ownerKey] = sessionKey
                    RewardClaimOutcome.CLAIMED
                }
            }
        }
        return outcome
    }

    /** Atomically claims the all-quests combo once for the current user and day. */
    suspend fun tryClaimQuestCombo(
        userId: Long,
        todayEpochDay: Int = UserRepository.todayEpochDay(),
    ): Boolean =
        claimQuestComboForSession(
            userId,
            LEGACY_CLAIM_OWNER,
            todayEpochDay,
            allowHistoricalRecovery = false,
        ) ==
            RewardClaimOutcome.CLAIMED

    /** Same combo claim as [tryClaimQuestCombo], but supports idempotent recovery by [sessionKey]. */
    suspend fun claimQuestComboForSession(
        userId: Long,
        sessionKey: String,
        todayEpochDay: Int = UserRepository.todayEpochDay(),
        allowHistoricalRecovery: Boolean = true,
    ): RewardClaimOutcome {
        if (sessionKey.isBlank()) return RewardClaimOutcome.UNAVAILABLE
        var outcome = RewardClaimOutcome.UNAVAILABLE
        settingsStore.edit { preferences ->
            if (!allowHistoricalRecovery && !preferences.acceptQuestDay(userId, todayEpochDay)) return@edit
            val ownerKey = questComboOwnerKey(userId, todayEpochDay)
            val owner = preferences[ownerKey]
            outcome = when {
                owner != null && owner == sessionKey -> RewardClaimOutcome.OWNED
                owner != null -> RewardClaimOutcome.OWNED_BY_OTHER
                preferences[legacyQuestComboDayKey(userId)] == todayEpochDay -> {
                    if (preferences[legacyQuestComboOwnerKey(userId)] == sessionKey) {
                        RewardClaimOutcome.OWNED
                    } else {
                        RewardClaimOutcome.OWNED_BY_OTHER
                    }
                }

                else -> {
                    preferences[ownerKey] = sessionKey
                    RewardClaimOutcome.CLAIMED
                }
            }
        }
        return outcome
    }

    /** Returns one immutable lineup for [epochDay], creating it atomically when needed. */
    suspend fun getOrCreateQuestLineup(
        userId: Long,
        epochDay: Int,
        candidate: List<DailyQuest>,
    ): List<DailyQuest> {
        require(candidate.isValidQuestLineup()) { "Candidate quest lineup is invalid" }
        var resolved = DailyQuestLineup(epochDay = epochDay, quests = candidate)
        settingsStore.edit { preferences ->
            if (!preferences.acceptQuestDay(userId, epochDay)) return@edit
            val key = questLineupKey(userId)
            val cached = preferences[key]
                ?.let { raw -> runCatching { json.decodeFromString<DailyQuestLineup>(raw) }.getOrNull() }
                ?.takeIf { it.quests.isValidQuestLineup() }
            resolved = DailyQuestLineup.resolve(
                epochDay = epochDay,
                cached = cached,
                candidate = candidate,
            )
            if (resolved != cached) {
                preferences[key] = json.encodeToString(resolved)
            }
        }
        return resolved.quests
    }

    private fun MutablePreferences.acceptQuestDay(userId: Long, epochDay: Int): Boolean {
        val key = questHighWaterDayKey(userId)
        val highWater = this[key]
        if (highWater != null && epochDay < highWater) return false
        if (highWater == null || epochDay > highWater) this[key] = epochDay
        return true
    }

    private fun List<DailyQuest>.isValidQuestLineup(): Boolean =
        size == DailyQuestGenerator.COUNT &&
            map { it.slot }.sorted() == (0 until DailyQuestGenerator.COUNT).toList() &&
            map { it.type }.toSet().size == size &&
            all { it.target > 0 && it.xpReward >= 0 }

    private fun Preferences.toPracticeStyle(userId: Long): PracticeStyle {
        val raw = this[practiceStyleKey(userId)] ?: return PracticeStyle.MIXED
        return runCatching { PracticeStyle.valueOf(raw) }.getOrDefault(PracticeStyle.MIXED)
    }

    // ponytail: DataStore remains the UI source of truth for goals/style; Room gets a
    // LWW mirror for family sync. Upgrade path: read/write Room first and drop DataStore keys.
    private suspend fun mirrorLearnerSettings(
        userId: Long,
        transform: (LearnerSettingsEntity) -> LearnerSettingsEntity,
    ) {
        val dao = learnerSettingsDao ?: return
        val now = System.currentTimeMillis()
        val deviceId = runCatching { identityStore?.ensureDeviceId() }.getOrNull() ?: "local"
        val existing = dao.forUser(userId)
        val userSync = userDao?.byId(userId)?.syncId
        val base = existing ?: LearnerSettingsEntity(
            userId = userId,
            syncId = SyncIds.settingsForUser(userSync ?: userId.toString()),
        )
        dao.upsert(
            transform(base).copy(
                lamport = now,
                deviceId = deviceId,
                updatedAt = now,
            ),
        )
    }

    companion object {
        fun from(context: Context): SettingsManager = SettingsManager(context.settingsStore)

        fun from(
            context: Context,
            learnerSettingsDao: LearnerSettingsDao,
            userDao: UserDao,
            identityStore: DeviceIdentityStore,
        ): SettingsManager = SettingsManager(
            settingsStore = context.settingsStore,
            learnerSettingsDao = learnerSettingsDao,
            userDao = userDao,
            identityStore = identityStore,
        )

        const val DEFAULT_GOAL = 10
        const val DEFAULT_HOUR = 18
        val GOAL_OPTIONS = listOf(5, 10, 20)
        private const val QUEST_SLOT_COUNT = 3
        private val QUEST_CLAIM_MASK = (1 shl QUEST_SLOT_COUNT) - 1
        private const val LEGACY_CLAIM_OWNER = "legacy"
        private const val SETTLEMENT_KEY_PREFIX = "settlement_"
        private val json = Json { ignoreUnknownKeys = true }
    }
}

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
import com.vocablearn.data.repository.UserRepository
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

/** App/user settings not tied to the forgetting-curve DB — daily goal + reminder prefs. */
class SettingsManager(private val context: Context) {

    private val reminderEnabledKey = booleanPreferencesKey("reminder_enabled")
    private val reminderHourKey = intPreferencesKey("reminder_hour")
    private fun goalKey(userId: Long) = intPreferencesKey("goal_$userId")
    private fun goalBonusDayKey(userId: Long) = intPreferencesKey("goal_bonus_day_$userId")
    private fun practiceStyleKey(userId: Long) = stringPreferencesKey("practice_style_$userId")
    private fun questClaimDayKey(userId: Long) = intPreferencesKey("quest_claim_day_$userId")
    private fun questClaimMaskKey(userId: Long) = intPreferencesKey("quest_claim_mask_$userId")
    private fun questComboDayKey(userId: Long) = intPreferencesKey("quest_combo_day_$userId")
    private fun questLineupKey(userId: Long) = stringPreferencesKey("quest_lineup_$userId")
    private fun questHighWaterDayKey(userId: Long) = intPreferencesKey("quest_high_water_day_$userId")

    val reminderEnabled: Flow<Boolean> = context.settingsStore.data.map { it[reminderEnabledKey] ?: false }
    val reminderHour: Flow<Int> = context.settingsStore.data.map { it[reminderHourKey] ?: DEFAULT_HOUR }

    fun dailyGoal(userId: Long): Flow<Int> = context.settingsStore.data.map { it[goalKey(userId)] ?: DEFAULT_GOAL }
    fun practiceStyle(userId: Long): Flow<PracticeStyle> = context.settingsStore.data.map { it.toPracticeStyle(userId) }

    suspend fun dailyGoalNow(userId: Long): Int = context.settingsStore.data.first()[goalKey(userId)] ?: DEFAULT_GOAL
    suspend fun practiceStyleNow(userId: Long): PracticeStyle = context.settingsStore.data.first().toPracticeStyle(userId)

    suspend fun reminderEnabledNow(): Boolean = context.settingsStore.data.first()[reminderEnabledKey] ?: false

    suspend fun reminderHourNow(): Int = context.settingsStore.data.first()[reminderHourKey] ?: DEFAULT_HOUR

    suspend fun setDailyGoal(userId: Long, goal: Int) {
        context.settingsStore.edit { it[goalKey(userId)] = goal }
    }

    suspend fun setPracticeStyle(userId: Long, style: PracticeStyle) {
        context.settingsStore.edit { it[practiceStyleKey(userId)] = style.name }
    }

    suspend fun setReminderEnabled(enabled: Boolean) {
        context.settingsStore.edit { it[reminderEnabledKey] = enabled }
    }

    suspend fun setReminderHour(hour: Int) {
        context.settingsStore.edit { it[reminderHourKey] = hour }
    }

    /** Returns true and stamps today if the goal bonus has NOT yet been awarded today. */
    suspend fun tryClaimGoalBonus(userId: Long, todayEpochDay: Int = UserRepository.todayEpochDay()): Boolean {
        val already = context.settingsStore.data.first()[goalBonusDayKey(userId)] ?: -1
        if (already == todayEpochDay) return false
        context.settingsStore.edit { it[goalBonusDayKey(userId)] = todayEpochDay }
        return true
    }

    /** Bits for quest slots already claimed today; resets implicitly on a new day. */
    suspend fun questClaimMaskToday(
        userId: Long,
        todayEpochDay: Int = UserRepository.todayEpochDay(),
    ): Int {
        val preferences = context.settingsStore.data.first()
        return if (preferences[questClaimDayKey(userId)] == todayEpochDay) {
            (preferences[questClaimMaskKey(userId)] ?: 0) and QUEST_CLAIM_MASK
        } else {
            0
        }
    }

    /** Atomically claims [slot] once for the current user and day. */
    suspend fun tryClaimQuest(
        userId: Long,
        slot: Int,
        todayEpochDay: Int = UserRepository.todayEpochDay(),
    ): Boolean {
        if (slot !in 0 until QUEST_SLOT_COUNT) return false
        val bit = 1 shl slot
        var claimed = false
        context.settingsStore.edit { preferences ->
            if (!preferences.acceptQuestDay(userId, todayEpochDay)) return@edit
            val dayKey = questClaimDayKey(userId)
            val storedDay = preferences[dayKey]
            val mask = if (storedDay == todayEpochDay) {
                (preferences[questClaimMaskKey(userId)] ?: 0) and QUEST_CLAIM_MASK
            } else {
                0
            }
            if (mask and bit == 0) {
                preferences[dayKey] = todayEpochDay
                preferences[questClaimMaskKey(userId)] = mask or bit
                claimed = true
            }
        }
        return claimed
    }

    /** Atomically claims the all-quests combo once for the current user and day. */
    suspend fun tryClaimQuestCombo(
        userId: Long,
        todayEpochDay: Int = UserRepository.todayEpochDay(),
    ): Boolean {
        var claimed = false
        context.settingsStore.edit { preferences ->
            if (!preferences.acceptQuestDay(userId, todayEpochDay)) return@edit
            val key = questComboDayKey(userId)
            val storedDay = preferences[key]
            if (storedDay != todayEpochDay) {
                preferences[key] = todayEpochDay
                claimed = true
            }
        }
        return claimed
    }

    /** Returns one immutable lineup for [epochDay], creating it atomically when needed. */
    suspend fun getOrCreateQuestLineup(
        userId: Long,
        epochDay: Int,
        candidate: List<DailyQuest>,
    ): List<DailyQuest> {
        require(candidate.isValidQuestLineup()) { "Candidate quest lineup is invalid" }
        var resolved = DailyQuestLineup(epochDay = epochDay, quests = candidate)
        context.settingsStore.edit { preferences ->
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

    companion object {
        const val DEFAULT_GOAL = 10
        const val DEFAULT_HOUR = 18
        val GOAL_OPTIONS = listOf(5, 10, 20)
        private const val QUEST_SLOT_COUNT = 3
        private val QUEST_CLAIM_MASK = (1 shl QUEST_SLOT_COUNT) - 1
        private val json = Json { ignoreUnknownKeys = true }
    }
}

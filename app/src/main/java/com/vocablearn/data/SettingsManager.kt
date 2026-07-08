package com.vocablearn.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.vocablearn.data.repository.UserRepository
import com.vocablearn.domain.practice.PracticeStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** App/user settings not tied to the forgetting-curve DB — daily goal + reminder prefs. */
class SettingsManager(private val context: Context) {

    private val reminderEnabledKey = booleanPreferencesKey("reminder_enabled")
    private val reminderHourKey = intPreferencesKey("reminder_hour")
    private fun goalKey(userId: Long) = intPreferencesKey("goal_$userId")
    private fun goalBonusDayKey(userId: Long) = intPreferencesKey("goal_bonus_day_$userId")
    private fun practiceStyleKey(userId: Long) = stringPreferencesKey("practice_style_$userId")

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

    private fun Preferences.toPracticeStyle(userId: Long): PracticeStyle {
        val raw = this[practiceStyleKey(userId)] ?: return PracticeStyle.MIXED
        return runCatching { PracticeStyle.valueOf(raw) }.getOrDefault(PracticeStyle.MIXED)
    }

    companion object {
        const val DEFAULT_GOAL = 10
        const val DEFAULT_HOUR = 18
        val GOAL_OPTIONS = listOf(5, 10, 20)
    }
}

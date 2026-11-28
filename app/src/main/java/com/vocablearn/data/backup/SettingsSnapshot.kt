package com.vocablearn.data.backup

import com.vocablearn.data.SettingsManager
import com.vocablearn.domain.practice.PracticeStyle
import kotlinx.serialization.Serializable

/**
 * Portable per-user learning preferences included in backup snapshot v9+ — the DataStore keys
 * from `SettingsManager` that affect learning (goals, style, quests, passages, phonetic toggle,
 * current unit from v10).
 *
 * [settlementOwners] carries the per-day claim-ownership keys (goal bonus / quest slot / quest
 * combo) verbatim by their full DataStore key name so restore (Task 2.2) can write them back
 * without re-deriving the day/slot encoding — see the "settings receipts" ponytail in
 * docs/agents/status.md.
 */
@Serializable
data class UserSettingsPayload(
    val userId: Long,
    val dailyGoal: Int = SettingsManager.DEFAULT_GOAL,
    val practiceStyle: String = PracticeStyle.MIXED.name,
    val phoneticHintEnabled: Boolean = false,
    val currentUnitId: String? = null,
    val completedPassageIds: List<String> = emptyList(),
    val questLineupJson: String? = null,
    val questHighWaterDay: Int? = null,
    val settlementOwners: Map<String, String> = emptyMap(),
)

/** Device-global + per-user learning preferences for backup snapshot v9+. Empty = defaults. */
@Serializable
data class SettingsSnapshot(
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = SettingsManager.DEFAULT_HOUR,
    val settingsGuideWanted: Boolean = true,
    val currentUserId: Long? = null,
    val users: List<UserSettingsPayload> = emptyList(),
)

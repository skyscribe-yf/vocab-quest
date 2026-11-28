package com.vocablearn.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.vocablearn.data.backup.SettingsSnapshot
import com.vocablearn.data.backup.UserSettingsPayload
import com.vocablearn.data.tts.MimoVoice
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class SettingsManagerTest {

    @Test
    fun concurrentGoalClaimsAwardExactlyOnceAndResetOnANewDay() = runTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val directory = Files.createTempDirectory("settings-manager-test")
        val store = PreferenceDataStoreFactory.create(scope = scope) {
            directory.resolve("settings.preferences_pb").toFile()
        }
        val manager = SettingsManager(store)

        try {
            val start = CompletableDeferred<Unit>()
            val claims = coroutineScope {
                List(64) {
                    async(Dispatchers.Default) {
                        start.await()
                        manager.tryClaimGoalBonus(USER_ID, FIRST_DAY)
                    }
                }.also { start.complete(Unit) }.awaitAll()
            }

            assertEquals(1, claims.count { it })
            assertFalse(manager.tryClaimGoalBonus(USER_ID, FIRST_DAY))
            assertTrue(manager.tryClaimGoalBonus(USER_ID, FIRST_DAY + 1))
        } finally {
            scope.cancel()
            Files.deleteIfExists(directory.resolve("settings.preferences_pb"))
            Files.deleteIfExists(directory)
        }
    }

    @Test
    fun sessionOwnedGoalClaimCanBeRecoveredWithoutGivingItToAnotherSession() = runTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val directory = Files.createTempDirectory("settings-session-claim-test")
        val store = PreferenceDataStoreFactory.create(scope = scope) {
            directory.resolve("settings.preferences_pb").toFile()
        }
        val manager = SettingsManager(store)

        try {
            assertEquals(
                RewardClaimOutcome.CLAIMED,
                manager.claimGoalBonusForSession(USER_ID, "trail-a", FIRST_DAY),
            )
            assertEquals(
                RewardClaimOutcome.OWNED,
                manager.claimGoalBonusForSession(USER_ID, "trail-a", FIRST_DAY),
            )
            assertEquals(
                RewardClaimOutcome.OWNED_BY_OTHER,
                manager.claimGoalBonusForSession(USER_ID, "trail-b", FIRST_DAY),
            )
        } finally {
            scope.cancel()
            Files.deleteIfExists(directory.resolve("settings.preferences_pb"))
            Files.deleteIfExists(directory)
        }
    }

    @Test
    fun sessionOwnedClaimsRemainRecoverableAfterLaterDaysHaveClaims() = runTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val directory = Files.createTempDirectory("settings-historical-claim-test")
        val store = PreferenceDataStoreFactory.create(scope = scope) {
            directory.resolve("settings.preferences_pb").toFile()
        }
        val manager = SettingsManager(store)

        try {
            assertEquals(
                RewardClaimOutcome.CLAIMED,
                manager.claimGoalBonusForSession(USER_ID, "trail-a", FIRST_DAY),
            )
            assertEquals(
                RewardClaimOutcome.CLAIMED,
                manager.claimGoalBonusForSession(USER_ID, "trail-b", FIRST_DAY + 1),
            )
            assertEquals(
                RewardClaimOutcome.OWNED,
                manager.claimGoalBonusForSession(USER_ID, "trail-a", FIRST_DAY),
            )
            assertEquals(
                RewardClaimOutcome.CLAIMED,
                manager.claimQuestForSession(USER_ID, 0, "trail-a", FIRST_DAY),
            )
            assertEquals(
                RewardClaimOutcome.CLAIMED,
                manager.claimQuestForSession(USER_ID, 0, "trail-b", FIRST_DAY + 1),
            )
            assertEquals(
                RewardClaimOutcome.OWNED,
                manager.claimQuestForSession(USER_ID, 0, "trail-a", FIRST_DAY),
            )
        } finally {
            scope.cancel()
            Files.deleteIfExists(directory.resolve("settings.preferences_pb"))
            Files.deleteIfExists(directory)
        }
    }

    @Test
    fun settingsGuideWantedDefaultsTrueAndCanBeReenabled() = runTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val directory = Files.createTempDirectory("settings-guide-test")
        val store = PreferenceDataStoreFactory.create(scope = scope) {
            directory.resolve("settings.preferences_pb").toFile()
        }
        val manager = SettingsManager(store)

        try {
            assertTrue(manager.settingsGuideWanted.first())
            manager.setSettingsGuideWanted(false)
            assertFalse(manager.settingsGuideWanted.first())
            manager.setSettingsGuideWanted(true)
            assertTrue(manager.settingsGuideWanted.first())
        } finally {
            scope.cancel()
            Files.deleteIfExists(directory.resolve("settings.preferences_pb"))
            Files.deleteIfExists(directory)
        }
    }

    @Test
    fun mimoVoiceDefaultsAndPersistsAsDeviceLevelPreference() = runTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val directory = Files.createTempDirectory("settings-mimo-voice-test")
        val store = PreferenceDataStoreFactory.create(scope = scope) {
            directory.resolve("settings.preferences_pb").toFile()
        }
        val manager = SettingsManager(store)

        try {
            assertEquals(MimoVoice.DEFAULT, manager.mimoVoice.first())
            manager.setMimoVoice(MimoVoice.MIA)
            assertEquals(MimoVoice.MIA, manager.mimoVoiceNow())
            assertEquals(MimoVoice.MIA, manager.mimoVoice.first())
        } finally {
            scope.cancel()
            Files.deleteIfExists(directory.resolve("settings.preferences_pb"))
            Files.deleteIfExists(directory)
        }
    }

    @Test
    fun phoneticHintDefaultsOffAndCanBeEnabledPerUser() = runTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val directory = Files.createTempDirectory("settings-phonetic-hint-test")
        val store = PreferenceDataStoreFactory.create(scope = scope) {
            directory.resolve("settings.preferences_pb").toFile()
        }
        val manager = SettingsManager(store)

        try {
            assertFalse(manager.phoneticHintEnabled(USER_ID).first())
            assertFalse(manager.phoneticHintEnabledNow(USER_ID))

            manager.setPhoneticHintEnabled(USER_ID, true)
            assertTrue(manager.phoneticHintEnabled(USER_ID).first())
            assertTrue(manager.phoneticHintEnabledNow(USER_ID))

            // Another user's setting stays independent (default off).
            assertFalse(manager.phoneticHintEnabledNow(USER_ID + 1))

            manager.setPhoneticHintEnabled(USER_ID, false)
            assertFalse(manager.phoneticHintEnabled(USER_ID).first())
        } finally {
            scope.cancel()
            Files.deleteIfExists(directory.resolve("settings.preferences_pb"))
            Files.deleteIfExists(directory)
        }
    }

    @Test
    fun currentUnitDefaultsToG7s1StarterAndIsPerUser() = runTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val directory = Files.createTempDirectory("settings-current-unit-test")
        val store = PreferenceDataStoreFactory.create(scope = scope) {
            directory.resolve("settings.preferences_pb").toFile()
        }
        val manager = SettingsManager(store)

        try {
            assertEquals("g7s1_starter1", manager.currentUnitIdNow(USER_ID))
            assertEquals("g7s1_starter1", manager.currentUnitId(USER_ID).first())

            manager.setCurrentUnitId(USER_ID, "g7s2_u3")
            assertEquals("g7s2_u3", manager.currentUnitIdNow(USER_ID))
            assertEquals("g7s1_starter1", manager.currentUnitIdNow(USER_ID + 1))

            manager.setCurrentUnitId(USER_ID, "not-a-unit")
            assertEquals("g7s1_starter1", manager.currentUnitIdNow(USER_ID))
        } finally {
            scope.cancel()
            Files.deleteIfExists(directory.resolve("settings.preferences_pb"))
            Files.deleteIfExists(directory)
        }
    }

    @Test
    fun exportsKnownSettingsKeysForBackupSnapshotV9() = runTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val directory = Files.createTempDirectory("settings-export-test")
        val store = PreferenceDataStoreFactory.create(scope = scope) {
            directory.resolve("settings.preferences_pb").toFile()
        }
        val manager = SettingsManager(store)

        try {
            manager.setDailyGoal(USER_ID, 20)
            manager.setPracticeStyle(USER_ID, com.vocablearn.domain.practice.PracticeStyle.TYPED)
            manager.setPhoneticHintEnabled(USER_ID, true)
            manager.setCurrentUnitId(USER_ID, "g8s1_u2")
            manager.markPassageCompleted(USER_ID, "passage-1")
            manager.setReminderEnabled(true)
            manager.setReminderHour(20)
            manager.setSettingsGuideWanted(false)
            manager.claimGoalBonusForSession(USER_ID, "trail-a", FIRST_DAY)
            manager.claimQuestForSession(USER_ID, 0, "trail-a", FIRST_DAY)
            // Another user's data must not leak into this user's export.
            manager.setDailyGoal(USER_ID + 1, 5)

            val snapshot = manager.exportSettingsSnapshot(listOf(USER_ID))

            assertTrue(snapshot.reminderEnabled)
            assertEquals(20, snapshot.reminderHour)
            assertFalse(snapshot.settingsGuideWanted)
            assertEquals(1, snapshot.users.size)
            val payload = snapshot.users.single()
            assertEquals(USER_ID, payload.userId)
            assertEquals(20, payload.dailyGoal)
            assertEquals("TYPED", payload.practiceStyle)
            assertTrue(payload.phoneticHintEnabled)
            assertEquals("g8s1_u2", payload.currentUnitId)
            assertEquals(setOf("passage-1"), payload.completedPassageIds.toSet())
            assertTrue(payload.settlementOwners.keys.any { it.startsWith("settlement_goal_owner_${USER_ID}_") })
            assertTrue(payload.settlementOwners.keys.any { it.startsWith("settlement_quest_owner_${USER_ID}_") })
            assertTrue(payload.settlementOwners.keys.all { it.contains("_owner_${USER_ID}_") })
        } finally {
            scope.cancel()
            Files.deleteIfExists(directory.resolve("settings.preferences_pb"))
            Files.deleteIfExists(directory)
        }
    }

    @Test
    fun restoreSettingsSnapshotFullyReplacesDataStoreKeysForBackupV9() = runTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val directory = Files.createTempDirectory("settings-restore-test")
        val store = PreferenceDataStoreFactory.create(scope = scope) {
            directory.resolve("settings.preferences_pb").toFile()
        }
        val manager = SettingsManager(store)

        try {
            // Stale local prefs from before the restore: a different goal/style/phonetic value
            // for the restored user, plus data for a second user absent from the snapshot.
            manager.setDailyGoal(USER_ID, 5)
            manager.setPracticeStyle(USER_ID, com.vocablearn.domain.practice.PracticeStyle.MIXED)
            manager.setPhoneticHintEnabled(USER_ID, false)
            manager.setDailyGoal(USER_ID + 1, 99)
            manager.setReminderEnabled(false)

            val snapshot = SettingsSnapshot(
                reminderEnabled = true,
                reminderHour = 21,
                settingsGuideWanted = false,
                users = listOf(
                    UserSettingsPayload(
                        userId = USER_ID,
                        dailyGoal = 20,
                        practiceStyle = "TYPED",
                        phoneticHintEnabled = true,
                        currentUnitId = "g7s2_u1",
                        completedPassageIds = listOf("passage-2", "passage-1"),
                        questLineupJson = """{"epochDay":1,"quests":[]}""",
                        questHighWaterDay = 5,
                        settlementOwners = mapOf(
                            "settlement_goal_owner_${USER_ID}_5" to "trail-a",
                        ),
                    ),
                ),
            )

            manager.restoreSettingsSnapshot(snapshot)

            assertTrue(manager.reminderEnabledNow())
            assertEquals(21, manager.reminderHourNow())
            assertFalse(manager.settingsGuideWanted.first())
            assertEquals(20, manager.dailyGoalNow(USER_ID))
            assertEquals(
                com.vocablearn.domain.practice.PracticeStyle.TYPED,
                manager.practiceStyleNow(USER_ID),
            )
            assertTrue(manager.phoneticHintEnabledNow(USER_ID))
            assertEquals("g7s2_u1", manager.currentUnitIdNow(USER_ID))
            assertEquals(setOf("passage-1", "passage-2"), manager.completedPassageIdsNow(USER_ID))
            // Stale second-user pref outside the snapshot must not survive the full replace.
            assertEquals(SettingsManager.DEFAULT_GOAL, manager.dailyGoalNow(USER_ID + 1))
        } finally {
            scope.cancel()
            Files.deleteIfExists(directory.resolve("settings.preferences_pb"))
            Files.deleteIfExists(directory)
        }
    }

    private companion object {
        const val USER_ID = 77L
        const val FIRST_DAY = 20_000
    }
}

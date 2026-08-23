package com.vocablearn.data.backup

import com.vocablearn.data.local.ActiveTrailEntity
import com.vocablearn.data.local.DeckEntity
import com.vocablearn.data.local.RewardBoostInventoryEntity
import com.vocablearn.data.local.RewardStarBalanceEntity
import com.vocablearn.data.local.UserEntity
import com.vocablearn.data.local.UserThemePrefsEntity
import com.vocablearn.data.local.WordEntity
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupSnapshotTest {

    @Test
    fun versionOneSnapshotDecodesWithEmptyTrailState() {
        val legacyJson =
            """{"version":1,"exportedAt":10,"users":[],"decks":[],"words":[],"progress":[],"reviewLogs":[],"achievements":[]}"""

        val restored = Json.decodeFromString<BackupRepository.Snapshot>(legacyJson)

        assertEquals(1, restored.version)
        assertTrue(restored.islandProgress.isEmpty())
        assertTrue(restored.activeTrails.isEmpty())
        assertTrue(restored.activeTrailSteps.isEmpty())
        assertTrue(restored.completionReceipts.isEmpty())
        assertEquals(
            10,
            BackupRepository.Snapshot(
                exportedAt = 10L,
                users = emptyList(),
                decks = emptyList(),
                words = emptyList(),
                progress = emptyList(),
                reviewLogs = emptyList(),
                achievements = emptyList(),
            ).version,
        )
    }

    @Test
    fun versionFiveSnapshotDecodesWithEmptyRewardState() {
        val v5Json =
            """{"version":5,"exportedAt":10,"users":[],"decks":[],"words":[],"progress":[],"reviewLogs":[],"achievements":[]}"""

        val restored = Json.decodeFromString<BackupRepository.Snapshot>(v5Json)

        assertEquals(5, restored.version)
        assertTrue(restored.rewardStarBalances.isEmpty())
        assertTrue(restored.rewardStarLedger.isEmpty())
        assertTrue(restored.rewardBoostInventory.isEmpty())
        assertTrue(restored.rewardOwnedFlair.isEmpty())
        assertTrue(restored.rewardEquippedFlair.isEmpty())
        assertTrue(restored.rewardChestClaims.isEmpty())
        assertEquals(
            10,
            BackupRepository.Snapshot(
                exportedAt = 10L,
                users = emptyList(),
                decks = emptyList(),
                words = emptyList(),
                progress = emptyList(),
                reviewLogs = emptyList(),
                achievements = emptyList(),
            ).version,
        )
    }

    @Test
    fun versionSixSnapshotRoundTripsStarBalanceAndBoostInventory() {
        val snapshot = BackupRepository.Snapshot(
            version = 6,
            exportedAt = 10L,
            users = listOf(UserEntity(id = 7L, name = "Learner", avatarSeed = "seed")),
            decks = emptyList(),
            words = emptyList(),
            progress = emptyList(),
            reviewLogs = emptyList(),
            achievements = emptyList(),
            rewardStarBalances = listOf(RewardStarBalanceEntity(userId = 7L, balance = 40)),
            rewardBoostInventory = listOf(
                RewardBoostInventoryEntity(userId = 7L, boostType = "XP_BOOST", count = 2),
            ),
        )

        val encoded = Json.encodeToString(BackupRepository.Snapshot.serializer(), snapshot)
        val decoded = Json.decodeFromString<BackupRepository.Snapshot>(encoded)

        assertEquals(6, decoded.version)
        assertEquals(40, decoded.rewardStarBalances.single().balance)
        assertEquals(2, decoded.rewardBoostInventory.single().count)
    }

    @Test
    fun versionTwoSnapshotDecodesWithEmptyCompletionReceipts() {
        val v2Json =
            """{"version":2,"exportedAt":10,"users":[],"decks":[],"words":[],"progress":[],"reviewLogs":[],"achievements":[],"islandProgress":[],"activeTrails":[],"activeTrailSteps":[]}"""

        val restored = Json.decodeFromString<BackupRepository.Snapshot>(v2Json)

        assertEquals(2, restored.version)
        assertTrue(restored.completionReceipts.isEmpty())
    }

    @Test
    fun legacyBlankTrailKeyIsNormalizedOnlyForVersionTwo() {
        val v2 = trailSnapshot(version = 2)
        val v3 = trailSnapshot(version = 3)

        assertEquals(
            "legacy:7:definition_dock:100",
            normalizeSnapshotForRestore(v2).activeTrails.single().sessionKey,
        )
        assertEquals(
            "",
            normalizeSnapshotForRestore(v3).activeTrails.single().sessionKey,
        )
    }

    @Test
    fun versionFiveSnapshotWithCraftedRewardListsRestoresWithZeroBalance() {
        val snapshot = BackupRepository.Snapshot(
            version = 5,
            exportedAt = 10L,
            users = listOf(UserEntity(id = 7L, name = "Learner", avatarSeed = "seed")),
            decks = emptyList(),
            words = emptyList(),
            progress = emptyList(),
            reviewLogs = emptyList(),
            achievements = emptyList(),
            rewardStarBalances = listOf(RewardStarBalanceEntity(userId = 7L, balance = 999)),
            rewardBoostInventory = listOf(
                RewardBoostInventoryEntity(userId = 7L, boostType = "XP_BOOST", count = 99),
            ),
        )

        val normalized = normalizeSnapshotForRestore(snapshot)

        assertTrue(normalized.rewardStarBalances.isEmpty())
        assertTrue(normalized.rewardStarLedger.isEmpty())
        assertTrue(normalized.rewardBoostInventory.isEmpty())
        assertTrue(normalized.rewardOwnedFlair.isEmpty())
        assertTrue(normalized.rewardEquippedFlair.isEmpty())
        assertTrue(normalized.rewardChestClaims.isEmpty())
    }

    @Test
    fun versionSixThemePrefsAreClearedByNormalization() {
        val snapshot = BackupRepository.Snapshot(
            version = 6,
            exportedAt = 10L,
            users = listOf(UserEntity(id = 7L, name = "Learner", avatarSeed = "seed")),
            decks = emptyList(),
            words = emptyList(),
            progress = emptyList(),
            reviewLogs = emptyList(),
            achievements = emptyList(),
            userThemePrefs = listOf(
                UserThemePrefsEntity(userId = 7L, themeKey = "ember"),
            ),
        )

        val normalized = normalizeSnapshotForRestore(snapshot)

        assertTrue(normalized.userThemePrefs.isEmpty())
    }

    @Test
    fun versionSevenThemePrefsClampLockedKeys() {
        val snapshot = BackupRepository.Snapshot(
            version = 7,
            exportedAt = 10L,
            users = listOf(UserEntity(id = 7L, name = "Learner", avatarSeed = "seed")),
            decks = emptyList(),
            words = emptyList(),
            progress = emptyList(),
            reviewLogs = emptyList(),
            achievements = emptyList(),
            islandProgress = emptyList(),
            userThemePrefs = listOf(
                UserThemePrefsEntity(userId = 7L, themeKey = "ember"),
            ),
        )

        val normalized = normalizeSnapshotForRestore(snapshot)

        assertEquals("sunrise", normalized.userThemePrefs.single().themeKey)
    }

    @Test
    fun versionSixRewardListsAreUntouchedByNormalization() {
        val snapshot = BackupRepository.Snapshot(
            version = 6,
            exportedAt = 10L,
            users = listOf(UserEntity(id = 7L, name = "Learner", avatarSeed = "seed")),
            decks = emptyList(),
            words = emptyList(),
            progress = emptyList(),
            reviewLogs = emptyList(),
            achievements = emptyList(),
            rewardStarBalances = listOf(RewardStarBalanceEntity(userId = 7L, balance = 40)),
        )

        val normalized = normalizeSnapshotForRestore(snapshot)

        assertEquals(40, normalized.rewardStarBalances.single().balance)
    }

    @Test
    fun versionFourOwnershipFieldsAreNormalizedToShared() {
        val snapshot = BackupRepository.Snapshot(
            version = 4,
            exportedAt = 10L,
            users = listOf(UserEntity(id = 7L, name = "Learner", avatarSeed = "seed")),
            decks = listOf(DeckEntity(id = 8L, name = "Legacy", ownerUserId = 7L)),
            words = listOf(
                WordEntity(
                    id = 9L,
                    text = "legacy",
                    definition = "Shared after migration",
                    deckId = 8L,
                    ownerUserId = 7L,
                ),
            ),
            progress = emptyList(),
            reviewLogs = emptyList(),
            achievements = emptyList(),
        )

        val normalized = normalizeSnapshotForRestore(snapshot)

        assertEquals(null, normalized.decks.single().ownerUserId)
        assertEquals(null, normalized.words.single().ownerUserId)
    }

    @Test
    fun versionEightSnapshotDecodesWithDefaultSettings() {
        val v8Json =
            """{"version":8,"exportedAt":10,"users":[],"decks":[],"words":[],"progress":[],"reviewLogs":[],"achievements":[]}"""

        val restored = Json.decodeFromString<BackupRepository.Snapshot>(v8Json)

        assertEquals(8, restored.version)
        assertEquals(SettingsSnapshot(), restored.settings)
    }

    @Test
    fun versionNineSnapshotRoundTripsSettingsPayload() {
        val snapshot = BackupRepository.Snapshot(
            version = 9,
            exportedAt = 10L,
            users = listOf(UserEntity(id = 7L, name = "Learner", avatarSeed = "seed")),
            decks = emptyList(),
            words = emptyList(),
            progress = emptyList(),
            reviewLogs = emptyList(),
            achievements = emptyList(),
            settings = SettingsSnapshot(
                reminderEnabled = true,
                reminderHour = 20,
                settingsGuideWanted = false,
                currentUserId = 7L,
                users = listOf(
                    UserSettingsPayload(
                        userId = 7L,
                        dailyGoal = 20,
                        practiceStyle = "TYPED",
                        phoneticHintEnabled = true,
                        completedPassageIds = listOf("passage-1"),
                        questHighWaterDay = 20_015,
                        settlementOwners = mapOf("settlement_goal_owner_7_20015" to "trail-a"),
                    ),
                ),
            ),
        )

        val encoded = Json.encodeToString(BackupRepository.Snapshot.serializer(), snapshot)
        val decoded = Json.decodeFromString<BackupRepository.Snapshot>(encoded)

        assertEquals(9, decoded.version)
        assertEquals(snapshot.settings, decoded.settings)
    }

    @Test
    fun versionEightSnapshotWithCraftedSettingsNormalizesToDefault() {
        val snapshot = BackupRepository.Snapshot(
            version = 8,
            exportedAt = 10L,
            users = listOf(UserEntity(id = 7L, name = "Learner", avatarSeed = "seed")),
            decks = emptyList(),
            words = emptyList(),
            progress = emptyList(),
            reviewLogs = emptyList(),
            achievements = emptyList(),
            settings = SettingsSnapshot(
                users = listOf(UserSettingsPayload(userId = 7L, dailyGoal = 999)),
            ),
        )

        val normalized = normalizeSnapshotForRestore(snapshot)

        assertEquals(SettingsSnapshot(), normalized.settings)
    }

    @Test
    fun versionNineSettingsAreUntouchedByNormalization() {
        val settings = SettingsSnapshot(
            users = listOf(UserSettingsPayload(userId = 7L, dailyGoal = 15)),
        )
        val snapshot = BackupRepository.Snapshot(
            version = 9,
            exportedAt = 10L,
            users = listOf(UserEntity(id = 7L, name = "Learner", avatarSeed = "seed")),
            decks = emptyList(),
            words = emptyList(),
            progress = emptyList(),
            reviewLogs = emptyList(),
            achievements = emptyList(),
            settings = settings,
        )

        val normalized = normalizeSnapshotForRestore(snapshot)

        assertEquals(settings, normalized.settings)
    }

    @Test
    fun versionNineCraftedCurrentUnitIsCleared() {
        val snapshot = BackupRepository.Snapshot(
            version = 9,
            exportedAt = 10L,
            users = listOf(UserEntity(id = 7L, name = "Learner", avatarSeed = "seed")),
            decks = emptyList(),
            words = emptyList(),
            progress = emptyList(),
            reviewLogs = emptyList(),
            achievements = emptyList(),
            settings = SettingsSnapshot(
                users = listOf(
                    UserSettingsPayload(userId = 7L, dailyGoal = 15, currentUnitId = "g8s1_u1"),
                ),
            ),
        )

        val normalized = normalizeSnapshotForRestore(snapshot)

        assertEquals(null, normalized.settings.users.single().currentUnitId)
    }

    @Test
    fun versionTenKeepsCurrentUnitId() {
        val settings = SettingsSnapshot(
            users = listOf(
                UserSettingsPayload(userId = 7L, dailyGoal = 15, currentUnitId = "g8s1_u1"),
            ),
        )
        val snapshot = BackupRepository.Snapshot(
            version = 10,
            exportedAt = 10L,
            users = listOf(UserEntity(id = 7L, name = "Learner", avatarSeed = "seed")),
            decks = emptyList(),
            words = emptyList(),
            progress = emptyList(),
            reviewLogs = emptyList(),
            achievements = emptyList(),
            settings = settings,
        )

        val normalized = normalizeSnapshotForRestore(snapshot)

        assertEquals(settings, normalized.settings)
    }

    private fun trailSnapshot(version: Int) = BackupRepository.Snapshot(
        version = version,
        exportedAt = 10L,
        users = listOf(UserEntity(id = 7L, name = "Learner", avatarSeed = "seed")),
        decks = emptyList(),
        words = emptyList(),
        progress = emptyList(),
        reviewLogs = emptyList(),
        achievements = emptyList(),
        activeTrails = listOf(
            ActiveTrailEntity(
                userId = 7L,
                islandId = "definition_dock",
                phase = "QUESTION",
                createdAt = 100L,
                updatedAt = 100L,
                sessionKey = "",
            ),
        ),
    )
}

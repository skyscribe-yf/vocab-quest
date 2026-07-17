package com.vocablearn.data.backup

import com.vocablearn.data.local.ActiveTrailEntity
import com.vocablearn.data.local.DeckEntity
import com.vocablearn.data.local.UserEntity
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
        assertTrue(restored.adventureProgress.isEmpty())
        assertEquals(
            6,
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

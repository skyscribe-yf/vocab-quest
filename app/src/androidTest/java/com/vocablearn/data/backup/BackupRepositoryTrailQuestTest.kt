package com.vocablearn.data.backup

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vocablearn.data.SessionManager
import com.vocablearn.data.SettingsManager
import com.vocablearn.data.local.ActiveTrailEntity
import com.vocablearn.data.local.ActiveTrailStepEntity
import com.vocablearn.data.local.DeckEntity
import com.vocablearn.data.local.RewardBoostInventoryEntity
import com.vocablearn.data.local.RewardChestClaimEntity
import com.vocablearn.data.local.RewardEquippedFlairEntity
import com.vocablearn.data.local.RewardOwnedFlairEntity
import com.vocablearn.data.local.RewardStarBalanceEntity
import com.vocablearn.data.local.RewardStarLedgerEntity
import com.vocablearn.data.local.SessionCompletionReceiptEntity
import com.vocablearn.data.local.UserEntity
import com.vocablearn.data.local.VocabDatabase
import com.vocablearn.data.local.WordEntity
import com.vocablearn.domain.practice.InputKind
import com.vocablearn.domain.practice.PracticeMode
import com.vocablearn.domain.practice.PracticeQuestion
import com.vocablearn.domain.practice.PracticeStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.nio.file.Files
import java.nio.file.Path

@RunWith(AndroidJUnit4::class)
class BackupRepositoryTrailQuestTest {

    private lateinit var database: VocabDatabase
    private lateinit var backupRepository: BackupRepository
    private lateinit var settingsManager: SettingsManager
    private lateinit var sessionManager: SessionManager
    private lateinit var settingsScope: CoroutineScope
    private lateinit var settingsDir: Path

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            VocabDatabase::class.java,
        ).build()
        settingsScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        settingsDir = Files.createTempDirectory("backup-repository-settings-test")
        settingsManager = SettingsManager(
            PreferenceDataStoreFactory.create(scope = settingsScope) {
                settingsDir.resolve("settings.preferences_pb").toFile()
            },
        )
        sessionManager = SessionManager(ApplicationProvider.getApplicationContext())
        backupRepository = BackupRepository(
            userDao = database.userDao(),
            deckDao = database.deckDao(),
            wordDao = database.wordDao(),
            progressDao = database.progressDao(),
            reviewLogDao = database.reviewLogDao(),
            achievementDao = database.achievementDao(),
            trailDao = database.trailDao(),
            rewardDao = database.rewardDao(),
            themeDao = database.themeDao(),
            backupDao = database.backupDao(),
            database = database,
            learnerEventDao = database.learnerEventDao(),
            learnerSettingsDao = database.learnerSettingsDao(),
            syncTombstoneDao = database.syncTombstoneDao(),
            raceSummaryDao = database.raceSummaryDao(),
            settingsManager = settingsManager,
            sessionManager = sessionManager,
        )
    }

    @After
    fun tearDown() {
        runBlocking {
            sessionManager.clear()
            database.close()
            settingsScope.cancel()
            Files.deleteIfExists(settingsDir.resolve("settings.preferences_pb"))
            Files.deleteIfExists(settingsDir)
        }
    }

    @Test
    fun v3RoundTripKeepsReceiptIslandProgressAndOrderedFrozenTrailSteps() = runBlocking {
        val userId = database.userDao().insert(UserEntity(name = "Learner", avatarSeed = "learner"))
        val wordId = database.wordDao().insert(WordEntity(text = "orbit", definition = "A path"))
        val question = PracticeQuestion(
            mode = PracticeMode.MULTIPLE_CHOICE,
            wordId = wordId,
            inputKind = InputKind.CHOICE,
            instruction = "Choose the meaning",
            promptText = "orbit",
            answer = "A path",
            options = listOf("A path", "A sound"),
        )
        val steps = (0 until 5).map { position ->
            ActiveTrailStepEntity(
                userId = userId,
                position = position,
                wordId = wordId,
                questionJson = Json.encodeToString(question.copy(subPrompt = "step $position")),
            )
        }
        database.trailDao().incrementIslandProgress(userId, "definition_dock", 3)
        database.trailDao().insertTrail(
            ActiveTrailEntity(
                userId = userId,
                islandId = "definition_dock",
                phase = "QUESTION",
                createdAt = 10L,
                updatedAt = 11L,
                sessionKey = "trail-session",
            ),
            steps,
        )
        database.sessionCompletionReceiptDao().insert(
            SessionCompletionReceiptEntity(
                userId = userId,
                sessionKey = "settled-before-delete",
                roomBonusXp = 25L,
            ),
        )

        val databaseSnapshot = database.backupDao().exportSnapshot()
        assertEquals(1, databaseSnapshot.islandProgress.size)
        assertEquals(1, databaseSnapshot.activeTrails.size)
        assertEquals(steps, databaseSnapshot.activeTrailSteps)
        assertEquals(1, databaseSnapshot.completionReceipts.size)

        val exported = backupRepository.export()
        database.trailDao().abandonTrail(userId)
        database.trailDao().deleteAllIslandProgress()
        backupRepository.restore(exported)

        assertEquals(3, database.trailDao().totalStars(userId))
        val restored = requireNotNull(database.trailDao().activeTrail(userId))
        assertEquals("definition_dock", restored.session.islandId)
        assertEquals((0 until 5).toList(), restored.steps.map { it.position })
        assertEquals(steps.map { it.questionJson }, restored.steps.map { it.questionJson })
        assertEquals(
            25L,
            requireNotNull(
                database.sessionCompletionReceiptDao().get(userId, "settled-before-delete"),
            ).roomBonusXp,
        )

        val restoredSnapshot = database.backupDao().exportSnapshot()
        val legacyV2 = BackupRepository.Snapshot(
            version = 2,
            exportedAt = 12L,
            users = restoredSnapshot.users,
            decks = restoredSnapshot.decks,
            words = restoredSnapshot.words,
            progress = restoredSnapshot.progress,
            reviewLogs = restoredSnapshot.reviewLogs,
            achievements = restoredSnapshot.achievements,
            islandProgress = restoredSnapshot.islandProgress,
            activeTrails = restoredSnapshot.activeTrails.map { it.copy(sessionKey = "") },
            activeTrailSteps = restoredSnapshot.activeTrailSteps,
        )
        backupRepository.restore(Json.encodeToString(legacyV2))

        val migratedLegacyTrail = requireNotNull(database.trailDao().activeTrail(userId)).session
        assertEquals(
            "legacy:$userId:definition_dock:10",
            migratedLegacyTrail.sessionKey,
        )
    }

    @Test
    fun v5RoundTripKeepsLearnerOwnedDeckAndWord() = runBlocking {
        val userId = database.userDao().insert(
            UserEntity(name = "Learner", avatarSeed = "learner"),
        )
        val deckId = database.deckDao().insert(
            DeckEntity(name = "My Scans", ownerUserId = userId),
        )
        val wordId = database.wordDao().insert(
            WordEntity(
                text = "comet",
                definition = "An icy space object",
                deckId = deckId,
                source = "scan",
                ownerUserId = userId,
            ),
        )

        val exported = backupRepository.export()
        database.userDao().delete(userId)
        backupRepository.restore(exported)

        assertEquals(userId, database.deckDao().byId(deckId)?.ownerUserId)
        assertEquals(userId, database.wordDao().byId(wordId)?.ownerUserId)
    }

    @Test
    fun v6RoundTripKeepsStarBalanceAndRewardState() = runBlocking {
        val userId = database.userDao().insert(
            UserEntity(name = "Learner", avatarSeed = "learner"),
        )
        database.rewardDao().upsertBalance(RewardStarBalanceEntity(userId = userId, balance = 65))
        database.rewardDao().insertLedger(
            RewardStarLedgerEntity(
                userId = userId,
                delta = 65,
                source = "REVIEW_CORRECT",
                receiptKey = "review:1",
            ),
        )
        database.rewardDao().upsertBoostInventory(
            RewardBoostInventoryEntity(userId = userId, boostType = "HINT_TOKEN", count = 3),
        )
        database.rewardDao().insertOwnedFlair(
            RewardOwnedFlairEntity(userId = userId, flairKey = "frame_gold", kind = "frame"),
        )
        database.rewardDao().upsertEquippedFlair(
            RewardEquippedFlairEntity(userId = userId, frameKey = "frame_gold"),
        )
        database.rewardDao().insertClaim(
            RewardChestClaimEntity(userId = userId, claimKey = "daily:2026-07-20"),
        )

        val exported = backupRepository.export()
        database.userDao().delete(userId)
        backupRepository.restore(exported)

        assertEquals(65, requireNotNull(database.rewardDao().balance(userId)).balance)
        assertEquals(
            3,
            requireNotNull(
                database.rewardDao().boostInventory(userId, "HINT_TOKEN"),
            ).count,
        )
        assertEquals(
            "frame",
            requireNotNull(database.rewardDao().ownedFlair(userId, "frame_gold")).kind,
        )
        assertEquals(
            "frame_gold",
            requireNotNull(database.rewardDao().equippedFlair(userId)).frameKey,
        )
        assertEquals(true, database.rewardDao().ledgerExists(userId, "review:1"))
    }

    @Test
    fun v9RestoreReplacesDataStoreSettingsAndPicksActiveUser() = runBlocking {
        val keptUserId = database.userDao().insert(UserEntity(name = "Keeper", avatarSeed = "keeper"))
        val otherUserId = database.userDao().insert(UserEntity(name = "Other", avatarSeed = "other"))

        settingsManager.setDailyGoal(keptUserId, 20)
        settingsManager.setPracticeStyle(keptUserId, PracticeStyle.TYPED)
        settingsManager.setPhoneticHintEnabled(keptUserId, true)
        settingsManager.markPassageCompleted(keptUserId, "passage-1")
        settingsManager.setReminderEnabled(true)
        settingsManager.setReminderHour(21)
        sessionManager.setCurrentUser(keptUserId)

        val exported = backupRepository.export()

        // Stale local prefs from before the restore must not survive: bump the goal and flip
        // the phonetic hint so we can prove restore *replaces* rather than merges.
        settingsManager.setDailyGoal(keptUserId, 5)
        settingsManager.setPhoneticHintEnabled(keptUserId, false)
        settingsManager.setDailyGoal(otherUserId, 99)
        database.userDao().delete(otherUserId)

        backupRepository.restore(exported)

        assertEquals(20, settingsManager.dailyGoalNow(keptUserId))
        assertEquals(PracticeStyle.TYPED, settingsManager.practiceStyleNow(keptUserId))
        assertTrue(settingsManager.phoneticHintEnabledNow(keptUserId))
        assertEquals(setOf("passage-1"), settingsManager.completedPassageIdsNow(keptUserId))
        assertTrue(settingsManager.reminderEnabledNow())
        assertEquals(21, settingsManager.reminderHourNow())
        assertEquals(keptUserId, sessionManager.currentUserId.first())
        // otherUserId's post-export 99 goal is a stale local pref not present in the snapshot;
        // the full-replace restore must overwrite it with the exported default, not merge it.
        assertEquals(SettingsManager.DEFAULT_GOAL, settingsManager.dailyGoalNow(otherUserId))
    }

    @Test
    fun v9RestoreFallsBackToFirstSnapshotUserWhenPreviousSessionUserIsGone() = runBlocking {
        val goneUserId = database.userDao().insert(UserEntity(name = "Gone", avatarSeed = "gone"))
        val exported = backupRepository.export()
        database.userDao().delete(goneUserId)
        val freshUserId = database.userDao().insert(UserEntity(name = "Fresh", avatarSeed = "fresh"))
        sessionManager.setCurrentUser(freshUserId)

        backupRepository.restore(exported)

        assertEquals(goneUserId, sessionManager.currentUserId.first())
    }

    @Test
    fun v9RestoreClearsActiveUserWhenSnapshotHasNoUsers() = runBlocking {
        val userId = database.userDao().insert(UserEntity(name = "Solo", avatarSeed = "solo"))
        sessionManager.setCurrentUser(userId)
        val empty = BackupRepository.Snapshot(
            exportedAt = 1L,
            users = emptyList(),
            decks = emptyList(),
            words = emptyList(),
            progress = emptyList(),
            reviewLogs = emptyList(),
            achievements = emptyList(),
        )

        backupRepository.restore(Json.encodeToString(empty))

        assertNull(sessionManager.currentUserId.first())
    }

    @Test
    fun invalidV2RestoreIsRejectedBeforeCurrentDataIsWiped() = runBlocking {
        val userId = database.userDao().insert(UserEntity(name = "Keep me", avatarSeed = "keep"))
        val sentinelWordId = database.wordDao().insert(
            WordEntity(text = "sentinel", definition = "Must survive a rejected restore"),
        )
        val malformed = BackupRepository.Snapshot(
            exportedAt = 2L,
            users = listOf(UserEntity(id = userId, name = "Replacement", avatarSeed = "replacement")),
            decks = emptyList(),
            words = emptyList(),
            progress = emptyList(),
            reviewLogs = emptyList(),
            achievements = emptyList(),
            islandProgress = listOf(
                com.vocablearn.data.local.IslandProgressEntity(
                    userId = userId,
                    islandId = "fake_island",
                    totalStars = 3,
                    completedTrails = 1,
                ),
            ),
        )

        try {
            backupRepository.restore(Json.encodeToString(malformed))
            fail("Malformed backup should be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }

        assertEquals("Keep me", requireNotNull(database.userDao().byId(userId)).name)
        assertEquals("sentinel", requireNotNull(database.wordDao().byId(sentinelWordId)).text)
    }

    @Test
    fun futureVersionRestoreIsRejectedBeforeCurrentDataIsWiped() = runBlocking {
        val userId = database.userDao().insert(UserEntity(name = "Keep me", avatarSeed = "keep"))
        val sentinelWordId = database.wordDao().insert(
            WordEntity(text = "sentinel-future", definition = "Must survive a future format"),
        )
        val future = BackupRepository.Snapshot(
            // Current export schema is v10; anything above 10 must reject before wipe.
            version = 11,
            exportedAt = 2L,
            users = listOf(UserEntity(id = userId, name = "Replacement", avatarSeed = "replacement")),
            decks = emptyList(),
            words = emptyList(),
            progress = emptyList(),
            reviewLogs = emptyList(),
            achievements = emptyList(),
        )

        try {
            backupRepository.restore(Json.encodeToString(future))
            fail("Future backup version should be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }

        assertEquals("Keep me", requireNotNull(database.userDao().byId(userId)).name)
        assertEquals("sentinel-future", requireNotNull(database.wordDao().byId(sentinelWordId)).text)
    }

    @Test
    fun duplicateWordTextRestoreIsRejectedBeforeCurrentDataIsWiped() = runBlocking {
        val userId = database.userDao().insert(UserEntity(name = "Keep me", avatarSeed = "keep"))
        val sentinelWordId = database.wordDao().insert(
            WordEntity(text = "sentinel-duplicate", definition = "Must survive duplicate input"),
        )
        val duplicateWords = BackupRepository.Snapshot(
            exportedAt = 2L,
            users = listOf(UserEntity(id = userId, name = "Replacement", avatarSeed = "replacement")),
            decks = emptyList(),
            words = listOf(
                WordEntity(id = 11L, text = "orbit", definition = "A path"),
                WordEntity(id = 12L, text = "orbit", definition = "A duplicate"),
            ),
            progress = emptyList(),
            reviewLogs = emptyList(),
            achievements = emptyList(),
        )

        try {
            backupRepository.restore(Json.encodeToString(duplicateWords))
            fail("Duplicate word text must be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }

        assertEquals("Keep me", requireNotNull(database.userDao().byId(userId)).name)
        assertEquals("sentinel-duplicate", requireNotNull(database.wordDao().byId(sentinelWordId)).text)
    }

    @Test
    fun v3BlankTrailKeyIsRejectedBeforeCurrentDataIsWiped() = runBlocking {
        val userId = database.userDao().insert(UserEntity(name = "Keep me", avatarSeed = "keep"))
        val sentinelWordId = database.wordDao().insert(
            WordEntity(text = "sentinel-blank-key", definition = "Must survive a rejected restore"),
        )
        val question = PracticeQuestion(
            mode = PracticeMode.MULTIPLE_CHOICE,
            wordId = sentinelWordId,
            inputKind = InputKind.CHOICE,
            instruction = "Choose",
            promptText = "sentinel-blank-key",
            answer = "Must survive a rejected restore",
            options = listOf("Must survive a rejected restore", "Wrong"),
        )
        val v3BlankKey = BackupRepository.Snapshot(
            version = 3,
            exportedAt = 2L,
            users = listOf(UserEntity(id = userId, name = "Replacement", avatarSeed = "replacement")),
            decks = emptyList(),
            words = listOf(
                WordEntity(
                    id = sentinelWordId,
                    text = "replacement-word",
                    definition = "Replacement definition",
                ),
            ),
            progress = emptyList(),
            reviewLogs = emptyList(),
            achievements = emptyList(),
            activeTrails = listOf(
                ActiveTrailEntity(
                    userId = userId,
                    islandId = "definition_dock",
                    phase = "QUESTION",
                    createdAt = 10L,
                    updatedAt = 10L,
                    sessionKey = "",
                ),
            ),
            activeTrailSteps = (0 until 5).map { position ->
                ActiveTrailStepEntity(
                    userId = userId,
                    position = position,
                    wordId = sentinelWordId,
                    questionJson = Json.encodeToString(question),
                )
            },
        )

        try {
            backupRepository.restore(Json.encodeToString(v3BlankKey))
            fail("A v3 backup with a blank session key must be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }

        assertEquals("Keep me", requireNotNull(database.userDao().byId(userId)).name)
        assertEquals(
            "sentinel-blank-key",
            requireNotNull(database.wordDao().byId(sentinelWordId)).text,
        )
    }
}

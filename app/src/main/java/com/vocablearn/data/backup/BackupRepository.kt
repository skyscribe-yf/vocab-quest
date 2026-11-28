package com.vocablearn.data.backup

import androidx.room.withTransaction
import com.vocablearn.data.SessionManager
import com.vocablearn.data.SettingsManager
import com.vocablearn.data.local.AchievementEntity
import com.vocablearn.data.local.ActiveTrailEntity
import com.vocablearn.data.local.ActiveTrailStepEntity
import com.vocablearn.data.local.BackupDao
import com.vocablearn.data.local.DeckEntity
import com.vocablearn.data.local.IslandProgressEntity
import com.vocablearn.data.local.ReviewLogEntity
import com.vocablearn.data.local.SessionCompletionReceiptEntity
import com.vocablearn.data.local.TrailDao
import com.vocablearn.data.local.UserEntity
import com.vocablearn.data.local.UserWordProgressEntity
import com.vocablearn.data.local.VocabDatabase
import com.vocablearn.data.local.WordEntity
import com.vocablearn.data.local.AchievementDao
import com.vocablearn.data.local.DeckDao
import com.vocablearn.data.local.ProgressDao
import com.vocablearn.data.local.RewardBoostInventoryEntity
import com.vocablearn.data.local.RewardChestClaimEntity
import com.vocablearn.data.local.RewardDao
import com.vocablearn.data.local.RewardEquippedFlairEntity
import com.vocablearn.data.local.RewardOwnedFlairEntity
import com.vocablearn.data.local.RewardStarBalanceEntity
import com.vocablearn.data.local.RewardStarLedgerEntity
import com.vocablearn.data.local.ReviewLogDao
import com.vocablearn.data.local.ThemeDao
import com.vocablearn.data.local.UserDao
import com.vocablearn.data.local.UserThemePrefsEntity
import com.vocablearn.data.local.WordDao
import com.vocablearn.data.repository.CrossStoreClaimPlan
import com.vocablearn.data.repository.CrossStoreSessionReward
import com.vocablearn.domain.Badge
import com.vocablearn.domain.ReviewGrade
import com.vocablearn.domain.Xp
import com.vocablearn.domain.practice.PracticeQuestion
import com.vocablearn.domain.practice.PracticeQuestionValidator
import com.vocablearn.domain.practice.PracticeStyle
import com.vocablearn.domain.quest.DailyQuestGenerator
import com.vocablearn.domain.quest.DailyQuestLineup
import com.vocablearn.domain.reward.BoostType
import com.vocablearn.domain.theme.AppThemeCatalog
import com.vocablearn.domain.wordisles.WordIsland
import com.vocablearn.domain.wordisles.WordIsles
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Backup & restore: serialize the whole library + all user progress to a single JSON document,
 * and re-import it (wiping the DB first so restore is a true replacement).
 *
 * One document = portable across devices and easy to share/store — the simplest scheme that
 * satisfies "data backup and restore" without a server.
 */
@Singleton
class BackupRepository @Inject constructor(
    private val userDao: UserDao,
    private val deckDao: DeckDao,
    private val wordDao: WordDao,
    private val progressDao: ProgressDao,
    private val reviewLogDao: ReviewLogDao,
    private val achievementDao: AchievementDao,
    private val trailDao: TrailDao,
    private val rewardDao: RewardDao,
    private val themeDao: ThemeDao,
    private val backupDao: BackupDao,
    private val database: VocabDatabase,
    private val learnerEventDao: com.vocablearn.data.local.LearnerEventDao,
    private val learnerSettingsDao: com.vocablearn.data.local.LearnerSettingsDao,
    private val syncTombstoneDao: com.vocablearn.data.local.SyncTombstoneDao,
    private val raceSummaryDao: com.vocablearn.data.local.RaceSummaryDao,
    private val settingsManager: SettingsManager,
    private val sessionManager: SessionManager,
) {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }

    @Serializable
    data class Snapshot(
        val version: Int = 10,
        val exportedAt: Long,
        val users: List<UserEntity>,
        val decks: List<DeckEntity>,
        val words: List<WordEntity>,
        val progress: List<UserWordProgressEntity>,
        val reviewLogs: List<ReviewLogEntity>,
        val achievements: List<AchievementEntity>,
        val islandProgress: List<IslandProgressEntity> = emptyList(),
        val activeTrails: List<ActiveTrailEntity> = emptyList(),
        val activeTrailSteps: List<ActiveTrailStepEntity> = emptyList(),
        val completionReceipts: List<SessionCompletionReceiptEntity> = emptyList(),
        val rewardStarBalances: List<RewardStarBalanceEntity> = emptyList(),
        val rewardStarLedger: List<RewardStarLedgerEntity> = emptyList(),
        val rewardBoostInventory: List<RewardBoostInventoryEntity> = emptyList(),
        val rewardOwnedFlair: List<RewardOwnedFlairEntity> = emptyList(),
        val rewardEquippedFlair: List<RewardEquippedFlairEntity> = emptyList(),
        val rewardChestClaims: List<RewardChestClaimEntity> = emptyList(),
        val userThemePrefs: List<UserThemePrefsEntity> = emptyList(),
        val learnerEvents: List<com.vocablearn.data.local.LearnerEventEntity> = emptyList(),
        val learnerSettings: List<com.vocablearn.data.local.LearnerSettingsEntity> = emptyList(),
        val syncTombstones: List<com.vocablearn.data.local.SyncTombstoneEntity> = emptyList(),
        val raceSummaries: List<com.vocablearn.data.local.RaceSummaryEntity> = emptyList(),
        val settings: SettingsSnapshot = SettingsSnapshot(),
    )

    data class RestoreSummary(
        val userCount: Int,
        val wordCount: Int,
        val progressCount: Int,
    )

    suspend fun export(): String {
        val snapshot = backupDao.exportSnapshot()
        val settings = settingsManager.exportSettingsSnapshot(snapshot.users.map { it.id }).copy(
            currentUserId = sessionManager.currentUserId.first(),
        )
        val snap = Snapshot(
            exportedAt = System.currentTimeMillis(),
            users = snapshot.users,
            decks = snapshot.decks,
            words = snapshot.words,
            progress = snapshot.progress,
            reviewLogs = snapshot.reviewLogs,
            achievements = snapshot.achievements,
            islandProgress = snapshot.islandProgress,
            activeTrails = snapshot.activeTrails,
            activeTrailSteps = snapshot.activeTrailSteps,
            completionReceipts = snapshot.completionReceipts,
            rewardStarBalances = snapshot.rewardStarBalances,
            rewardStarLedger = snapshot.rewardStarLedger,
            rewardBoostInventory = snapshot.rewardBoostInventory,
            rewardOwnedFlair = snapshot.rewardOwnedFlair,
            rewardEquippedFlair = snapshot.rewardEquippedFlair,
            rewardChestClaims = snapshot.rewardChestClaims,
            userThemePrefs = snapshot.userThemePrefs,
            learnerEvents = snapshot.learnerEvents,
            learnerSettings = snapshot.learnerSettings,
            syncTombstones = snapshot.syncTombstones,
            raceSummaries = snapshot.raceSummaries,
            settings = settings,
        )
        return json.encodeToString(Snapshot.serializer(), snap)
    }

    /** Replace the current DB with the snapshot. Returns counts for a localized summary. */
    suspend fun restore(jsonText: String): RestoreSummary {
        val snap = normalizeSnapshotForRestore(json.decodeFromString(Snapshot.serializer(), jsonText))
        BackupSnapshotValidator.validate(snap)
        database.withTransaction {
            // Full replace in FK-safe order, preserving source ids for portable backups.
            trailDao.deleteAllSteps()
            trailDao.deleteAllSessions()
            database.sessionCompletionReceiptDao().deleteAll()
            trailDao.deleteAllIslandProgress()
            themeDao.deleteAll()
            raceSummaryDao.deleteAll()
            syncTombstoneDao.deleteAll()
            learnerEventDao.deleteAll()
            learnerSettingsDao.deleteAll()
            rewardDao.deleteAllChestClaims()
            rewardDao.deleteAllEquippedFlair()
            rewardDao.deleteAllOwnedFlair()
            rewardDao.deleteAllBoostInventory()
            rewardDao.deleteAllLedgerEntries()
            rewardDao.deleteAllBalances()
            achievementDao.deleteAll()
            reviewLogDao.deleteAll()
            progressDao.deleteAll()
            wordDao.deleteAll()
            deckDao.deleteAll()
            userDao.deleteAll()

            snap.users.forEach { userDao.insert(it) }
            snap.decks.forEach { deckDao.insert(it) }
            snap.words.forEach { wordDao.insertAll(listOf(it)) }
            snap.progress.forEach { progressDao.upsertAll(listOf(it)) }
            snap.reviewLogs.forEach { reviewLogDao.insert(it) }
            snap.achievements.forEach { achievementDao.unlock(it) }
            snap.islandProgress.forEach { trailDao.insertIslandProgress(it) }
            snap.activeTrails.forEach { trailDao.insertSession(it) }
            trailDao.insertSteps(snap.activeTrailSteps)
            snap.completionReceipts.forEach { database.sessionCompletionReceiptDao().insert(it) }
            snap.rewardStarBalances.forEach { rewardDao.upsertBalance(it) }
            snap.rewardStarLedger.forEach { rewardDao.insertLedger(it) }
            snap.rewardBoostInventory.forEach { rewardDao.upsertBoostInventory(it) }
            snap.rewardOwnedFlair.forEach { rewardDao.insertOwnedFlair(it) }
            snap.rewardEquippedFlair.forEach { rewardDao.upsertEquippedFlair(it) }
            snap.rewardChestClaims.forEach { rewardDao.insertClaim(it) }
            snap.userThemePrefs.forEach { themeDao.upsert(it) }
            snap.learnerEvents.forEach { learnerEventDao.insert(it) }
            snap.learnerSettings.forEach { learnerSettingsDao.upsert(it) }
            snap.syncTombstones.forEach { syncTombstoneDao.upsert(it) }
            snap.raceSummaries.forEach { raceSummaryDao.insert(it) }
        }
        restoreDataStoreSettings(snap)
        return RestoreSummary(
            userCount = snap.users.size,
            wordCount = snap.words.size,
            progressCount = snap.progress.size,
        )
    }

    /**
     * Full-replace DataStore settings after the Room transaction commits (Task 2.2). Room is
     * the source of truth for whether restore succeeded, so this never runs on a rejected
     * snapshot; active-user selection prefers this device's current session if it survived the
     * restore, else the snapshot's first user.
     */
    private suspend fun restoreDataStoreSettings(snap: Snapshot) {
        settingsManager.restoreSettingsSnapshot(snap.settings)
        val previousUserId = sessionManager.currentUserId.first()
        val restoredUserIds = snap.users.map { it.id }.toSet()
        val nextUserId = previousUserId?.takeIf { it in restoredUserIds } ?: snap.users.firstOrNull()?.id
        if (nextUserId != null) {
            sessionManager.setCurrentUser(nextUserId)
        } else {
            sessionManager.clear()
        }
    }

}

/** v2 preceded durable trail keys; later formats must retain an empty key for validation to reject. */
internal fun normalizeSnapshotForRestore(
    snapshot: BackupRepository.Snapshot,
): BackupRepository.Snapshot {
    val ownershipNormalized = if (snapshot.version < 5) {
        snapshot.copy(
            decks = snapshot.decks.map { it.copy(ownerUserId = null) },
            words = snapshot.words.map { it.copy(ownerUserId = null) },
        )
    } else {
        snapshot
    }
    val rewardNormalized = normalizeRewardListsForVersion(ownershipNormalized)
    val settingsNormalized = normalizeSettingsForVersion(rewardNormalized)
    return normalizeThemeListsForVersion(settingsNormalized).let { themeNormalized ->
        if (themeNormalized.version == 2) {
            themeNormalized.copy(
                activeTrails = themeNormalized.activeTrails.map { trail ->
                    if (trail.sessionKey.isBlank()) {
                        trail.copy(sessionKey = legacyTrailSessionKey(trail))
                    } else {
                        trail
                    }
                },
            )
        } else {
            themeNormalized
        }
    }
}

/**
 * Reward tables didn't exist before v6; force them empty on restore so a crafted pre-v6 payload
 * can't smuggle in reward state that was never validated (or even schema-checked) for that version.
 */
internal fun normalizeRewardListsForVersion(
    snapshot: BackupRepository.Snapshot,
): BackupRepository.Snapshot = if (snapshot.version < 6) {
    snapshot.copy(
        rewardStarBalances = emptyList(),
        rewardStarLedger = emptyList(),
        rewardBoostInventory = emptyList(),
        rewardOwnedFlair = emptyList(),
        rewardEquippedFlair = emptyList(),
        rewardChestClaims = emptyList(),
    )
} else {
    snapshot
}

/** The settings payload didn't exist before v9; force defaults so pre-v9 payloads can't smuggle it. */
internal fun normalizeSettingsForVersion(
    snapshot: BackupRepository.Snapshot,
): BackupRepository.Snapshot = when {
    snapshot.version < 9 -> snapshot.copy(settings = SettingsSnapshot())
    snapshot.version < 10 -> snapshot.copy(
        settings = snapshot.settings.copy(
            users = snapshot.settings.users.map { it.copy(currentUnitId = null) },
        ),
    )
    else -> snapshot
}

/** Theme prefs didn't exist before v7; force empty so pre-v7 payloads can't smuggle theme rows. */
internal fun normalizeThemeListsForVersion(
    snapshot: BackupRepository.Snapshot,
): BackupRepository.Snapshot = if (snapshot.version < 7) {
    snapshot.copy(userThemePrefs = emptyList())
} else {
    snapshot.copy(
        userThemePrefs = snapshot.userThemePrefs.map { prefs ->
            val stars = snapshot.islandProgress
                .filter { it.userId == prefs.userId }
                .sumOf { it.totalStars.toLong() }
                .coerceAtMost(Int.MAX_VALUE.toLong())
                .toInt()
            val resolved = AppThemeCatalog.resolveEquipped(prefs.themeKey, stars)
            prefs.copy(themeKey = resolved.key)
        },
    )
}

/** Validates backup relationships before full-replace restore can mutate the current database. */
internal object BackupSnapshotValidator {
    private const val QUESTION_PHASE = "QUESTION"
    private const val FEEDBACK_PHASE = "FEEDBACK"
    private const val SETTLING_PHASE = "SETTLING"
    private const val KIND_FRAME = "frame"
    private const val KIND_TITLE = "title"
    private val strictJson = Json { ignoreUnknownKeys = false }

    fun validate(snapshot: BackupRepository.Snapshot) {
        require(snapshot.version in 1..10) { "Unsupported backup version ${snapshot.version}" }
        val userIds = snapshot.users.map { it.id }.toSet()
        require(userIds.size == snapshot.users.size) { "Backup contains duplicate user ids" }
        val deckIds = snapshot.decks.map { it.id }.toSet()
        require(deckIds.size == snapshot.decks.size) { "Backup contains duplicate deck ids" }
        val decksById = snapshot.decks.associateBy { it.id }
        snapshot.decks.forEach { deck ->
            require(deck.ownerUserId == null || deck.ownerUserId in userIds) {
                "Deck references an unknown owner"
            }
            require(!deck.builtIn || deck.ownerUserId == null) {
                "Built-in deck cannot be learner-owned"
            }
            if (snapshot.version >= 5 && deck.ownerUserId != null) {
                require(deck.name.isNotBlank() && deck.name == deck.name.trim()) {
                    "Learner-owned deck has an invalid name"
                }
            }
        }
        val ownedDeckNames = snapshot.decks
            .filter { it.ownerUserId != null }
            .map { it.ownerUserId to it.name.trim().lowercase() }
        require(ownedDeckNames.toSet().size == ownedDeckNames.size) {
            "Backup contains duplicate learner deck names"
        }
        val wordIds = snapshot.words.map { it.id }.toSet()
        require(wordIds.size == snapshot.words.size) { "Backup contains duplicate word ids" }
        val wordKeys = snapshot.words.map { it.ownerUserId to it.text }
        require(wordKeys.toSet().size == wordKeys.size) { "Backup contains duplicate word text" }
        if (snapshot.version >= 5) {
            val sharedSpellings = snapshot.words
                .filter { it.ownerUserId == null }
                .map { it.text.trim().lowercase() }
                .toSet()
            require(
                snapshot.words
                    .filter { it.ownerUserId != null }
                    .none { it.text.trim().lowercase() in sharedSpellings },
            ) {
                "Learner-owned word duplicates visible shared content"
            }
        }
        val wordsById = snapshot.words.associateBy { it.id }
        snapshot.words.forEach { word ->
            require(word.ownerUserId == null || word.ownerUserId in userIds) {
                "Word references an unknown owner"
            }
            if (snapshot.version >= 5 && word.ownerUserId != null) {
                require(
                    word.text.isNotBlank() &&
                        word.text == word.text.trim().lowercase() &&
                        word.definition.isNotBlank(),
                ) {
                    "Learner-owned word has invalid card content"
                }
            }
            val deck = decksById[word.deckId]
            if (word.ownerUserId != null) {
                require(word.deckId != 0L && deck?.ownerUserId == word.ownerUserId) {
                    "Learner-owned word must belong to that learner's deck"
                }
            } else {
                require(deck?.ownerUserId == null) {
                    "Shared word cannot belong to a learner-owned deck"
                }
            }
        }
        val progressKeys = snapshot.progress.map { it.userId to it.wordId }
        require(progressKeys.toSet().size == progressKeys.size) { "Backup contains duplicate word progress" }
        snapshot.progress.forEach { progress ->
            require(progress.userId in userIds && progress.wordId in wordIds) {
                "Word progress references a missing user or word"
            }
            require(wordsById[progress.wordId]?.ownerUserId in setOf(null, progress.userId)) {
                "Word progress belongs to a different learner's word"
            }
        }
        val achievementKeys = snapshot.achievements.map { it.userId to it.key }
        require(achievementKeys.toSet().size == achievementKeys.size) { "Backup contains duplicate achievements" }
        snapshot.achievements.forEach { achievement ->
            require(achievement.userId in userIds) { "Achievement references an unknown user" }
        }
        if (snapshot.version >= 6) {
            validateRewardState(snapshot, userIds)
        }
        snapshot.reviewLogs.forEach { log ->
            require(log.userId in userIds) { "Review log references an unknown user" }
            require(wordsById[log.wordId]?.ownerUserId in setOf(null, log.userId)) {
                "Review log belongs to a different learner's word"
            }
        }

        val islandsById = WordIsland.entries.associateBy { it.id }
        val islandKeys = snapshot.islandProgress.map { it.userId to it.islandId }
        require(islandKeys.toSet().size == islandKeys.size) { "Backup contains duplicate island progress" }
        snapshot.islandProgress.forEach { progress ->
            require(progress.userId in userIds) { "Island progress references an unknown user" }
            require(progress.islandId in islandsById) { "Backup contains an unknown island" }
            require(progress.totalStars >= 0 && progress.completedTrails >= 0) {
                "Island progress counts must be nonnegative"
            }
            require(progress.totalStars.toLong() <= progress.completedTrails.toLong() * 3L) {
                "Island progress contains impossible star totals"
            }
        }

        val knownStarsByUser = snapshot.islandProgress
            .groupBy { it.userId }
            .mapValues { (_, progress) ->
                progress.sumOf { it.totalStars.toLong() }.also {
                    require(it <= Int.MAX_VALUE) { "Total stars overflow" }
                }.toInt()
            }
        val trailsByUser = snapshot.activeTrails.associateBy { it.userId }
        require(trailsByUser.size == snapshot.activeTrails.size) { "Backup contains duplicate active trails" }
        snapshot.activeTrails.forEach { trail ->
            require(trail.userId in userIds) { "Active trail references an unknown user" }
            require(trail.sessionKey.isNotBlank()) {
                "Active trail session key is missing"
            }
            val island = islandsById[trail.islandId] ?: throw IllegalArgumentException(
                "Active trail references an unknown island",
            )
            require(island in WordIsles.availableIslands(knownStarsByUser[trail.userId] ?: 0)) {
                "Active trail is locked by the validated star total"
            }
            require(trail.currentPosition in 0 until WordIsles.TRAIL_QUESTION_COUNT) {
                "Active trail position is invalid"
            }
            require(
                trail.phase == QUESTION_PHASE ||
                    trail.phase == FEEDBACK_PHASE ||
                    trail.phase == SETTLING_PHASE,
            ) {
                "Active trail phase is invalid"
            }
            require(trail.correctCount >= 0 && trail.xpThisTrail >= 0L) {
                "Active trail counters must be nonnegative"
            }
        }

        val stepsByUser = snapshot.activeTrailSteps.groupBy { it.userId }
        require(stepsByUser.keys.all { it in trailsByUser }) { "Trail steps must belong to an active trail" }
        snapshot.activeTrails.forEach { trail ->
            val steps = stepsByUser[trail.userId].orEmpty()
            require(steps.size == WordIsles.TRAIL_QUESTION_COUNT) { "Active trail must have five steps" }
            require(steps.map { it.position }.sorted() == (0 until WordIsles.TRAIL_QUESTION_COUNT).toList()) {
                "Trail step positions are invalid"
            }
            steps.forEach { step ->
                require(step.wordId in wordIds) { "Trail step references a missing word" }
                require(wordsById[step.wordId]?.ownerUserId in setOf(null, step.userId)) {
                    "Trail step belongs to a different learner's word"
                }
                validateQuestion(step)
                validateStepFields(step)
            }
            validateTrailState(trail, steps.sortedBy { it.position })
        }
        val receiptKeys = snapshot.completionReceipts.map { it.userId to it.sessionKey }
        require(receiptKeys.toSet().size == receiptKeys.size) { "Backup contains duplicate completion receipts" }
        snapshot.completionReceipts.forEach { receipt ->
            require(receipt.userId in userIds && receipt.sessionKey.isNotBlank()) {
                "Completion receipt is invalid"
            }
            require(receipt.roomBonusXp >= 0L) { "Completion receipt bonus is invalid" }
            require(receipt.unlockedBadgeKey == null || Badge.fromKey(receipt.unlockedBadgeKey) != null) {
                "Completion receipt badge is invalid"
            }
            validateCrossStoreReceipt(receipt)
        }
        if (snapshot.version >= 9) {
            validateSettings(snapshot, userIds)
        }
    }

    private fun validateSettings(snapshot: BackupRepository.Snapshot, userIds: Set<Long>) {
        val settings = snapshot.settings
        require(settings.reminderHour in 0..23) { "Settings reminder hour is invalid" }
        require(settings.currentUserId == null || settings.currentUserId in userIds) {
            "Settings current user references an unknown user"
        }
        val settingsUserIds = settings.users.map { it.userId }
        require(settingsUserIds.toSet().size == settingsUserIds.size) {
            "Backup contains duplicate user settings rows"
        }
        val practiceStyles = PracticeStyle.entries.map { it.name }.toSet()
        settings.users.forEach { payload ->
            require(payload.userId in userIds) { "User settings reference an unknown user" }
            require(payload.dailyGoal > 0) { "User settings daily goal must be positive" }
            require(payload.practiceStyle in practiceStyles) { "User settings practice style is unknown" }
            require(payload.questHighWaterDay == null || payload.questHighWaterDay >= 0) {
                "User settings quest high-water day is invalid"
            }
            payload.questLineupJson?.let { raw ->
                val lineup = try {
                    strictJson.decodeFromString<DailyQuestLineup>(raw)
                } catch (_: Exception) {
                    throw IllegalArgumentException("User settings quest lineup is invalid")
                }
                require(lineup.quests.size == DailyQuestGenerator.COUNT) {
                    "User settings quest lineup has the wrong size"
                }
            }
            payload.settlementOwners.keys.forEach { key ->
                require(key.startsWith("settlement_") && key.contains("_owner_${payload.userId}_")) {
                    "User settings settlement key does not belong to that learner"
                }
            }
        }
    }

    private fun validateRewardState(snapshot: BackupRepository.Snapshot, userIds: Set<Long>) {
        val balanceUserIds = snapshot.rewardStarBalances.map { it.userId }
        require(balanceUserIds.toSet().size == balanceUserIds.size) { "Backup contains duplicate star balances" }
        snapshot.rewardStarBalances.forEach { balance ->
            require(balance.userId in userIds) { "Star balance references an unknown user" }
            require(balance.balance >= 0) { "Star balance must be nonnegative" }
        }

        val receiptedLedgerKeys = snapshot.rewardStarLedger
            .filter { it.receiptKey != null }
            .map { it.userId to it.receiptKey }
        require(receiptedLedgerKeys.toSet().size == receiptedLedgerKeys.size) {
            "Backup contains duplicate star ledger receipts"
        }
        snapshot.rewardStarLedger.forEach { entry ->
            require(entry.userId in userIds) { "Star ledger entry references an unknown user" }
        }

        val boostTypes = BoostType.entries.map { it.name }.toSet()
        val boostKeys = snapshot.rewardBoostInventory.map { it.userId to it.boostType }
        require(boostKeys.toSet().size == boostKeys.size) { "Backup contains duplicate boost inventory rows" }
        snapshot.rewardBoostInventory.forEach { inventory ->
            require(inventory.userId in userIds) { "Boost inventory references an unknown user" }
            require(inventory.boostType in boostTypes) { "Boost inventory has an unknown boost type" }
            require(inventory.count >= 0) { "Boost inventory count must be nonnegative" }
        }

        val flairKeys = snapshot.rewardOwnedFlair.map { it.userId to it.flairKey }
        require(flairKeys.toSet().size == flairKeys.size) { "Backup contains duplicate owned flair rows" }
        snapshot.rewardOwnedFlair.forEach { flair ->
            require(flair.userId in userIds) { "Owned flair references an unknown user" }
            require(flair.kind == KIND_FRAME || flair.kind == KIND_TITLE) { "Owned flair has an unknown kind" }
        }
        val ownedFlairKindsByUser = snapshot.rewardOwnedFlair
            .groupBy { it.userId }
            .mapValues { (_, flairs) -> flairs.associate { it.flairKey to it.kind } }

        val equippedUserIds = snapshot.rewardEquippedFlair.map { it.userId }
        require(equippedUserIds.toSet().size == equippedUserIds.size) {
            "Backup contains duplicate equipped flair rows"
        }
        snapshot.rewardEquippedFlair.forEach { equipped ->
            require(equipped.userId in userIds) { "Equipped flair references an unknown user" }
            val ownedKinds = ownedFlairKindsByUser[equipped.userId].orEmpty()
            equipped.frameKey?.let { key ->
                require(key in ownedKinds) { "Equipped frame is not owned by that learner" }
                require(ownedKinds[key] == KIND_FRAME) { "Equipped frame is owned as the wrong kind" }
            }
            equipped.titleKey?.let { key ->
                require(key in ownedKinds) { "Equipped title is not owned by that learner" }
                require(ownedKinds[key] == KIND_TITLE) { "Equipped title is owned as the wrong kind" }
            }
        }

        val claimKeys = snapshot.rewardChestClaims.map { it.userId to it.claimKey }
        require(claimKeys.toSet().size == claimKeys.size) { "Backup contains duplicate chest claims" }
        snapshot.rewardChestClaims.forEach { claim ->
            require(claim.userId in userIds) { "Chest claim references an unknown user" }
            require(claim.claimKey.isNotBlank()) { "Chest claim key is missing" }
        }

        if (snapshot.version >= 7) {
            val themeUserIds = snapshot.userThemePrefs.map { it.userId }
            require(themeUserIds.toSet().size == themeUserIds.size) {
                "Backup contains duplicate theme prefs rows"
            }
            snapshot.userThemePrefs.forEach { prefs ->
                require(prefs.userId in userIds) { "Theme prefs reference an unknown user" }
                require(prefs.themeKey.isNotBlank()) { "Theme key is missing" }
            }
        }
    }

    private fun validateCrossStoreReceipt(receipt: SessionCompletionReceiptEntity) {
        val plan = receipt.crossStorePlanJson?.let { raw ->
            try {
                strictJson.decodeFromString<CrossStoreClaimPlan>(raw)
            } catch (_: Exception) {
                throw IllegalArgumentException("Completion receipt claim plan is invalid")
            }
        }
        val result = receipt.crossStoreResultJson?.let { raw ->
            try {
                strictJson.decodeFromString<CrossStoreSessionReward>(raw)
            } catch (_: Exception) {
                throw IllegalArgumentException("Completion receipt claim result is invalid")
            }
        }
        require(result == null || plan != null) {
            "Completion receipt result must have a persisted claim plan"
        }
        plan?.let(::validateCrossStorePlan)
        if (result != null) validateCrossStoreResult(plan!!, result)
    }

    private fun validateCrossStorePlan(plan: CrossStoreClaimPlan) {
        require(plan.goalEpochDay == null || plan.goalEpochDay >= 0) {
            "Completion receipt goal day is invalid"
        }
        plan.questPlan?.let { questPlan ->
            require(questPlan.epochDay >= 0) { "Completion receipt quest day is invalid" }
            require(questPlan.completed.map { it.slot }.toSet().size == questPlan.completed.size) {
                "Completion receipt contains duplicate quest claims"
            }
            questPlan.completed.forEach { quest ->
                require(quest.slot in 0..2 && quest.title.isNotBlank() && quest.emoji.isNotBlank()) {
                    "Completion receipt quest is invalid"
                }
                require(quest.target > 0 && quest.xpReward >= 0L) {
                    "Completion receipt quest reward is invalid"
                }
            }
            require(!questPlan.comboEligible || questPlan.completed.size == 3) {
                "Completion receipt combo requires all quests"
            }
        }
    }

    private fun validateCrossStoreResult(
        plan: CrossStoreClaimPlan,
        result: CrossStoreSessionReward,
    ) {
        require(!result.dailyGoalMet || plan.goalEpochDay != null) {
            "Completion receipt contains an unplanned goal reward"
        }
        val plannedQuests = plan.questPlan?.completed.orEmpty()
        require(result.completedQuests.all { it in plannedQuests }) {
            "Completion receipt contains an unplanned quest reward"
        }
        require(result.completedQuests.map { it.slot }.toSet().size == result.completedQuests.size) {
            "Completion receipt contains duplicate quest rewards"
        }
        require(!result.questComboMet || plan.questPlan?.comboEligible == true) {
            "Completion receipt contains an unplanned combo reward"
        }
        val expectedXp = (if (result.dailyGoalMet) Xp.DAILY_GOAL_BONUS else 0L) +
            result.completedQuests.sumOf { it.xpReward } +
            if (result.questComboMet) Xp.QUEST_COMBO else 0L
        require(result.bonusXp == expectedXp) { "Completion receipt reward total is invalid" }
    }

    private fun validateQuestion(step: ActiveTrailStepEntity) {
        val question = try {
            strictJson.decodeFromString<PracticeQuestion>(step.questionJson)
        } catch (_: Exception) {
            throw IllegalArgumentException("Trail step question is invalid")
        }
        require(question.wordId == step.wordId) { "Trail question belongs to a different word" }
        require(PracticeQuestionValidator.isValid(question)) { "Trail question shape is invalid" }
    }

    private fun validateStepFields(step: ActiveTrailStepEntity) {
        if (step.gradeQuality == null && step.correct == null && step.answeredAt == null) {
            require(step.xpEarned == 0L) { "Unanswered step cannot contain XP" }
            return
        }
        val grade = ReviewGrade.entries.firstOrNull { it.quality == step.gradeQuality }
            ?: throw IllegalArgumentException("Trail step contains an unknown grade")
        require(step.correct == grade.correct) { "Trail step correctness does not match its grade" }
        require(step.answeredAt != null && step.xpEarned >= 0L) { "Answered step fields are invalid" }
    }

    private fun validateTrailState(
        trail: ActiveTrailEntity,
        steps: List<ActiveTrailStepEntity>,
    ) {
        require(
            trail.phase != SETTLING_PHASE ||
                trail.currentPosition == WordIsles.TRAIL_QUESTION_COUNT - 1,
        ) {
            "Settling trail must be on its final question"
        }
        val answeredCount = if (trail.phase == QUESTION_PHASE) trail.currentPosition
        else trail.currentPosition + 1
        val answered = steps.take(answeredCount)
        val pending = steps.drop(answeredCount)
        require(answered.all { it.gradeQuality != null && it.correct != null && it.answeredAt != null }) {
            "Active trail is missing an answered step"
        }
        require(pending.all { it.gradeQuality == null && it.correct == null && it.answeredAt == null && it.xpEarned == 0L }) {
            "Active trail contains an answer in the wrong phase"
        }
        require(trail.correctCount == answered.count { it.correct == true }) {
            "Active trail correct count is inconsistent"
        }
        require(trail.xpThisTrail == answered.sumOf { it.xpEarned }) {
            "Active trail XP is inconsistent"
        }
        require(trail.allCorrect == answered.all { it.correct == true }) {
            "Active trail all-correct state is inconsistent"
        }
    }
}

internal fun legacyTrailSessionKey(trail: ActiveTrailEntity): String =
    "legacy:${trail.userId}:${trail.islandId}:${trail.createdAt}"
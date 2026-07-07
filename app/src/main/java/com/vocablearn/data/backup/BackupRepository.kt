package com.vocablearn.data.backup

import com.vocablearn.data.local.AchievementEntity
import com.vocablearn.data.local.DeckEntity
import com.vocablearn.data.local.ReviewLogEntity
import com.vocablearn.data.local.UserEntity
import com.vocablearn.data.local.UserWordProgressEntity
import com.vocablearn.data.local.WordEntity
import com.vocablearn.data.local.AchievementDao
import com.vocablearn.data.local.DeckDao
import com.vocablearn.data.local.ProgressDao
import com.vocablearn.data.local.ReviewLogDao
import com.vocablearn.data.local.UserDao
import com.vocablearn.data.local.WordDao
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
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
) {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }

    @Serializable
    data class Snapshot(
        val version: Int = 1,
        val exportedAt: Long,
        val users: List<UserEntity>,
        val decks: List<DeckEntity>,
        val words: List<WordEntity>,
        val progress: List<UserWordProgressEntity>,
        val reviewLogs: List<ReviewLogEntity>,
        val achievements: List<AchievementEntity>,
    )

    suspend fun export(): String {
        val users = userDao.observeAll().first()
        val decks = deckDao.observeAll().first()
        val words = wordDao.observeAll().first()
        val progress = users.flatMap { progressDao.observeAllForUser(it.id).first() }
        val logs = users.flatMap { reviewLogDao.recent(it.id, Int.MAX_VALUE) }
        val achievements = users.flatMap { achievementDao.observeFor(it.id).first() }
        val snap = Snapshot(
            exportedAt = System.currentTimeMillis(),
            users = users, decks = decks, words = words,
            progress = progress, reviewLogs = logs, achievements = achievements,
        )
        return json.encodeToString(Snapshot.serializer(), snap)
    }

    /** Replace the current DB with the snapshot. Returns a short summary string. */
    suspend fun restore(jsonText: String): String {
        val snap = json.decodeFromString(Snapshot.serializer(), jsonText)
        // ponytail: full wipe in FK-safe order, then re-insert keeping original ids.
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
        return "Restored ${snap.users.size} users, ${snap.words.size} words, ${snap.progress.size} progress rows."
    }
}
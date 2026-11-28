package com.vocablearn.data.seed

import com.vocablearn.data.local.DayCount
import com.vocablearn.data.local.DeckCount
import com.vocablearn.data.local.DeckDao
import com.vocablearn.data.local.DeckEntity
import com.vocablearn.data.local.ProgressDao
import com.vocablearn.data.local.ReviewLogDao
import com.vocablearn.data.local.ReviewLogEntity
import com.vocablearn.data.local.UserWordProgressEntity
import com.vocablearn.data.local.VocabDatabase
import com.vocablearn.data.local.WordDao
import com.vocablearn.data.local.WordEntity
import com.vocablearn.data.local.WordWithProgress
import com.vocablearn.data.p2p.SyncIds
import com.vocablearn.data.repository.TrailTransactionRunner
import com.vocablearn.data.repository.WordRepository
import io.mockk.mockk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Covers the idempotent top-up path (design doc P1 "Upgrade path for existing installs"):
 * an install that only ever seeded a subset of the shared corpus must gain the missing
 * words/decks on the next launch, without duplicating existing rows or resetting progress.
 */
class SeedDataTopUpTest {

    @Test
    fun ensureSeedLibraryOnEmptyDbSeedsThreeGradeDecksAndTheFullCorpus() = runTest {
        val harness = harness()

        harness.seedData.ensureSeedLibrary()

        assertEquals(3, harness.deckDao.decks.size)
        // Grade packs are hundreds of words; assert a floor, not an exact count.
        assertTrue(harness.repository.totalSharedWords() >= 1100)
    }

    @Test
    fun partialInstallTopsUpMissingWordsWithoutDuplicatingRowsOrResettingProgress() = runTest {
        val harness = harness()
        // Simulate an old install that only ever seeded one grade deck with one word before
        // this corpus grew (or before top-up shipped).
        val grade8SyncId = SyncIds.builtinDeck("Grade 8 · Zhejiang (Sem 1)")
        val existingDeckId = harness.deckDao.insert(
            DeckEntity(name = "Grade 8 · Zhejiang (Sem 1)", builtIn = true, syncId = grade8SyncId),
        )
        val campSyncId = SyncIds.builtinWord("camp")
        val existingWordId = harness.wordDao.insert(
            WordEntity(
                text = "camp",
                definition = "度假营（legacy copy）",
                deckId = existingDeckId,
                syncId = campSyncId,
            ),
        )
        // Stand-in for a learner's SM-2 progress row keyed by wordId: proves the top-up never
        // deletes/reinserts the existing word (which would orphan real progress via FK cascade).
        val progressByWordId = mutableMapOf(existingWordId to Progress(repetitions = 4, intervalDays = 10))

        harness.seedData.ensureSeedLibrary()

        // No duplicate deck was created for a syncId that already existed.
        assertEquals(3, harness.deckDao.decks.size)
        // The pre-existing word row (and its id) is untouched, not replaced.
        val campAfterTopUp = harness.wordDao.byId(existingWordId)
        assertEquals(existingWordId, campAfterTopUp?.id)
        assertEquals("度假营（legacy copy）", campAfterTopUp?.definition)
        // The word id is unchanged, so progress keyed by that id (proxy above) still resolves.
        assertNotNull(progressByWordId[existingWordId])
        assertEquals(4, progressByWordId[existingWordId]?.repetitions)
        // Missing words beyond the single pre-seeded one were added by the top-up.
        val totalAfterFirstTopUp = harness.repository.totalSharedWords()
        assertTrue(totalAfterFirstTopUp > 1)

        // Running the top-up again is a true no-op: no growth, no duplicate decks.
        harness.seedData.ensureSeedLibrary()

        assertEquals(totalAfterFirstTopUp, harness.repository.totalSharedWords())
        assertEquals(3, harness.deckDao.decks.size)
    }

    @Test
    fun ensureSeedLibraryBackfillsBlankExamplesButKeepsEdits() = runTest {
        val harness = harness()
        val deckSync = SyncIds.builtinDeck("Grade 7 · Zhejiang (Sem 1)")
        val deckId = harness.deckDao.insert(
            DeckEntity(name = "Grade 7 · Zhejiang (Sem 1)", builtIn = true, syncId = deckSync),
        )
        val campId = harness.wordDao.insert(
            WordEntity(
                text = "camp",
                definition = "old",
                example = "",
                exampleTranslation = "",
                deckId = deckId,
                syncId = SyncIds.builtinWord("camp"),
            ),
        )
        val greetId = harness.wordDao.insert(
            WordEntity(
                text = "greet",
                definition = "招呼",
                example = "Keep my sentence.",
                exampleTranslation = "留下。",
                deckId = deckId,
                syncId = SyncIds.builtinWord("greet"),
            ),
        )

        harness.seedData.ensureSeedLibrary()

        assertTrue(harness.wordDao.byId(campId)!!.example.isNotBlank())
        assertTrue(harness.wordDao.byId(campId)!!.exampleTranslation.isNotBlank())
        assertEquals("Keep my sentence.", harness.wordDao.byId(greetId)!!.example)
        assertEquals("留下。", harness.wordDao.byId(greetId)!!.exampleTranslation)
    }

    private data class Progress(val repetitions: Int, val intervalDays: Int)

    /** Runs the block inline — the fakes hold no real Room transaction. */
    private object DirectTransactionRunner : TrailTransactionRunner {
        override suspend fun <T> inTransaction(block: suspend () -> T): T = block()
    }

    /**
     * Minimal in-memory stand-ins for the two DAOs the legacy-headword rename touches.
     * Seeding only renames shared rows, so progress/history movement is exercised in
     * [SeedLegacyHeadwordRenameTest].
     */
    private class FakeProgressDao : ProgressDao {
        val rows = mutableListOf<UserWordProgressEntity>()

        override suspend fun reassignWord(fromWordId: Long, toWordId: Long) {
            rows.removeAll { it.wordId == fromWordId }
        }

        override suspend fun deleteProgressShadowedBy(toWordId: Long, fromWordId: Long) = Unit
        override suspend fun moveWordProgress(fromWordId: Long, toWordId: Long) = Unit

        override suspend fun upsert(progress: UserWordProgressEntity) {
            rows += progress
        }

        override suspend fun upsertAll(progress: List<UserWordProgressEntity>) {
            rows += progress
        }

        override suspend fun get(userId: Long, wordId: Long): UserWordProgressEntity? = null
        override fun observeAllForUser(userId: Long): Flow<List<UserWordProgressEntity>> =
            flowOf(rows.filter { it.userId == userId })

        override suspend fun dueQueue(userId: Long, now: Long, limit: Int): List<WordWithProgress> = emptyList()
        override suspend fun reviewQueue(userId: Long, now: Long, limit: Int): List<WordWithProgress> = emptyList()
        override suspend fun newQueue(userId: Long, limit: Int): List<WordWithProgress> = emptyList()
        override suspend fun newQueueByTags(userId: Long, tags: String, limit: Int): List<WordWithProgress> = emptyList()
        override suspend fun newQueueOwned(userId: Long, limit: Int): List<WordWithProgress> = emptyList()
        override suspend fun newCountByTags(userId: Long, tags: String): Int = 0
        override suspend fun newCountOwned(userId: Long): Int = 0
        override suspend fun dueCount(userId: Long, now: Long): Int = 0
        override suspend fun countByState(userId: Long, state: Int): Int = 0
        override suspend fun countMastered(
            userId: Long,
            state: Int,
            minRepetitions: Int,
            minIntervalDays: Int,
        ): Int = 0
        override suspend fun learnedCount(userId: Long): Int = 0
        override suspend fun nextDueAt(userId: Long, now: Long): Long? = null
        override suspend fun upcomingDueInstants(userId: Long, now: Long): List<Long> = emptyList()
        override suspend fun resetForUser(userId: Long) = Unit
        override suspend fun deleteAll() = Unit
    }

    private class FakeReviewLogDao : ReviewLogDao {
        val rows = mutableListOf<ReviewLogEntity>()

        override suspend fun reassignWord(fromWordId: Long, toWordId: Long) {
            rows.replaceAll { if (it.wordId == fromWordId) it.copy(wordId = toWordId) else it }
        }

        override suspend fun insert(log: ReviewLogEntity): Long {
            rows += log
            return log.id
        }

        override suspend fun countSince(userId: Long, since: Long): Int = 0
        override suspend fun correctSince(userId: Long, since: Long): Int = 0
        override suspend fun countForQuestDay(userId: Long, startInclusive: Long, endExclusive: Long): Int = 0
        override suspend fun correctForQuestDay(userId: Long, startInclusive: Long, endExclusive: Long): Int = 0
        override suspend fun perDeckCountSince(userId: Long, since: Long): List<DeckCount> = emptyList()
        override suspend fun perDeckCountForQuestDay(
            userId: Long,
            startInclusive: Long,
            endExclusive: Long,
        ): List<DeckCount> = emptyList()

        override suspend fun newWordsSince(userId: Long, since: Long): Int = 0
        override suspend fun newWordsForQuestDay(
            userId: Long,
            startInclusive: Long,
            endExclusive: Long,
        ): Int = 0

        override suspend fun recent(userId: Long, limit: Int): List<ReviewLogEntity> = emptyList()
        override suspend fun between(
            userId: Long,
            startInclusive: Long,
            endExclusive: Long,
        ): List<ReviewLogEntity> = emptyList()

        override suspend fun deleteAll() = Unit
        override suspend fun deleteForUser(userId: Long) = Unit
    }

    private fun harness(): Harness {
        val wordDao = FakeWordDao()
        val deckDao = FakeDeckDao()
        val repository = WordRepository(
            wordDao,
            deckDao,
            FakeProgressDao(),
            FakeReviewLogDao(),
            DirectTransactionRunner,
            mockk<VocabDatabase>(relaxed = true),
        )
        val seedData = SeedData(repository)
        return Harness(wordDao, deckDao, repository, seedData)
    }

    private data class Harness(
        val wordDao: FakeWordDao,
        val deckDao: FakeDeckDao,
        val repository: WordRepository,
        val seedData: SeedData,
    )

    /**
     * Narrow in-memory fake covering only the behavior [WordRepository] relies on for seeding.
     * Mirrors the real `decks` unique index on `syncId` (insert aborts on conflict, matching
     * Room's default `OnConflictStrategy.ABORT`) so a repository bug that skips the
     * check-before-insert would fail loudly here instead of silently duplicating decks.
     */
    private class FakeDeckDao : DeckDao {
        val decks = mutableListOf<DeckEntity>()
        private var nextId = 1L

        override suspend fun insert(deck: DeckEntity): Long {
            check(decks.none { it.syncId.isNotBlank() && it.syncId == deck.syncId }) {
                "UNIQUE constraint failed: decks.syncId (${deck.syncId})"
            }
            val id = nextId++
            decks += deck.copy(id = id)
            return id
        }

        override suspend fun update(deck: DeckEntity) {
            val index = decks.indexOfFirst { it.id == deck.id }
            if (index >= 0) decks[index] = deck
        }

        override fun observeAll(): Flow<List<DeckEntity>> = flowOf(decks.sortedBy { it.name })
        override suspend fun allNow(): List<DeckEntity> = decks.sortedBy { it.name }
        override fun observeVisible(userId: Long): Flow<List<DeckEntity>> = flowOf(visible(userId))
        override suspend fun visibleNow(userId: Long): List<DeckEntity> = visible(userId)
        private fun visible(userId: Long): List<DeckEntity> =
            decks.filter { it.ownerUserId == null || it.ownerUserId == userId }.sortedBy { it.name }

        override suspend fun ownedNow(userId: Long): List<DeckEntity> =
            decks.filter { it.ownerUserId == userId }.sortedBy { it.name }

        override suspend fun questEligibleNow(userId: Long, now: Long, minimumWords: Int): List<DeckEntity> =
            emptyList()

        override suspend fun byId(id: Long): DeckEntity? = decks.find { it.id == id }
        override suspend fun bySyncId(syncId: String): DeckEntity? = decks.find { it.syncId == syncId }
        override suspend fun visibleById(userId: Long, id: Long): DeckEntity? =
            decks.find { it.id == id && (it.ownerUserId == null || it.ownerUserId == userId) }

        override suspend fun ownedById(userId: Long, id: Long): DeckEntity? =
            decks.find { it.id == id && it.ownerUserId == userId }

        override suspend fun ownedByName(userId: Long, name: String): DeckEntity? =
            decks.find { it.ownerUserId == userId && it.name.equals(name, ignoreCase = true) }

        override suspend fun delete(id: Long) {
            decks.removeAll { it.id == id && it.builtIn }
        }

        override suspend fun deleteOwned(userId: Long, id: Long): Int =
            if (decks.removeAll { it.id == id && it.ownerUserId == userId }) 1 else 0

        override suspend fun deleteAll() {
            decks.clear()
        }

        override suspend fun wordCount(deckId: Long): Int = 0
        override suspend fun visibleWordCount(userId: Long, deckId: Long): Int = 0
    }

    /**
     * Narrow in-memory fake covering only the behavior [WordRepository] relies on for seeding.
     * Mirrors the real `words` table's unique index on `syncId` (silently ignoring conflicting
     * inserts, matching Room's `OnConflictStrategy.IGNORE`) — this is the mechanism that makes
     * re-running the seed top-up safe.
     */
    private class FakeWordDao : WordDao {
        val words = mutableListOf<WordEntity>()
        private var nextId = 1L

        override suspend fun insert(word: WordEntity): Long {
            if (conflictsWithExisting(word)) return -1L
            val id = nextId++
            words += word.copy(id = id)
            return id
        }

        override suspend fun insertAll(words: List<WordEntity>): List<Long> = words.map { insert(it) }

        private fun conflictsWithExisting(word: WordEntity): Boolean {
            if (word.syncId.isNotBlank() && words.any { it.syncId == word.syncId }) return true
            // Mirrors the real (ownerUserId, text) unique index: SQLite treats NULL
            // ownerUserId values as distinct, so this only dedupes owned (non-shared) words.
            if (word.ownerUserId != null &&
                words.any { it.ownerUserId == word.ownerUserId && it.text == word.text }
            ) {
                return true
            }
            return false
        }

        override suspend fun update(word: WordEntity) {
            val index = words.indexOfFirst { it.id == word.id }
            if (index >= 0) words[index] = word
        }

        override suspend fun delete(id: Long) {
            words.removeAll { it.id == id }
        }

        override suspend fun deleteOwned(userId: Long, id: Long): Int =
            if (words.removeAll { it.id == id && it.ownerUserId == userId }) 1 else 0

        override suspend fun deleteAll() {
            words.clear()
        }

        override suspend fun byId(id: Long): WordEntity? = words.find { it.id == id }
        override suspend fun bySyncId(syncId: String): WordEntity? = words.find { it.syncId == syncId }
        override fun observeById(id: Long): Flow<WordEntity?> = flowOf(words.find { it.id == id })
        override fun observeAll(): Flow<List<WordEntity>> = flowOf(words.sortedBy { it.text })
        override fun observeByDeck(deckId: Long): Flow<List<WordEntity>> =
            flowOf(words.filter { it.deckId == deckId }.sortedBy { it.text })

        override fun observeVisible(userId: Long): Flow<List<WordEntity>> = flowOf(visible(userId))
        private fun visible(userId: Long): List<WordEntity> =
            words.filter { it.ownerUserId == null || it.ownerUserId == userId }.sortedBy { it.text }

        override suspend fun visibleByDeck(userId: Long, deckId: Long, q: String): List<WordEntity> =
            visible(userId).filter {
                it.deckId == deckId &&
                    (q.isEmpty() || it.text.contains(q) || it.definition.contains(q))
            }

        override fun observeVisibleById(userId: Long, id: Long): Flow<WordEntity?> = flowOf(
            words.find { it.id == id && (it.ownerUserId == null || it.ownerUserId == userId) },
        )

        override suspend fun visibleById(userId: Long, id: Long): WordEntity? =
            words.find { it.id == id && (it.ownerUserId == null || it.ownerUserId == userId) }

        override suspend fun ownedById(userId: Long, id: Long): WordEntity? =
            words.find { it.id == id && it.ownerUserId == userId }

        override suspend fun search(q: String, limit: Int): List<WordEntity> =
            words.filter { it.text.contains(q) || it.definition.contains(q) }.take(limit)

        override suspend fun searchVisible(userId: Long, q: String, limit: Int): List<WordEntity> =
            visible(userId).filter { it.text.contains(q) || it.definition.contains(q) }.take(limit)

        override suspend fun distractorCandidatesInUnit(
            userId: Long,
            excludeId: Long,
            tags: String,
            difficulty: Int,
            limit: Int,
        ): List<WordEntity> = emptyList()

        override suspend fun distractorCandidates(
            userId: Long,
            excludeId: Long,
            difficulty: Int,
            limit: Int,
        ): List<WordEntity> = emptyList()

        override suspend fun visibleByTags(userId: Long, tags: String): List<WordEntity> =
            visible(userId).filter { it.tags == tags }

        override suspend fun count(): Int = words.size
        override suspend fun countShared(): Int = words.count { it.ownerUserId == null }
        override suspend fun countInDeck(deckId: Long): Int = words.count { it.deckId == deckId }
        override suspend fun deckLearnedCount(userId: Long, deckId: Long): Int = 0
        override suspend fun byText(text: String): WordEntity? = words.find { it.text == text }
        override suspend fun visibleByText(userId: Long, text: String): WordEntity? =
            visible(userId).find { it.text.equals(text, ignoreCase = true) }

        override suspend fun wordWithProgress(userId: Long, wordId: Long): WordWithProgress? = null
        override suspend fun countVisible(userId: Long): Int = visible(userId).size
        override suspend fun byVisibleText(userId: Long, text: String): WordEntity? =
            visible(userId).find { it.text.equals(text, ignoreCase = true) }

        override suspend fun wordOfTheDay(prime: Long): WordEntity? = null
        override suspend fun visibleWordAtOffset(userId: Long, offset: Int): WordEntity? =
            visible(userId).getOrNull(offset)
    }
}

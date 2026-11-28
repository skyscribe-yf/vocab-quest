package com.vocablearn.data.seed

import com.vocablearn.data.local.DeckDao
import com.vocablearn.data.local.DeckEntity
import com.vocablearn.data.local.DayCount
import com.vocablearn.data.local.DeckCount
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
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Already-installed devices carry shared seed rows whose headwords were corrupted by the
 * textbook PDF extraction. Because shared words are keyed by `syncId = builtinWord(text)`,
 * shipping a corrected headword alone would insert a second row and leave the malformed one
 * visible forever. Seeding renames those rows in place instead.
 */
class SeedLegacyHeadwordRenameTest {

    @Test
    fun malformedHeadwordIsRenamedInPlaceAndKeepsItsProgress() = runTest {
        val harness = harness()
        val deckId = harness.deck()
        val wordId = harness.word(text = "n.（", deckId = deckId)
        harness.progress(userId = 1L, wordId = wordId, repetitions = 5)
        harness.reviewLog(userId = 1L, wordId = wordId)

        harness.seedData.ensureSeedLibrary()

        val renamed = harness.wordDao.words.single { it.text == "fall" }
        assertEquals(wordId, renamed.id)
        assertEquals(SyncIds.builtinWord("fall"), renamed.syncId)
        assertNull(harness.wordDao.words.find { it.text == "n.（" })
        assertEquals(5, harness.progressDao.rows.single().repetitions)
        assertEquals(wordId, harness.progressDao.rows.single().wordId)
        assertEquals(wordId, harness.reviewLogDao.rows.single().wordId)
    }

    @Test
    fun progressMovesOntoTheSurvivingWordWhenBothRowsExist() = runTest {
        val harness = harness()
        val deckId = harness.deck()
        val survivorId = harness.word(text = "everywhere", deckId = deckId)
        val duplicateId = harness.word(text = "adv., pron. & conj", deckId = deckId)
        harness.progress(userId = 1L, wordId = duplicateId, repetitions = 3)
        harness.progress(userId = 2L, wordId = survivorId, repetitions = 9)
        harness.reviewLog(userId = 1L, wordId = duplicateId)

        harness.seedData.ensureSeedLibrary()

        assertNull(harness.wordDao.words.find { it.text == "adv., pron. & conj" })
        assertNotNull(harness.wordDao.byId(survivorId))
        val byUser = harness.progressDao.rows.associateBy { it.userId }
        assertEquals(survivorId, byUser.getValue(1L).wordId)
        assertEquals(3, byUser.getValue(1L).repetitions)
        assertEquals(9, byUser.getValue(2L).repetitions)
        assertEquals(survivorId, harness.reviewLogDao.rows.single().wordId)
    }

    @Test
    fun caseOnlyCorrectionIsNotTreatedAsADuplicate() = runTest {
        val harness = harness()
        val deckId = harness.deck()
        val wordId = harness.word(text = "thai", deckId = deckId)

        harness.seedData.ensureSeedLibrary()

        assertEquals("Thai", harness.wordDao.byId(wordId)?.text)
        assertEquals(1, harness.wordDao.words.count { it.text.equals("thai", ignoreCase = true) })
    }

    @Test
    fun renamingIsIdempotent() = runTest {
        val harness = harness()
        val deckId = harness.deck()
        val wordId = harness.word(text = "a dv", deckId = deckId)

        harness.seedData.ensureSeedLibrary()
        val afterFirst = harness.wordDao.words.size
        harness.seedData.ensureSeedLibrary()

        assertEquals(afterFirst, harness.wordDao.words.size)
        assertEquals(wordId, harness.wordDao.byId(wordId)?.id)
        assertEquals("adv", harness.wordDao.byId(wordId)?.text)
    }

    @Test
    fun renameMapCoversEveryMalformedHeadword() {
        val renames = ZhejiangGradeSeedWords.legacyHeadwordRenames
        val corpus = SeedData.allSeedWords().map { it.text }.toSet()
        val leakers = renames.keys.filter { it in corpus }
        assertEquals("renamed headwords must not remain in the corpus", emptyList<String>(), leakers)
        val missing = renames.values.filterNot { it in corpus }
        assertEquals("every rename target must exist in the corpus", emptyList<String>(), missing)
    }

    /** Runs the block inline — the fakes hold no real Room transaction. */
    private object DirectTransactionRunner : TrailTransactionRunner {
        override suspend fun <T> inTransaction(block: suspend () -> T): T = block()
    }

    private fun harness(): Harness {
        val wordDao = FakeWordDao()
        val deckDao = FakeDeckDao()
        val progressDao = FakeProgressDao()
        val reviewLogDao = FakeReviewLogDao()
        val repository = WordRepository(
            wordDao,
            deckDao,
            progressDao,
            reviewLogDao,
            DirectTransactionRunner,
            mockk<VocabDatabase>(relaxed = true),
        )
        return Harness(wordDao, deckDao, progressDao, reviewLogDao, SeedData(repository))
    }

    private data class Harness(
        val wordDao: FakeWordDao,
        val deckDao: FakeDeckDao,
        val progressDao: FakeProgressDao,
        val reviewLogDao: FakeReviewLogDao,
        val seedData: SeedData,
    ) {
        suspend fun deck(): Long = deckDao.insert(
            DeckEntity(
                name = "Grade 7 · Zhejiang (Sem 1)",
                builtIn = true,
                syncId = SyncIds.builtinDeck("Grade 7 · Zhejiang (Sem 1)"),
            ),
        )

        suspend fun word(text: String, deckId: Long): Long = wordDao.insert(
            WordEntity(
                text = text,
                definition = "legacy",
                deckId = deckId,
                syncId = SyncIds.builtinWord(text),
            ),
        )

        fun progress(userId: Long, wordId: Long, repetitions: Int) {
            progressDao.rows += UserWordProgressEntity(
                userId = userId,
                wordId = wordId,
                repetitions = repetitions,
            )
        }

        fun reviewLog(userId: Long, wordId: Long) {
            reviewLogDao.rows += ReviewLogEntity(
                userId = userId,
                wordId = wordId,
                reviewedAt = 1L,
                grade = 4,
                correct = true,
            )
        }
    }

    private class FakeDeckDao : DeckDao {
        val decks = mutableListOf<DeckEntity>()
        private var nextId = 1L

        override suspend fun insert(deck: DeckEntity): Long {
            decks.find { it.syncId.isNotBlank() && it.syncId == deck.syncId }?.let { return it.id }
            val id = nextId++
            decks += deck.copy(id = id)
            return id
        }

        override suspend fun update(deck: DeckEntity) {
            val index = decks.indexOfFirst { it.id == deck.id }
            if (index >= 0) decks[index] = deck
        }

        override fun observeAll(): Flow<List<DeckEntity>> = flowOf(decks)
        override suspend fun allNow(): List<DeckEntity> = decks
        override fun observeVisible(userId: Long): Flow<List<DeckEntity>> = flowOf(decks)
        override suspend fun visibleNow(userId: Long): List<DeckEntity> = decks
        override suspend fun ownedNow(userId: Long): List<DeckEntity> = emptyList()
        override suspend fun questEligibleNow(userId: Long, now: Long, minimumWords: Int): List<DeckEntity> =
            emptyList()

        override suspend fun byId(id: Long): DeckEntity? = decks.find { it.id == id }
        override suspend fun bySyncId(syncId: String): DeckEntity? = decks.find { it.syncId == syncId }
        override suspend fun visibleById(userId: Long, id: Long): DeckEntity? = byId(id)
        override suspend fun ownedById(userId: Long, id: Long): DeckEntity? = null
        override suspend fun ownedByName(userId: Long, name: String): DeckEntity? = null
        override suspend fun delete(id: Long) {
            decks.removeAll { it.id == id }
        }

        override suspend fun deleteOwned(userId: Long, id: Long): Int = 0
        override suspend fun deleteAll() {
            decks.clear()
        }

        override suspend fun wordCount(deckId: Long): Int = 0
        override suspend fun visibleWordCount(userId: Long, deckId: Long): Int = 0
    }

    private class FakeWordDao : WordDao {
        val words = mutableListOf<WordEntity>()
        private var nextId = 1L

        override suspend fun insert(word: WordEntity): Long {
            if (word.syncId.isNotBlank() && words.any { it.syncId == word.syncId }) return -1L
            val id = nextId++
            words += word.copy(id = id)
            return id
        }

        override suspend fun insertAll(words: List<WordEntity>): List<Long> = words.map { insert(it) }

        override suspend fun update(word: WordEntity) {
            val index = words.indexOfFirst { it.id == word.id }
            if (index >= 0) words[index] = word
        }

        override suspend fun delete(id: Long) {
            words.removeAll { it.id == id }
        }

        override suspend fun deleteOwned(userId: Long, id: Long): Int = 0
        override suspend fun deleteAll() {
            words.clear()
        }

        override suspend fun byId(id: Long): WordEntity? = words.find { it.id == id }
        override suspend fun bySyncId(syncId: String): WordEntity? = words.find { it.syncId == syncId }
        override fun observeById(id: Long): Flow<WordEntity?> = flowOf(words.find { it.id == id })
        override fun observeAll(): Flow<List<WordEntity>> = flowOf(words)
        override fun observeByDeck(deckId: Long): Flow<List<WordEntity>> = flowOf(words.filter { it.deckId == deckId })
        override fun observeVisible(userId: Long): Flow<List<WordEntity>> = flowOf(words)
        override suspend fun visibleByDeck(userId: Long, deckId: Long, q: String): List<WordEntity> =
            words.filter { it.deckId == deckId }

        override fun observeVisibleById(userId: Long, id: Long): Flow<WordEntity?> = flowOf(words.find { it.id == id })
        override suspend fun visibleById(userId: Long, id: Long): WordEntity? = words.find { it.id == id }
        override suspend fun ownedById(userId: Long, id: Long): WordEntity? = null
        override suspend fun search(q: String, limit: Int): List<WordEntity> = emptyList()
        override suspend fun searchVisible(userId: Long, q: String, limit: Int): List<WordEntity> = emptyList()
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
        override suspend fun visibleByTags(userId: Long, tags: String): List<WordEntity> = emptyList()
        override suspend fun count(): Int = words.size
        override suspend fun countShared(): Int = words.size
        override suspend fun countInDeck(deckId: Long): Int = words.count { it.deckId == deckId }
        override suspend fun deckLearnedCount(userId: Long, deckId: Long): Int = 0
        override suspend fun byText(text: String): WordEntity? = words.find { it.text == text }
        override suspend fun visibleByText(userId: Long, text: String): WordEntity? =
            words.find { it.text.equals(text, ignoreCase = true) }

        override suspend fun wordWithProgress(userId: Long, wordId: Long): WordWithProgress? = null
        override suspend fun countVisible(userId: Long): Int = words.size
        override suspend fun byVisibleText(userId: Long, text: String): WordEntity? =
            words.find { it.text.equals(text, ignoreCase = true) }

        override suspend fun wordOfTheDay(prime: Long): WordEntity? = null
        override suspend fun visibleWordAtOffset(userId: Long, offset: Int): WordEntity? = words.getOrNull(offset)
    }

    private class FakeProgressDao : ProgressDao {
        val rows = mutableListOf<UserWordProgressEntity>()

        override suspend fun reassignWord(fromWordId: Long, toWordId: Long) {
            deleteProgressShadowedBy(toWordId = toWordId, fromWordId = fromWordId)
            moveWordProgress(fromWordId = fromWordId, toWordId = toWordId)
        }

        override suspend fun deleteProgressShadowedBy(toWordId: Long, fromWordId: Long) {
            val survivors = rows.filter { it.wordId == toWordId }.map { it.userId }.toSet()
            rows.removeAll { it.wordId == fromWordId && it.userId in survivors }
        }

        override suspend fun moveWordProgress(fromWordId: Long, toWordId: Long) {
            rows.replaceAll { if (it.wordId == fromWordId) it.copy(wordId = toWordId) else it }
        }

        override suspend fun upsert(progress: UserWordProgressEntity) {
            rows += progress
        }

        override suspend fun upsertAll(progress: List<UserWordProgressEntity>) {
            rows += progress
        }

        override suspend fun get(userId: Long, wordId: Long): UserWordProgressEntity? =
            rows.find { it.userId == userId && it.wordId == wordId }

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
}

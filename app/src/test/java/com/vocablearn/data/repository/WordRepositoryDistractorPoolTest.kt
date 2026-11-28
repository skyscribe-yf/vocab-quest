package com.vocablearn.data.repository

import com.vocablearn.data.local.DeckDao
import com.vocablearn.data.local.ProgressDao
import com.vocablearn.data.local.ReviewLogDao
import com.vocablearn.data.local.VocabDatabase
import com.vocablearn.data.local.WordDao
import com.vocablearn.data.local.WordEntity
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The distractor pool used to be `searchVisible(userId, "", 40)` — the alphabetically first 40
 * words in the whole library. Every multiple-choice question therefore offered the same
 * unrelated options, so a learner could answer by elimination instead of by knowing the word,
 * and the same handful of words appeared in every set.
 */
class WordRepositoryDistractorPoolTest {

    @Test
    fun `same-unit words of similar difficulty are preferred`() = runTest {
        val harness = harness()
        coEvery { harness.wordDao.visibleById(USER_ID, TARGET_ID) } returns target(tags = "grade7,unit5", difficulty = 3)
        coEvery { harness.wordDao.distractorCandidatesInUnit(USER_ID, TARGET_ID, "grade7,unit5", 3, any()) } returns
            listOf(word(1, "camp", "grade7,unit5", 3), word(2, "hike", "grade7,unit5", 3))
        coEvery { harness.wordDao.distractorCandidates(USER_ID, TARGET_ID, 3, any()) } returns
            listOf(word(3, "able", "grade7,unit1", 1))

        val pool = harness.repository.distractorPool(USER_ID, TARGET_ID, limit = 2)

        assertEquals(listOf("camp", "hike"), pool.map { it.text })
    }

    @Test
    fun `a small unit is topped up from the wider library`() = runTest {
        val harness = harness()
        coEvery { harness.wordDao.visibleById(USER_ID, TARGET_ID) } returns target(tags = "grade7,unit5", difficulty = 3)
        coEvery { harness.wordDao.distractorCandidatesInUnit(USER_ID, TARGET_ID, "grade7,unit5", 3, any()) } returns
            listOf(word(1, "camp", "grade7,unit5", 3))
        coEvery { harness.wordDao.distractorCandidates(USER_ID, TARGET_ID, 3, any()) } returns
            listOf(word(1, "camp", "grade7,unit5", 3), word(2, "able", "grade7,unit1", 2))

        val pool = harness.repository.distractorPool(USER_ID, TARGET_ID, limit = 2)

        assertEquals("no duplicates when topping up", listOf("camp", "able"), pool.map { it.text })
    }

    @Test
    fun `the target word never appears among its own distractors`() = runTest {
        val harness = harness()
        coEvery { harness.wordDao.visibleById(USER_ID, TARGET_ID) } returns target(tags = "", difficulty = 3)
        coEvery { harness.wordDao.distractorCandidatesInUnit(any(), any(), any(), any(), any()) } returns emptyList()
        coEvery { harness.wordDao.distractorCandidates(any(), any(), any(), any()) } returns
            listOf(word(TARGET_ID, "target", "", 3), word(2, "other", "", 3))

        val pool = harness.repository.distractorPool(USER_ID, TARGET_ID, limit = 2)

        assertTrue("target must be excluded", pool.none { it.id == TARGET_ID })
    }

    @Test
    fun `a missing target falls back to neutral difficulty without crashing`() = runTest {
        val harness = harness()
        coEvery { harness.wordDao.visibleById(USER_ID, TARGET_ID) } returns null
        coEvery { harness.wordDao.distractorCandidatesInUnit(any(), any(), any(), any(), any()) } returns emptyList()
        coEvery { harness.wordDao.distractorCandidates(any(), any(), any(), any()) } returns listOf(word(2, "other", "", 3))

        val pool = harness.repository.distractorPool(USER_ID, TARGET_ID, limit = 4)

        assertEquals(listOf("other"), pool.map { it.text })
    }

    private fun target(tags: String, difficulty: Int) = WordEntity(
        id = TARGET_ID,
        text = "focus",
        definition = "集中",
        tags = tags,
        difficulty = difficulty,
        deckId = 1L,
    )

    private fun word(id: Long, text: String, tags: String, difficulty: Int) = WordEntity(
        id = id,
        text = text,
        definition = "$text 的释义",
        example = "We use $text here.",
        exampleTranslation = "我们在这里用 $text。",
        tags = tags,
        difficulty = difficulty,
        deckId = 1L,
    )

    private data class Harness(
        val repository: WordRepository,
        val wordDao: WordDao,
    )

    private fun harness(): Harness {
        val wordDao = mockk<WordDao>(relaxed = true)
        val repository = WordRepository(
            wordDao = wordDao,
            deckDao = mockk<DeckDao>(relaxed = true),
            progressDao = mockk<ProgressDao>(relaxed = true),
            reviewLogDao = mockk<ReviewLogDao>(relaxed = true),
            transactionRunner = ImmediateRunner,
            database = mockk<VocabDatabase>(relaxed = true),
        )
        return Harness(repository, wordDao)
    }

    private object ImmediateRunner : TrailTransactionRunner {
        override suspend fun <T> inTransaction(block: suspend () -> T): T = block()
    }

    private companion object {
        const val USER_ID = 1L
        const val TARGET_ID = 99L
    }
}

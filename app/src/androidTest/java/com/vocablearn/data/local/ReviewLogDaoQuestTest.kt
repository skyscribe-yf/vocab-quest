package com.vocablearn.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReviewLogDaoQuestTest {

    private lateinit var database: VocabDatabase
    private lateinit var reviewLogDao: ReviewLogDao

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            VocabDatabase::class.java,
        ).build()
        reviewLogDao = database.reviewLogDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun questAggregatesAreScopedByUserAndUseFirstEverReview() = runBlocking {
        val userDao = database.userDao()
        val deckDao = database.deckDao()
        val wordDao = database.wordDao()
        val userOne = userDao.insert(UserEntity(name = "One", avatarSeed = "one"))
        val userTwo = userDao.insert(UserEntity(name = "Two", avatarSeed = "two"))
        val science = deckDao.insert(DeckEntity(name = "Science"))
        val life = deckDao.insert(DeckEntity(name = "Daily Life"))
        val oldScienceWord = wordDao.insert(
            WordEntity(text = "orbit", definition = "A path", deckId = science),
        )
        val newScienceWord = wordDao.insert(
            WordEntity(text = "molecule", definition = "A particle", deckId = science),
        )
        val newLifeWord = wordDao.insert(
            WordEntity(text = "schedule", definition = "A plan", deckId = life),
        )
        val since = 1_000L

        reviewLogDao.insert(log(userOne, oldScienceWord, reviewedAt = 500L, correct = true))
        reviewLogDao.insert(log(userOne, oldScienceWord, reviewedAt = 1_100L, correct = false))
        reviewLogDao.insert(log(userOne, newScienceWord, reviewedAt = 1_200L, correct = true))
        reviewLogDao.insert(log(userOne, newLifeWord, reviewedAt = since, correct = true))
        reviewLogDao.insert(log(userOne, newLifeWord, reviewedAt = 1_300L, correct = true))
        reviewLogDao.insert(log(userTwo, newScienceWord, reviewedAt = 1_400L, correct = true))

        assertEquals(4, reviewLogDao.countSince(userOne, since))
        assertEquals(3, reviewLogDao.correctSince(userOne, since))
        assertEquals(2, reviewLogDao.newWordsSince(userOne, since))
        assertEquals(
            mapOf(science to 2, life to 2),
            reviewLogDao.perDeckCountSince(userOne, since)
                .associate { it.deckId to it.cnt },
        )
        assertEquals(1, reviewLogDao.newWordsSince(userTwo, since))
    }

    @Test
    fun questDayAggregatesIncludeStartAndExcludeEnd() = runBlocking {
        val userDao = database.userDao()
        val deckDao = database.deckDao()
        val wordDao = database.wordDao()
        val userOne = userDao.insert(UserEntity(name = "One", avatarSeed = "one"))
        val userTwo = userDao.insert(UserEntity(name = "Two", avatarSeed = "two"))
        val science = deckDao.insert(DeckEntity(name = "Science"))
        val life = deckDao.insert(DeckEntity(name = "Daily Life"))
        val oldScienceWord = wordDao.insert(
            WordEntity(text = "orbit", definition = "A path", deckId = science),
        )
        val newScienceWord = wordDao.insert(
            WordEntity(text = "molecule", definition = "A particle", deckId = science),
        )
        val newLifeWord = wordDao.insert(
            WordEntity(text = "schedule", definition = "A plan", deckId = life),
        )
        val endOnlyWord = wordDao.insert(
            WordEntity(text = "boundary", definition = "An edge", deckId = life),
        )
        val startInclusive = 1_000L
        val endExclusive = 2_000L

        reviewLogDao.insert(log(userOne, oldScienceWord, 999L, correct = true))
        reviewLogDao.insert(log(userOne, oldScienceWord, 1_100L, correct = false))
        reviewLogDao.insert(log(userOne, newScienceWord, startInclusive, correct = true))
        reviewLogDao.insert(log(userOne, newLifeWord, 1_999L, correct = true))
        reviewLogDao.insert(log(userOne, endOnlyWord, endExclusive, correct = true))
        reviewLogDao.insert(log(userTwo, newScienceWord, 1_500L, correct = true))

        assertEquals(
            3,
            reviewLogDao.countForQuestDay(userOne, startInclusive, endExclusive),
        )
        assertEquals(
            2,
            reviewLogDao.correctForQuestDay(userOne, startInclusive, endExclusive),
        )
        assertEquals(
            2,
            reviewLogDao.newWordsForQuestDay(userOne, startInclusive, endExclusive),
        )
        assertEquals(
            mapOf(science to 2, life to 1),
            reviewLogDao.perDeckCountForQuestDay(userOne, startInclusive, endExclusive)
                .associate { it.deckId to it.cnt },
        )
    }

    @Test
    fun betweenIncludesStartExcludesEndAndScopesByUser() = runBlocking {
        val userDao = database.userDao()
        val wordDao = database.wordDao()
        val userOne = userDao.insert(UserEntity(name = "One", avatarSeed = "one"))
        val userTwo = userDao.insert(UserEntity(name = "Two", avatarSeed = "two"))
        val word = wordDao.insert(WordEntity(text = "orbit", definition = "A path"))
        val startInclusive = 1_000L
        val endExclusive = 2_000L

        reviewLogDao.insert(log(userOne, word, 999L, correct = true))
        reviewLogDao.insert(log(userOne, word, startInclusive, correct = true))
        reviewLogDao.insert(log(userOne, word, 1_500L, correct = false))
        reviewLogDao.insert(log(userOne, word, endExclusive, correct = true))
        reviewLogDao.insert(log(userTwo, word, 1_500L, correct = true))

        val rows = reviewLogDao.between(userOne, startInclusive, endExclusive)
        assertEquals(2, rows.size)
        assertEquals(listOf(startInclusive, 1_500L), rows.map { it.reviewedAt })
        assertTrue(rows.all { it.userId == userOne })
    }

    private fun log(
        userId: Long,
        wordId: Long,
        reviewedAt: Long,
        correct: Boolean,
    ) = ReviewLogEntity(
        userId = userId,
        wordId = wordId,
        reviewedAt = reviewedAt,
        grade = if (correct) 4 else 0,
        correct = correct,
    )
}

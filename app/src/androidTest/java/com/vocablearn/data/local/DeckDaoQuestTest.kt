package com.vocablearn.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vocablearn.domain.quest.DailyQuestGenerator
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeckDaoQuestTest {

    private lateinit var database: VocabDatabase

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            VocabDatabase::class.java,
        ).build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun eligibleDecksUsePerUserActionableWordsAndStableOrdering() = runBlocking {
        val userDao = database.userDao()
        val deckDao = database.deckDao()
        val wordDao = database.wordDao()
        val progressDao = database.progressDao()
        val learner = userDao.insert(UserEntity(name = "Learner", avatarSeed = "learner"))
        val sibling = userDao.insert(UserEntity(name = "Sibling", avatarSeed = "sibling"))
        val now = 10_000L
        val target = DailyQuestGenerator.DECK_FOCUS_TARGET
        val unseen = deckDao.insert(DeckEntity(name = "Alpha"))
        val tooSmall = deckDao.insert(DeckEntity(name = "Below"))
        val notDue = deckDao.insert(DeckEntity(name = "Hidden"))
        val due = deckDao.insert(DeckEntity(name = "Same"))
        val otherUserOnly = deckDao.insert(DeckEntity(name = "Same"))
        insertWords(wordDao, unseen, "unseen", target)
        insertWords(wordDao, tooSmall, "small", target - 1)
        insertWords(wordDao, notDue, "not-due", target).forEach { wordId ->
            progressDao.upsert(progress(learner, wordId, dueAt = now + 1))
        }
        insertWords(wordDao, due, "due", target).forEach { wordId ->
            progressDao.upsert(progress(learner, wordId, dueAt = now))
        }
        insertWords(wordDao, otherUserOnly, "sibling", target).forEach { wordId ->
            progressDao.upsert(progress(sibling, wordId, dueAt = now + 1))
        }

        val eligible = deckDao.questEligibleNow(
            userId = learner,
            now = now,
            minimumWords = target,
        )

        assertEquals(listOf(unseen, due, otherUserOnly), eligible.map { it.id })
    }

    private suspend fun insertWords(
        wordDao: WordDao,
        deckId: Long,
        prefix: String,
        count: Int,
    ): List<Long> = buildList {
        repeat(count) { index ->
            add(
                wordDao.insert(
                    WordEntity(
                        text = "$prefix-$index",
                        definition = "Definition",
                        deckId = deckId,
                    ),
                ),
            )
        }
    }

    private fun progress(
        userId: Long,
        wordId: Long,
        dueAt: Long,
    ) = UserWordProgressEntity(
        userId = userId,
        wordId = wordId,
        state = UserWordProgressEntity.STATE_REVIEW,
        dueAt = dueAt,
    )
}

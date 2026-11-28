package com.vocablearn.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WordDaoDeckBrowseTest {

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
    fun visibleByDeckReturnsTheWholeDeckWithoutTruncation() = runBlocking {
        val learner = database.userDao().insert(UserEntity(name = "Learner", avatarSeed = "fox"))
        val deck = database.deckDao().insert(DeckEntity(name = "Grade 8", builtIn = true))
        val otherDeck = database.deckDao().insert(DeckEntity(name = "Grade 7", builtIn = true))
        val deckWordIds = (1..120).map { index ->
            database.wordDao().insert(
                WordEntity(text = "deck-$index", definition = "Definition", deckId = deck),
            )
        }
        database.wordDao().insert(
            WordEntity(text = "elsewhere", definition = "Definition", deckId = otherDeck),
        )

        val ids = database.wordDao().visibleByDeck(learner, deck, "").map { it.id }

        assertEquals(120, ids.size)
        assertEquals(deckWordIds.sorted(), ids.sorted())
    }

    @Test
    fun visibleByDeckHidesSiblingWordsAndAppliesTheFreeTextFilter() = runBlocking {
        val learner = database.userDao().insert(UserEntity(name = "Learner", avatarSeed = "fox"))
        val sibling = database.userDao().insert(UserEntity(name = "Sibling", avatarSeed = "owl"))
        val sharedDeck = database.deckDao().insert(DeckEntity(name = "Shared", builtIn = true))
        val sharedMatch = database.wordDao().insert(
            WordEntity(text = "orbit", definition = "A curved path", deckId = sharedDeck),
        )
        database.wordDao().insert(
            WordEntity(text = "comet", definition = "An icy body", deckId = sharedDeck),
        )
        val siblingDeck = database.deckDao().insert(
            DeckEntity(name = "Scans", ownerUserId = sibling),
        )
        database.wordDao().insert(
            WordEntity(
                text = "orbit",
                definition = "Sibling copy",
                deckId = siblingDeck,
                ownerUserId = sibling,
            ),
        )

        assertEquals(
            listOf(sharedMatch),
            database.wordDao().visibleByDeck(learner, sharedDeck, "orbit").map { it.id },
        )
        assertEquals(2, database.wordDao().visibleByDeck(learner, sharedDeck, "").size)
        assertEquals(
            emptyList<Long>(),
            database.wordDao().visibleByDeck(learner, siblingDeck, "").map { it.id },
        )
    }

    @Test
    fun deckLearnedCountScopesToTheDeckAndTheLearner() = runBlocking {
        val learner = database.userDao().insert(UserEntity(name = "Learner", avatarSeed = "fox"))
        val sibling = database.userDao().insert(UserEntity(name = "Sibling", avatarSeed = "owl"))
        val deck = database.deckDao().insert(DeckEntity(name = "Grade 8", builtIn = true))
        val otherDeck = database.deckDao().insert(DeckEntity(name = "Grade 7", builtIn = true))
        val first = database.wordDao().insert(
            WordEntity(text = "orbit", definition = "A curved path", deckId = deck),
        )
        val second = database.wordDao().insert(
            WordEntity(text = "comet", definition = "An icy body", deckId = deck),
        )
        val elsewhere = database.wordDao().insert(
            WordEntity(text = "greet", definition = "打招呼", deckId = otherDeck),
        )
        database.progressDao().upsert(UserWordProgressEntity(userId = learner, wordId = first))
        database.progressDao().upsert(UserWordProgressEntity(userId = learner, wordId = second))
        database.progressDao().upsert(UserWordProgressEntity(userId = sibling, wordId = second))
        database.progressDao().upsert(UserWordProgressEntity(userId = sibling, wordId = elsewhere))

        assertEquals(2, database.wordDao().deckLearnedCount(learner, deck))
        assertEquals(0, database.wordDao().deckLearnedCount(learner, otherDeck))
        assertEquals(2, database.progressDao().learnedCount(sibling))
        assertEquals(1, database.wordDao().deckLearnedCount(sibling, otherDeck))
    }
}

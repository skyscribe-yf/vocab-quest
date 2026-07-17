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
class CustomVocabularyDaoTest {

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
    fun visibleLibraryContainsSharedAndOwnedContentOnly() = runBlocking {
        val learner = database.userDao().insert(UserEntity(name = "Learner", avatarSeed = "fox"))
        val sibling = database.userDao().insert(UserEntity(name = "Sibling", avatarSeed = "owl"))
        val sharedDeck = database.deckDao().insert(DeckEntity(name = "Shared", builtIn = true))
        val learnerDeck = database.deckDao().insert(
            DeckEntity(name = "My Scans", ownerUserId = learner),
        )
        val siblingDeck = database.deckDao().insert(
            DeckEntity(name = "My Scans", ownerUserId = sibling),
        )
        val sharedWord = database.wordDao().insert(
            WordEntity(text = "shared", definition = "For everyone", deckId = sharedDeck),
        )
        val learnerWord = database.wordDao().insert(
            WordEntity(
                text = "private",
                definition = "Learner only",
                deckId = learnerDeck,
                ownerUserId = learner,
            ),
        )
        database.wordDao().insert(
            WordEntity(
                text = "private",
                definition = "Sibling only",
                deckId = siblingDeck,
                ownerUserId = sibling,
            ),
        )

        assertEquals(
            listOf(sharedDeck, learnerDeck),
            database.deckDao().visibleNow(learner).map { it.id }.sorted(),
        )
        assertEquals(
            listOf(sharedWord, learnerWord),
            database.wordDao().searchVisible(learner, "", 50).map { it.id }.sorted(),
        )
        assertEquals(
            listOf(sharedWord, learnerWord),
            database.progressDao().newQueue(learner, 10).map { it.wordId }.sorted(),
        )
    }

    @Test
    fun differentLearnersCanOwnTheSameSpelling() = runBlocking {
        val first = database.userDao().insert(UserEntity(name = "One", avatarSeed = "one"))
        val second = database.userDao().insert(UserEntity(name = "Two", avatarSeed = "two"))
        val firstDeck = database.deckDao().insert(DeckEntity(name = "Scans", ownerUserId = first))
        val secondDeck = database.deckDao().insert(DeckEntity(name = "Scans", ownerUserId = second))

        val firstWord = database.wordDao().insert(
            WordEntity(
                text = "orbit",
                definition = "First meaning",
                deckId = firstDeck,
                ownerUserId = first,
            ),
        )
        val secondWord = database.wordDao().insert(
            WordEntity(
                text = "orbit",
                definition = "Second meaning",
                deckId = secondDeck,
                ownerUserId = second,
            ),
        )

        assertTrue(firstWord > 0)
        assertTrue(secondWord > 0)
    }

    @Test
    fun deletingLearnerCascadesOwnedContentButKeepsSharedLibrary() = runBlocking {
        val learner = database.userDao().insert(UserEntity(name = "Learner", avatarSeed = "fox"))
        val sharedDeck = database.deckDao().insert(DeckEntity(name = "Shared", builtIn = true))
        val ownedDeck = database.deckDao().insert(
            DeckEntity(name = "My Scans", ownerUserId = learner),
        )
        val sharedWord = database.wordDao().insert(
            WordEntity(text = "shared", definition = "For everyone", deckId = sharedDeck),
        )
        val ownedWord = database.wordDao().insert(
            WordEntity(
                text = "private",
                definition = "Learner only",
                deckId = ownedDeck,
                ownerUserId = learner,
            ),
        )

        database.userDao().delete(learner)

        assertEquals(null, database.deckDao().byId(ownedDeck))
        assertEquals(null, database.wordDao().byId(ownedWord))
        assertTrue(database.deckDao().byId(sharedDeck) != null)
        assertTrue(database.wordDao().byId(sharedWord) != null)
    }
}

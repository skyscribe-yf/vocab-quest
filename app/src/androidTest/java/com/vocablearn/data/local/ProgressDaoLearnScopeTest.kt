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
class ProgressDaoLearnScopeTest {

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
    fun newQueueByTagsReturnsOnlyThatUnitsUnseenSharedWords() = runBlocking {
        val user = database.userDao().insert(UserEntity(name = "Kid", avatarSeed = "fox"))
        val deck = database.deckDao().insert(DeckEntity(name = "G7", builtIn = true))
        val unit1 = database.wordDao().insert(
            WordEntity(text = "greet", definition = "招呼", tags = "grade7,starter1", deckId = deck),
        )
        database.wordDao().insert(
            WordEntity(text = "bottle", definition = "瓶子", tags = "grade7,starter2", deckId = deck),
        )
        val ownedDeck = database.deckDao().insert(DeckEntity(name = "Mine", ownerUserId = user))
        database.wordDao().insert(
            WordEntity(text = "private", definition = "mine", deckId = ownedDeck, ownerUserId = user),
        )

        val ids = database.progressDao().newQueueByTags(user, "grade7,starter1", 10).map { it.wordId }
        assertEquals(listOf(unit1), ids)
        assertEquals(1, database.progressDao().newCountByTags(user, "grade7,starter1"))
    }

    @Test
    fun newQueueOwnedExcludesSiblingAndShared() = runBlocking {
        val learner = database.userDao().insert(UserEntity(name = "A", avatarSeed = "a"))
        val sibling = database.userDao().insert(UserEntity(name = "B", avatarSeed = "b"))
        val sharedDeck = database.deckDao().insert(DeckEntity(name = "Shared", builtIn = true))
        database.wordDao().insert(WordEntity(text = "shared", definition = "x", deckId = sharedDeck))
        val mine = database.deckDao().insert(DeckEntity(name = "Mine", ownerUserId = learner))
        val mineWord = database.wordDao().insert(
            WordEntity(text = "scan", definition = "y", deckId = mine, ownerUserId = learner),
        )
        val theirs = database.deckDao().insert(DeckEntity(name = "Mine", ownerUserId = sibling))
        database.wordDao().insert(
            WordEntity(text = "scan", definition = "z", deckId = theirs, ownerUserId = sibling),
        )
        val ids = database.progressDao().newQueueOwned(learner, 10).map { it.wordId }
        assertEquals(listOf(mineWord), ids)
        assertEquals(1, database.progressDao().newCountOwned(learner))
        assertEquals(1, database.progressDao().newCountOwned(sibling))
    }
}

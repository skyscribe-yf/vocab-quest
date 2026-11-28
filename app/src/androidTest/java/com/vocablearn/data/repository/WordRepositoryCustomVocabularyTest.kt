package com.vocablearn.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vocablearn.data.local.ActiveTrailEntity
import com.vocablearn.data.local.ActiveTrailStepEntity
import com.vocablearn.data.local.DeckEntity
import com.vocablearn.data.local.UserEntity
import com.vocablearn.data.local.VocabDatabase
import com.vocablearn.data.local.WordEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WordRepositoryCustomVocabularyTest {

    private lateinit var database: VocabDatabase
    private lateinit var repository: WordRepository

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            VocabDatabase::class.java,
        ).build()
        repository = WordRepository(
            database.wordDao(),
            database.deckDao(),
            database.progressDao(),
            database.reviewLogDao(),
            RoomTrailTransactionRunner(database),
            database,
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun batchSaveReusesVisibleWordAndOwnsNewContent() = runBlocking {
        val learner = database.userDao().insert(UserEntity(name = "Learner", avatarSeed = "fox"))
        val sharedDeck = database.deckDao().insert(DeckEntity(name = "Built in", builtIn = true))
        val sharedWord = database.wordDao().insert(
            WordEntity(text = "orbit", definition = "A path", deckId = sharedDeck),
        )

        val result = repository.saveCustomWords(
            userId = learner,
            drafts = listOf(
                CustomWordDraft(text = " Orbit ", definition = "Duplicate"),
                CustomWordDraft(text = " Comet ", definition = " An icy space object "),
            ),
            existingDeckId = null,
            newDeckName = "My Scans",
            source = "scan",
        )

        assertEquals(2, result.outcomes.size)
        assertEquals(sharedWord, (result.outcomes[0] as CustomWordWriteOutcome.Reused).wordId)
        val created = result.outcomes[1] as CustomWordWriteOutcome.Created
        val saved = database.wordDao().byId(created.wordId)
        assertEquals("comet", saved?.text)
        assertEquals("An icy space object", saved?.definition)
        assertEquals(learner, saved?.ownerUserId)
        assertEquals(learner, database.deckDao().byId(result.deckId!!)?.ownerUserId)
    }

    @Test
    fun anotherLearnerCanOwnSameSpellingButCannotMutateIt() = runBlocking {
        val learner = database.userDao().insert(UserEntity(name = "Learner", avatarSeed = "fox"))
        val sibling = database.userDao().insert(UserEntity(name = "Sibling", avatarSeed = "owl"))
        val first = repository.saveCustomWords(
            userId = learner,
            drafts = listOf(CustomWordDraft(text = "comet", definition = "First")),
            newDeckName = "Scans",
            source = "scan",
        )
        val firstId = (first.outcomes.single() as CustomWordWriteOutcome.Created).wordId

        val siblingSave = repository.saveCustomWords(
            userId = sibling,
            drafts = listOf(CustomWordDraft(text = "comet", definition = "Second")),
            newDeckName = "Scans",
            source = "scan",
        )
        assertTrue(siblingSave.outcomes.single() is CustomWordWriteOutcome.Created)

        val forbiddenUpdate = repository.updateCustomWord(
                userId = sibling,
                wordId = firstId,
                deckId = siblingSave.deckId!!,
                draft = CustomWordDraft(text = "stolen", definition = "Stolen"),
            )
        assertTrue(forbiddenUpdate is CustomWordWriteOutcome.Forbidden)
        assertEquals(
            "stolen",
            (forbiddenUpdate as CustomWordWriteOutcome.Forbidden).text,
        )
        assertTrue(repository.deleteCustomWord(sibling, firstId) is CustomWordWriteOutcome.Forbidden)
    }

    @Test
    fun ownedDeckMustBeEmptyBeforeRenameAndDeleteMaintenanceCompletes() = runBlocking {
        val learner = database.userDao().insert(UserEntity(name = "Learner", avatarSeed = "fox"))
        val saved = repository.saveCustomWords(
            userId = learner,
            drafts = listOf(CustomWordDraft(text = "comet", definition = "An icy object")),
            newDeckName = "Scans",
            source = "scan",
        )
        val wordId = (saved.outcomes.single() as CustomWordWriteOutcome.Created).wordId
        val deckId = requireNotNull(saved.deckId)

        assertTrue(
            repository.deleteCustomDeck(learner, deckId) is CustomDeckWriteOutcome.Invalid,
        )
        assertTrue(
            repository.renameCustomDeck(learner, deckId, "Space") is
                CustomDeckWriteOutcome.Updated,
        )
        repository.deleteCustomWord(learner, wordId)
        assertTrue(
            repository.deleteCustomDeck(learner, deckId) is CustomDeckWriteOutcome.Deleted,
        )
        assertEquals(null, database.deckDao().byId(deckId))
    }

    @Test
    fun deletingCustomWordInvalidatesActiveTrailThatReferencesIt() = runBlocking {
        val learner = database.userDao().insert(UserEntity(name = "Learner", avatarSeed = "fox"))
        val saved = repository.saveCustomWords(
            userId = learner,
            drafts = listOf(CustomWordDraft(text = "comet", definition = "An icy object")),
            newDeckName = "Scans",
            source = "scan",
        )
        val wordId = (saved.outcomes.single() as CustomWordWriteOutcome.Created).wordId
        database.trailDao().insertTrail(
            ActiveTrailEntity(
                userId = learner,
                islandId = "definition_dock",
                phase = "QUESTION",
                createdAt = 1L,
                updatedAt = 1L,
                sessionKey = "trail",
            ),
            listOf(
                ActiveTrailStepEntity(
                    userId = learner,
                    position = 0,
                    wordId = wordId,
                    questionJson = "{}",
                ),
            ),
        )

        repository.deleteCustomWord(learner, wordId)

        assertEquals(null, database.trailDao().activeTrail(learner))
    }
}

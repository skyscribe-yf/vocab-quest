package com.vocablearn.ui.explore

import com.vocablearn.data.local.DeckEntity
import com.vocablearn.data.local.WordEntity
import com.vocablearn.data.repository.CustomWordWriteOutcome
import com.vocablearn.data.repository.WordRepository
import com.vocablearn.testutil.fakeAppContext
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WordDetailViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `owner can edit a custom word`() = runTest(dispatcher) {
        val repository = mockk<WordRepository>()
        val word = customWord()
        val deck = DeckEntity(id = DECK_ID, name = "My Scans", ownerUserId = USER_ID)
        coEvery { repository.ownedDecks(USER_ID) } returns listOf(deck)
        io.mockk.every { repository.observeWord(USER_ID, WORD_ID) } returns flowOf(word)
        coEvery {
            repository.updateCustomWord(USER_ID, WORD_ID, DECK_ID, any())
        } returns CustomWordWriteOutcome.Updated("comet", WORD_ID)
        val viewModel = WordDetailViewModel(repository, fakeAppContext())

        viewModel.load(USER_ID, WORD_ID)
        advanceUntilIdle()
        assertTrue(viewModel.state.value.canEdit)
        viewModel.beginEdit()
        viewModel.updateDraft(viewModel.state.value.draft!!.copy(definition = "A bright icy object"))
        viewModel.saveEdit(USER_ID)
        advanceUntilIdle()

        assertFalse(viewModel.state.value.editing)
        assertEquals("Word updated", viewModel.state.value.message)
        coVerify(exactly = 1) {
            repository.updateCustomWord(USER_ID, WORD_ID, DECK_ID, any())
        }
    }

    @Test
    fun `shared words remain read only`() = runTest(dispatcher) {
        val repository = mockk<WordRepository>()
        io.mockk.every {
            repository.observeWord(USER_ID, WORD_ID)
        } returns flowOf(customWord().copy(ownerUserId = null))
        coEvery { repository.ownedDecks(USER_ID) } returns emptyList()
        val viewModel = WordDetailViewModel(repository, fakeAppContext())

        viewModel.load(USER_ID, WORD_ID)
        advanceUntilIdle()
        viewModel.beginEdit()
        viewModel.deleteWord(USER_ID)
        advanceUntilIdle()

        assertFalse(viewModel.state.value.canEdit)
        assertFalse(viewModel.state.value.editing)
        coVerify(exactly = 0) { repository.deleteCustomWord(any(), any()) }
    }

    @Test
    fun `switching learner clears private detail and cancels stale updates`() = runTest(dispatcher) {
        val repository = mockk<WordRepository>()
        val firstWords = MutableSharedFlow<WordEntity?>()
        val secondWords = MutableSharedFlow<WordEntity?>()
        io.mockk.every { repository.observeWord(USER_ID, WORD_ID) } returns firstWords
        io.mockk.every { repository.observeWord(8L, WORD_ID) } returns secondWords
        coEvery { repository.ownedDecks(any()) } returns emptyList()
        val viewModel = WordDetailViewModel(repository, fakeAppContext())

        viewModel.load(USER_ID, WORD_ID)
        runCurrent()
        firstWords.emit(customWord())
        advanceUntilIdle()
        viewModel.load(8L, WORD_ID)
        runCurrent()

        assertTrue(viewModel.state.value.loading)
        assertEquals(null, viewModel.state.value.word)
        firstWords.emit(customWord().copy(definition = "Stale"))
        secondWords.emit(null)
        advanceUntilIdle()
        assertEquals(null, viewModel.state.value.word)
    }

    @Test
    fun `stale delete completion cannot close the next learners detail`() = runTest(dispatcher) {
        val repository = mockk<WordRepository>()
        val deletion = CompletableDeferred<CustomWordWriteOutcome>()
        io.mockk.every {
            repository.observeWord(USER_ID, WORD_ID)
        } returns flowOf(customWord())
        io.mockk.every {
            repository.observeWord(8L, WORD_ID)
        } returns flowOf(null)
        coEvery { repository.ownedDecks(any()) } returns emptyList()
        coEvery { repository.deleteCustomWord(USER_ID, WORD_ID) } coAnswers {
            deletion.await()
        }
        val viewModel = WordDetailViewModel(repository, fakeAppContext())

        viewModel.load(USER_ID, WORD_ID)
        advanceUntilIdle()
        viewModel.deleteWord(USER_ID)
        runCurrent()
        viewModel.load(8L, WORD_ID)
        runCurrent()
        deletion.complete(CustomWordWriteOutcome.Deleted("comet", WORD_ID))
        advanceUntilIdle()

        assertFalse(viewModel.state.value.deleted)
        assertEquals(null, viewModel.state.value.word)
    }

    private fun customWord() = WordEntity(
        id = WORD_ID,
        text = "comet",
        definition = "An icy object",
        deckId = DECK_ID,
        source = "scan",
        ownerUserId = USER_ID,
    )

    private companion object {
        const val USER_ID = 7L
        const val WORD_ID = 9L
        const val DECK_ID = 4L
    }
}

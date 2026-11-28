package com.vocablearn.ui.explore

import com.vocablearn.data.SettingsManager
import com.vocablearn.data.local.DeckEntity
import com.vocablearn.data.local.WordEntity
import com.vocablearn.data.repository.WordRepository
import com.vocablearn.domain.curriculum.UnitCatalog
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExploreViewModelTest {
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
    fun `switching learners cancels the previous library collector`() = runTest(dispatcher) {
        val firstDecks = MutableSharedFlow<List<DeckEntity>>()
        val secondDecks = MutableSharedFlow<List<DeckEntity>>()
        val words = mockk<WordRepository>()
        val settings = mockk<SettingsManager>()
        every { words.observeDecks(FIRST_USER) } returns firstDecks
        every { words.observeDecks(SECOND_USER) } returns secondDecks
        coEvery { words.deckWordCount(any(), any()) } returns 0
        coEvery { words.deckLearnedCount(any(), any()) } returns 0
        coEvery { words.wordOfTheDay(any()) } returns null
        coEvery { words.search(any(), any(), any()) } returns emptyList()
        coEvery { settings.currentUnitIdNow(FIRST_USER) } returns UnitCatalog.DEFAULT_ID
        coEvery { settings.currentUnitIdNow(SECOND_USER) } returns UnitCatalog.DEFAULT_ID
        val viewModel = ExploreViewModel(words, settings)

        viewModel.load(FIRST_USER)
        runCurrent()
        firstDecks.emit(listOf(DeckEntity(id = 1L, name = "First")))
        advanceUntilIdle()
        viewModel.load(SECOND_USER)
        runCurrent()
        secondDecks.emit(listOf(DeckEntity(id = 2L, name = "Second")))
        advanceUntilIdle()
        firstDecks.emit(listOf(DeckEntity(id = 3L, name = "Stale first")))
        advanceUntilIdle()

        assertEquals(listOf("Second"), viewModel.state.value.decks.map { it.name })
    }

    /**
     * Regression: deck browsing used to take the global 50-word search slice and filter it by
     * deck, so a deck of hundreds showed only the words that happened to sort first globally.
     * The learned count used to be one global number reported for every deck.
     */
    @Test
    fun `deck browsing is deck scoped and reports per-deck learned counts`() = runTest(dispatcher) {
        val words = mockk<WordRepository>()
        val settings = mockk<SettingsManager>()
        val decks = MutableSharedFlow<List<DeckEntity>>()
        val grade8 = DeckEntity(id = DECK_ID, name = "Grade 8", builtIn = true)
        val grade7 = DeckEntity(id = OTHER_DECK_ID, name = "Grade 7", builtIn = true)
        val deckWords = (1..60).map { index ->
            WordEntity(id = index.toLong(), text = "deck-$index", definition = "d", deckId = DECK_ID)
        }
        val globalSlice = (1..50).map { index ->
            WordEntity(
                id = 1000L + index,
                text = "global-$index",
                definition = "g",
                deckId = OTHER_DECK_ID,
            )
        }
        every { words.observeDecks(USER_ID) } returns decks
        coEvery { words.deckWordCount(USER_ID, DECK_ID) } returns 526
        coEvery { words.deckWordCount(USER_ID, OTHER_DECK_ID) } returns 444
        coEvery { words.deckLearnedCount(USER_ID, DECK_ID) } returns 23
        coEvery { words.deckLearnedCount(USER_ID, OTHER_DECK_ID) } returns 400
        coEvery { words.wordOfTheDay(USER_ID) } returns null
        coEvery { words.search(USER_ID, any(), any()) } returns globalSlice
        coEvery { words.deckWords(USER_ID, DECK_ID, "") } returns deckWords
        coEvery { settings.currentUnitIdNow(USER_ID) } returns UnitCatalog.DEFAULT_ID
        val viewModel = ExploreViewModel(words, settings)

        viewModel.load(USER_ID)
        runCurrent()
        decks.emit(listOf(grade8, grade7))
        advanceUntilIdle()

        assertEquals(
            listOf(23, 400),
            viewModel.state.value.decksWithProgress.map { it.learnedCount },
        )
        assertEquals(globalSlice, viewModel.state.value.searchResults)

        viewModel.selectDeck(DECK_ID)
        advanceUntilIdle()

        assertEquals(deckWords, viewModel.state.value.searchResults)

        decks.emit(listOf(grade8, grade7))
        advanceUntilIdle()

        assertEquals(deckWords, viewModel.state.value.searchResults)
    }

    private companion object {
        const val FIRST_USER = 1L
        const val SECOND_USER = 2L
        const val USER_ID = 7L
        const val DECK_ID = 11L
        const val OTHER_DECK_ID = 12L
    }
}

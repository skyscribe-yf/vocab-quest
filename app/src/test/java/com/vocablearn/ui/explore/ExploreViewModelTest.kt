package com.vocablearn.ui.explore

import com.vocablearn.data.SettingsManager
import com.vocablearn.data.local.DeckEntity
import com.vocablearn.data.repository.ReviewRepository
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
        val reviews = mockk<ReviewRepository>()
        val settings = mockk<SettingsManager>()
        every { words.observeDecks(FIRST_USER) } returns firstDecks
        every { words.observeDecks(SECOND_USER) } returns secondDecks
        coEvery { words.deckWordCount(any(), any()) } returns 0
        coEvery { reviews.learnedCount(any()) } returns 0
        coEvery { words.wordOfTheDay(any()) } returns null
        coEvery { words.search(any(), any(), any()) } returns emptyList()
        coEvery { settings.currentUnitIdNow(FIRST_USER) } returns UnitCatalog.DEFAULT_ID
        coEvery { settings.currentUnitIdNow(SECOND_USER) } returns UnitCatalog.DEFAULT_ID
        val viewModel = ExploreViewModel(words, reviews, settings)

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

    private companion object {
        const val FIRST_USER = 1L
        const val SECOND_USER = 2L
    }
}

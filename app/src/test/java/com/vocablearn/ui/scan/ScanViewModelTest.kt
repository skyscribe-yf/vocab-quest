package com.vocablearn.ui.scan

import com.vocablearn.data.repository.CustomWordWriteOutcome
import com.vocablearn.data.repository.CustomWordsSaveResult
import com.vocablearn.data.repository.WordRepository
import com.vocablearn.testutil.fakeAppContext
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ScanViewModelTest {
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
    fun `selected OCR words require definitions before save`() = runTest(dispatcher) {
        val repository = mockk<WordRepository>()
        val viewModel = ScanViewModel(repository, fakeAppContext())
        viewModel.addDetected("Comet")
        viewModel.toggleSelected("Comet")

        viewModel.reviewSelected()
        assertEquals(ScanPhase.REVIEW, viewModel.state.value.phase)
        assertEquals("Comet", viewModel.state.value.drafts.single().text)

        viewModel.saveDrafts(USER_ID)
        advanceUntilIdle()

        assertEquals("Add a definition for every word", viewModel.state.value.error)
        coVerify(exactly = 0) { repository.saveCustomWords(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `valid drafts are saved for the active learner`() = runTest(dispatcher) {
        val repository = mockk<WordRepository>()
        coEvery {
            repository.saveCustomWords(
                userId = USER_ID,
                drafts = any(),
                existingDeckId = null,
                newDeckName = "My Scans",
                source = "scan",
            )
        } returns CustomWordsSaveResult(
            deckId = 4L,
            outcomes = listOf(CustomWordWriteOutcome.Created("comet", 8L, 4L)),
        )
        val viewModel = ScanViewModel(repository, fakeAppContext())
        viewModel.addDetected("Comet")
        viewModel.toggleSelected("Comet")
        viewModel.reviewSelected()
        viewModel.updateDraft(0, viewModel.state.value.drafts.single().copy(definition = "An icy object"))

        viewModel.saveDrafts(USER_ID)
        advanceUntilIdle()

        assertEquals(ScanPhase.RESULT, viewModel.state.value.phase)
        assertTrue(viewModel.state.value.resultMessage.orEmpty().contains("Saved 1 word"))
    }

    @Test
    fun `switching learners clears drafts and ignores stale deck loads`() = runTest(dispatcher) {
        val repository = mockk<WordRepository>()
        val firstDecks = CompletableDeferred<List<com.vocablearn.data.local.DeckEntity>>()
        coEvery { repository.ownedDecks(USER_ID) } coAnswers { firstDecks.await() }
        coEvery { repository.ownedDecks(OTHER_USER_ID) } returns listOf(
            com.vocablearn.data.local.DeckEntity(
                id = 9L,
                name = "Second learner",
                ownerUserId = OTHER_USER_ID,
            ),
        )
        val viewModel = ScanViewModel(repository, fakeAppContext())
        viewModel.addDetected("Comet")
        viewModel.toggleSelected("Comet")
        viewModel.reviewSelected()

        viewModel.loadDecks(USER_ID)
        runCurrent()
        viewModel.loadDecks(OTHER_USER_ID)
        advanceUntilIdle()
        firstDecks.complete(
            listOf(
                com.vocablearn.data.local.DeckEntity(
                    id = 4L,
                    name = "Stale first learner",
                    ownerUserId = USER_ID,
                ),
            ),
        )
        advanceUntilIdle()

        assertEquals(ScanPhase.CAPTURE, viewModel.state.value.phase)
        assertTrue(viewModel.state.value.drafts.isEmpty())
        assertEquals(
            listOf("Second learner"),
            viewModel.state.value.ownedDecks.map { it.name },
        )
    }

    private companion object {
        const val USER_ID = 7L
        const val OTHER_USER_ID = 8L
    }
}

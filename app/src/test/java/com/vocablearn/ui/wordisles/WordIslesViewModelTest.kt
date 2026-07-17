package com.vocablearn.ui.wordisles

import com.vocablearn.data.repository.AdventureRepository
import com.vocablearn.data.repository.IslandProgress
import com.vocablearn.data.repository.IslandProgressSnapshot
import com.vocablearn.data.repository.ReviewResult
import com.vocablearn.data.repository.SessionResult
import com.vocablearn.data.repository.TrailAnswerResult
import com.vocablearn.data.repository.TrailCompletionResult
import com.vocablearn.data.repository.TrailLoadResult
import com.vocablearn.data.repository.TrailPhase
import com.vocablearn.data.repository.TrailRepository
import com.vocablearn.data.repository.TrailSession
import com.vocablearn.data.repository.TrailStep
import com.vocablearn.data.repository.TrailUnavailableReason
import com.vocablearn.domain.ReviewGrade
import com.vocablearn.domain.practice.InputKind
import com.vocablearn.domain.practice.PracticeMode
import com.vocablearn.domain.practice.PracticeQuestion
import com.vocablearn.domain.wordisles.WordIsland
import com.vocablearn.domain.wordisles.WordIsles
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WordIslesViewModelTest {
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
    fun `initial load shows the ordered island map`() = runTest(dispatcher) {
        val repository = mockk<TrailRepository>()
        coEvery { repository.islandProgress(USER_ID) } returns mapProgress()
        coEvery { repository.loadActiveTrail(USER_ID) } returns null
        val viewModel = WordIslesViewModel(repository, adventureRepo())

        viewModel.start(USER_ID)
        advanceUntilIdle()

        assertEquals(WordIslesPhase.MAP, viewModel.state.value.phase)
        assertEquals(3, viewModel.state.value.totalStars)
        assertEquals(WordIsles.islands, viewModel.state.value.islands.map { it.island })
        assertNull(viewModel.state.value.activeTrail)
    }

    @Test
    fun `resume restores the persisted current question`() = runTest(dispatcher) {
        val repository = mockk<TrailRepository>()
        val trail = trail(phase = TrailPhase.QUESTION, currentPosition = 2)
        coEvery { repository.islandProgress(USER_ID) } returns mapProgress()
        coEvery { repository.loadActiveTrail(USER_ID) } returns TrailLoadResult.Active(trail)
        val viewModel = WordIslesViewModel(repository, adventureRepo())

        viewModel.start(USER_ID)
        advanceUntilIdle()
        viewModel.resumeTrail()

        assertEquals(WordIslesPhase.QUESTION, viewModel.state.value.phase)
        assertEquals(trail, viewModel.state.value.activeTrail)
        assertEquals(trail.steps[2].question, viewModel.state.value.question)
    }

    @Test
    fun `resume restores persisted feedback instead of repeating the question`() = runTest(dispatcher) {
        val repository = mockk<TrailRepository>()
        val trail = trail(phase = TrailPhase.FEEDBACK, currentPosition = 1).let { session ->
            session.copy(
                steps = session.steps.map { step ->
                    if (step.position == 1) {
                        step.copy(
                            gradeQuality = ReviewGrade.AGAIN.quality,
                            correct = false,
                            xpEarned = 2L,
                            answeredAt = 3L,
                        )
                    } else {
                        step
                    }
                },
            )
        }
        coEvery { repository.islandProgress(USER_ID) } returns mapProgress()
        coEvery { repository.loadActiveTrail(USER_ID) } returns TrailLoadResult.Active(trail)
        val viewModel = WordIslesViewModel(repository, adventureRepo())

        viewModel.start(USER_ID)
        advanceUntilIdle()
        viewModel.resumeTrail()

        assertEquals(WordIslesPhase.FEEDBACK, viewModel.state.value.phase)
        assertEquals(trail.steps[1].question, viewModel.state.value.question)
        assertFalse(viewModel.state.value.feedback!!.correct)
        assertEquals(2L, viewModel.state.value.feedback!!.xpEarned)
    }

    @Test
    fun `confirmed abandon clears only the active trail and returns to the map`() = runTest(dispatcher) {
        val repository = mockk<TrailRepository>()
        val trail = trail(phase = TrailPhase.QUESTION)
        coEvery { repository.islandProgress(USER_ID) } returns mapProgress()
        coEvery { repository.loadActiveTrail(USER_ID) } returns TrailLoadResult.Active(trail)
        coEvery { repository.abandonTrail(USER_ID) } returns true
        val viewModel = WordIslesViewModel(repository, adventureRepo())

        viewModel.start(USER_ID)
        advanceUntilIdle()
        viewModel.requestAbandon()
        assertTrue(viewModel.state.value.showAbandonConfirmation)

        viewModel.confirmAbandon()
        advanceUntilIdle()

        assertEquals(WordIslesPhase.MAP, viewModel.state.value.phase)
        assertNull(viewModel.state.value.activeTrail)
        assertFalse(viewModel.state.value.showAbandonConfirmation)
        coVerify(exactly = 1) { repository.abandonTrail(USER_ID) }
    }

    @Test
    fun `unavailable trail creation shows the repository reason`() = runTest(dispatcher) {
        val repository = mockk<TrailRepository>()
        coEvery { repository.islandProgress(USER_ID) } returns mapProgress()
        coEvery { repository.loadActiveTrail(USER_ID) } returns null
        coEvery {
            repository.getOrCreateTrail(USER_ID, WordIsland.DEFINITION_DOCK.id)
        } returns TrailLoadResult.Unavailable(TrailUnavailableReason.NOT_ENOUGH_CARDS)
        val viewModel = WordIslesViewModel(repository, adventureRepo())

        viewModel.start(USER_ID)
        advanceUntilIdle()
        viewModel.startIsland(WordIsland.DEFINITION_DOCK)
        advanceUntilIdle()

        assertEquals(WordIslesPhase.UNAVAILABLE, viewModel.state.value.phase)
        assertEquals(TrailUnavailableReason.NOT_ENOUGH_CARDS, viewModel.state.value.unavailableReason)
    }

    @Test
    fun `available island opens its generated first question`() = runTest(dispatcher) {
        val repository = mockk<TrailRepository>()
        val trail = trail(phase = TrailPhase.QUESTION)
        coEvery { repository.islandProgress(USER_ID) } returns mapProgress()
        coEvery { repository.loadActiveTrail(USER_ID) } returns null
        coEvery {
            repository.getOrCreateTrail(USER_ID, WordIsland.DEFINITION_DOCK.id)
        } returns TrailLoadResult.Active(trail)
        val viewModel = WordIslesViewModel(repository, adventureRepo())

        viewModel.start(USER_ID)
        advanceUntilIdle()
        viewModel.startIsland(WordIsland.DEFINITION_DOCK)
        advanceUntilIdle()

        assertEquals(WordIslesPhase.QUESTION, viewModel.state.value.phase)
        assertEquals(trail.steps.first().question, viewModel.state.value.question)
    }

    @Test
    fun `answer choice waits for grading then shows returned feedback`() = runTest(dispatcher) {
        val repository = mockk<TrailRepository>()
        val initialTrail = trail(phase = TrailPhase.QUESTION)
        val gradedTrail = initialTrail.copy(
            correctCount = 1,
            xpThisTrail = 8L,
            phase = TrailPhase.FEEDBACK,
            steps = initialTrail.steps.map { step ->
                if (step.position == 0) {
                    step.copy(
                        gradeQuality = ReviewGrade.GOOD.quality,
                        correct = true,
                        xpEarned = 8L,
                        answeredAt = 3L,
                    )
                } else {
                    step
                }
            },
        )
        val answer = CompletableDeferred<TrailAnswerResult>()
        coEvery { repository.islandProgress(USER_ID) } returns mapProgress()
        coEvery { repository.loadActiveTrail(USER_ID) } returns null
        coEvery {
            repository.getOrCreateTrail(USER_ID, WordIsland.DEFINITION_DOCK.id)
        } returns TrailLoadResult.Active(initialTrail)
        coEvery {
            repository.answerCurrentQuestion(USER_ID, 0, ReviewGrade.GOOD)
        } coAnswers { answer.await() }
        val viewModel = WordIslesViewModel(repository, adventureRepo())

        viewModel.start(USER_ID)
        advanceUntilIdle()
        viewModel.startIsland(WordIsland.DEFINITION_DOCK)
        advanceUntilIdle()
        viewModel.answerChoice(initialTrail.steps.first().question.answer)
        runCurrent()
        assertTrue(viewModel.state.value.answering)

        answer.complete(
            TrailAnswerResult.Graded(
                trail = gradedTrail,
                review = ReviewResult(xpEarned = 8L, unlockedBadge = null),
            ),
        )
        advanceUntilIdle()

        assertEquals(WordIslesPhase.FEEDBACK, viewModel.state.value.phase)
        assertTrue(viewModel.state.value.feedback!!.correct)
        assertEquals(8L, viewModel.state.value.feedback!!.xpEarned)
        assertFalse(viewModel.state.value.answering)
    }

    @Test
    fun `next advances persisted feedback to the following question`() = runTest(dispatcher) {
        val repository = mockk<TrailRepository>()
        val feedbackTrail = answeredTrail(currentPosition = 0)
        val nextTrail = trail(phase = TrailPhase.QUESTION, currentPosition = 1)
        coEvery { repository.islandProgress(USER_ID) } returns mapProgress()
        coEvery { repository.loadActiveTrail(USER_ID) } returnsMany listOf(
            TrailLoadResult.Active(feedbackTrail),
            TrailLoadResult.Active(nextTrail),
        )
        coEvery { repository.advanceFromFeedback(USER_ID, 0) } returns true
        val viewModel = WordIslesViewModel(repository, adventureRepo())

        viewModel.start(USER_ID)
        advanceUntilIdle()
        viewModel.resumeTrail()
        viewModel.next()
        advanceUntilIdle()

        assertEquals(WordIslesPhase.QUESTION, viewModel.state.value.phase)
        assertEquals(nextTrail.steps[1].question, viewModel.state.value.question)
        coVerify(exactly = 1) { repository.advanceFromFeedback(USER_ID, 0) }
    }

    @Test
    fun `duplicate next keeps the successfully advanced next question`() = runTest(dispatcher) {
        val repository = mockk<TrailRepository>()
        val feedbackTrail = answeredTrail(currentPosition = 0)
        val nextTrail = trail(phase = TrailPhase.QUESTION, currentPosition = 1)
        val firstAdvance = CompletableDeferred<Boolean>()
        val secondAdvance = CompletableDeferred<Boolean>()
        var advanceCalls = 0
        coEvery { repository.islandProgress(USER_ID) } returns mapProgress()
        coEvery { repository.loadActiveTrail(USER_ID) } returnsMany listOf(
            TrailLoadResult.Active(feedbackTrail),
            TrailLoadResult.Active(nextTrail),
        )
        coEvery { repository.advanceFromFeedback(USER_ID, 0) } coAnswers {
            if (advanceCalls++ == 0) firstAdvance.await() else secondAdvance.await()
        }
        val viewModel = WordIslesViewModel(repository, adventureRepo())

        viewModel.start(USER_ID)
        advanceUntilIdle()
        viewModel.resumeTrail()
        viewModel.next()
        runCurrent()
        viewModel.next()
        runCurrent()

        firstAdvance.complete(true)
        advanceUntilIdle()
        secondAdvance.complete(false)
        advanceUntilIdle()

        assertEquals(WordIslesPhase.QUESTION, viewModel.state.value.phase)
        assertEquals(nextTrail.steps[1].question, viewModel.state.value.question)
        coVerify(exactly = 1) { repository.advanceFromFeedback(USER_ID, 0) }
    }

    @Test
    fun `failed initial load shows a retryable map error`() = runTest(dispatcher) {
        val repository = mockk<TrailRepository>()
        coEvery {
            repository.islandProgress(USER_ID)
        } throws IllegalStateException("database unavailable") andThen mapProgress()
        coEvery { repository.loadActiveTrail(USER_ID) } returns null
        val viewModel = WordIslesViewModel(repository, adventureRepo())

        viewModel.start(USER_ID)
        advanceUntilIdle()

        assertEquals(WordIslesPhase.ERROR, viewModel.state.value.phase)
        assertEquals(WordIslesError.MAP_LOAD, viewModel.state.value.error)
        viewModel.retryAfterError()
        advanceUntilIdle()

        assertEquals(WordIslesPhase.MAP, viewModel.state.value.phase)
        coVerify(exactly = 2) { repository.islandProgress(USER_ID) }
    }

    @Test
    fun `failed trail creation shows a recoverable trail error`() = runTest(dispatcher) {
        val repository = mockk<TrailRepository>()
        coEvery { repository.islandProgress(USER_ID) } returns mapProgress()
        coEvery { repository.loadActiveTrail(USER_ID) } returns null
        coEvery {
            repository.getOrCreateTrail(USER_ID, WordIsland.DEFINITION_DOCK.id)
        } throws IllegalStateException("database unavailable")
        val viewModel = WordIslesViewModel(repository, adventureRepo())

        viewModel.start(USER_ID)
        advanceUntilIdle()
        viewModel.startIsland(WordIsland.DEFINITION_DOCK)
        advanceUntilIdle()

        assertEquals(WordIslesPhase.ERROR, viewModel.state.value.phase)
        assertEquals(WordIslesError.TRAIL_CREATION, viewModel.state.value.error)
    }

    @Test
    fun `failed abandon shows a recoverable abandon error`() = runTest(dispatcher) {
        val repository = mockk<TrailRepository>()
        val activeTrail = trail(phase = TrailPhase.QUESTION)
        coEvery { repository.islandProgress(USER_ID) } returns mapProgress()
        coEvery { repository.loadActiveTrail(USER_ID) } returns TrailLoadResult.Active(activeTrail)
        coEvery { repository.abandonTrail(USER_ID) } throws IllegalStateException("database unavailable")
        val viewModel = WordIslesViewModel(repository, adventureRepo())

        viewModel.start(USER_ID)
        advanceUntilIdle()
        viewModel.requestAbandon()
        viewModel.confirmAbandon()
        advanceUntilIdle()

        assertEquals(WordIslesPhase.ERROR, viewModel.state.value.phase)
        assertEquals(WordIslesError.ABANDON, viewModel.state.value.error)
    }

    @Test
    fun `failed non-final advance shows a recoverable advance error`() = runTest(dispatcher) {
        val repository = mockk<TrailRepository>()
        val feedbackTrail = answeredTrail(currentPosition = 0)
        coEvery { repository.islandProgress(USER_ID) } returns mapProgress()
        coEvery { repository.loadActiveTrail(USER_ID) } returns TrailLoadResult.Active(feedbackTrail)
        coEvery { repository.advanceFromFeedback(USER_ID, 0) } throws IllegalStateException("database unavailable")
        val viewModel = WordIslesViewModel(repository, adventureRepo())

        viewModel.start(USER_ID)
        advanceUntilIdle()
        viewModel.resumeTrail()
        viewModel.next()
        advanceUntilIdle()

        assertEquals(WordIslesPhase.ERROR, viewModel.state.value.phase)
        assertEquals(WordIslesError.ADVANCE, viewModel.state.value.error)
    }

    @Test
    fun `failed answer reloads durable feedback without grading again`() = runTest(dispatcher) {
        val repository = mockk<TrailRepository>()
        val questionTrail = trail(phase = TrailPhase.QUESTION)
        val feedbackTrail = answeredTrail(currentPosition = 0)
        coEvery { repository.islandProgress(USER_ID) } returns mapProgress()
        coEvery {
            repository.loadActiveTrail(USER_ID)
        } returnsMany listOf(
            TrailLoadResult.Active(questionTrail),
            TrailLoadResult.Active(feedbackTrail),
        )
        coEvery {
            repository.answerCurrentQuestion(USER_ID, 0, ReviewGrade.GOOD)
        } throws IllegalStateException("database unavailable")
        val viewModel = WordIslesViewModel(repository, adventureRepo())

        viewModel.start(USER_ID)
        advanceUntilIdle()
        viewModel.resumeTrail()
        viewModel.answerChoice(questionTrail.steps.first().question.answer)
        advanceUntilIdle()

        assertEquals(WordIslesPhase.ERROR, viewModel.state.value.phase)
        assertEquals(WordIslesError.ANSWER, viewModel.state.value.error)
        viewModel.retryAfterError()
        advanceUntilIdle()
        viewModel.resumeTrail()

        assertEquals(WordIslesPhase.FEEDBACK, viewModel.state.value.phase)
        coVerify(exactly = 1) { repository.answerCurrentQuestion(USER_ID, 0, ReviewGrade.GOOD) }
    }

    @Test
    fun `final feedback finish completes the trail and shows repository rewards`() = runTest(dispatcher) {
        val repository = mockk<TrailRepository>()
        val finalTrail = answeredTrail(currentPosition = 4)
        val completion = TrailCompletionResult.Completed(
            stars = 2,
            session = SessionResult(bonusXp = 15L, unlockedBadge = null),
            trailXp = 40L,
            newlyRestoredLandmarks = listOf("Clue Lighthouse"),
        )
        coEvery { repository.islandProgress(USER_ID) } returns mapProgress()
        coEvery { repository.loadActiveTrail(USER_ID) } returns TrailLoadResult.Active(finalTrail)
        coEvery { repository.completeTrail(USER_ID) } returns completion
        val viewModel = WordIslesViewModel(repository, adventureRepo())

        viewModel.start(USER_ID)
        advanceUntilIdle()
        viewModel.resumeTrail()
        viewModel.next()
        advanceUntilIdle()

        assertEquals(WordIslesPhase.RESULTS, viewModel.state.value.phase)
        assertEquals(2, viewModel.state.value.resultStars)
        assertEquals(15L, viewModel.state.value.sessionResult!!.bonusXp)
        assertEquals(40L, viewModel.state.value.resultTrailXp)
        assertEquals(listOf("Clue Lighthouse"), viewModel.state.value.newlyRestoredLandmarks)
        coVerify(exactly = 1) { repository.completeTrail(USER_ID) }
    }

    @Test
    fun `results leave landmarks empty when the completion restores none`() = runTest(dispatcher) {
        val repository = mockk<TrailRepository>()
        val finalTrail = answeredTrail(currentPosition = 4)
        coEvery { repository.islandProgress(USER_ID) } returns mapProgress()
        coEvery { repository.loadActiveTrail(USER_ID) } returns TrailLoadResult.Active(finalTrail)
        coEvery { repository.completeTrail(USER_ID) } returns TrailCompletionResult.Completed(
            stars = 0,
            session = SessionResult(bonusXp = 0L, unlockedBadge = null),
            trailXp = 24L,
            newlyRestoredLandmarks = emptyList(),
        )
        val viewModel = WordIslesViewModel(repository, adventureRepo())

        viewModel.start(USER_ID)
        advanceUntilIdle()
        viewModel.resumeTrail()
        viewModel.next()
        advanceUntilIdle()

        assertEquals(WordIslesPhase.RESULTS, viewModel.state.value.phase)
        assertEquals(24L, viewModel.state.value.resultTrailXp)
        assertTrue(viewModel.state.value.newlyRestoredLandmarks.isEmpty())
    }

    @Test
    fun `final feedback enters settling before completion returns`() = runTest(dispatcher) {
        val repository = mockk<TrailRepository>()
        val finalTrail = answeredTrail(currentPosition = 4)
        val completion = CompletableDeferred<TrailCompletionResult>()
        coEvery { repository.islandProgress(USER_ID) } returns mapProgress()
        coEvery { repository.loadActiveTrail(USER_ID) } returns TrailLoadResult.Active(finalTrail)
        coEvery { repository.completeTrail(USER_ID) } coAnswers { completion.await() }
        val viewModel = WordIslesViewModel(repository, adventureRepo())

        viewModel.start(USER_ID)
        advanceUntilIdle()
        viewModel.resumeTrail()
        viewModel.next()
        runCurrent()

        assertEquals(WordIslesPhase.SETTLING, viewModel.state.value.phase)
        completion.complete(
            TrailCompletionResult.Completed(
                stars = 2,
                session = SessionResult(bonusXp = 0L, unlockedBadge = null),
            ),
        )
        advanceUntilIdle()
    }

    @Test
    fun `post reservation completion failure reloads then resumes settlement`() = runTest(dispatcher) {
        val repository = mockk<TrailRepository>()
        val finalTrail = answeredTrail(currentPosition = 4)
        val settlingTrail = finalTrail.copy(phase = TrailPhase.SETTLING)
        coEvery { repository.islandProgress(USER_ID) } returns mapProgress()
        coEvery { repository.loadActiveTrail(USER_ID) } returnsMany listOf(
            TrailLoadResult.Active(finalTrail),
            TrailLoadResult.Active(settlingTrail),
        )
        coEvery { repository.completeTrail(USER_ID) } throws IllegalStateException("finish interrupted")
        coEvery {
            repository.resumeSettlingTrail(USER_ID)
        } returns TrailCompletionResult.Completed(
            stars = 3,
            session = SessionResult(bonusXp = 10L, unlockedBadge = null),
        )
        val viewModel = WordIslesViewModel(repository, adventureRepo())

        viewModel.start(USER_ID)
        advanceUntilIdle()
        viewModel.resumeTrail()
        viewModel.next()
        advanceUntilIdle()

        assertEquals(WordIslesPhase.SETTLING, viewModel.state.value.phase)
        assertTrue(viewModel.state.value.canRetrySettlement)
        assertEquals(
            "We can recover this completed trail. Tap Try again to finish it.",
            viewModel.state.value.settlingMessage,
        )
        viewModel.retrySettlement()
        advanceUntilIdle()

        assertEquals(WordIslesPhase.RESULTS, viewModel.state.value.phase)
        assertEquals(3, viewModel.state.value.resultStars)
        coVerify(exactly = 1) { repository.completeTrail(USER_ID) }
        coVerify(exactly = 2) { repository.loadActiveTrail(USER_ID) }
        coVerify(exactly = 1) { repository.resumeSettlingTrail(USER_ID) }
        coVerify(exactly = 0) { repository.answerCurrentQuestion(any(), any(), any()) }
    }

    @Test
    fun `pre reservation completion failure reloads final feedback without settling`() = runTest(dispatcher) {
        val repository = mockk<TrailRepository>()
        val finalTrail = answeredTrail(currentPosition = 4)
        coEvery { repository.islandProgress(USER_ID) } returns mapProgress()
        coEvery { repository.loadActiveTrail(USER_ID) } returnsMany listOf(
            TrailLoadResult.Active(finalTrail),
            TrailLoadResult.Active(finalTrail),
        )
        coEvery { repository.completeTrail(USER_ID) } throws IllegalStateException("finish interrupted")
        val viewModel = WordIslesViewModel(repository, adventureRepo())

        viewModel.start(USER_ID)
        advanceUntilIdle()
        viewModel.resumeTrail()
        viewModel.next()
        advanceUntilIdle()

        assertEquals(WordIslesPhase.SETTLING, viewModel.state.value.phase)
        viewModel.retrySettlement()
        advanceUntilIdle()

        assertEquals(WordIslesPhase.FEEDBACK, viewModel.state.value.phase)
        assertEquals(finalTrail.steps.last().question, viewModel.state.value.question)
        coVerify(exactly = 1) { repository.completeTrail(USER_ID) }
        coVerify(exactly = 2) { repository.loadActiveTrail(USER_ID) }
        coVerify(exactly = 0) { repository.resumeSettlingTrail(USER_ID) }
        coVerify(exactly = 0) { repository.answerCurrentQuestion(any(), any(), any()) }
    }

    @Test
    fun `final invalid settlement ends at unavailable instead of retrying`() = runTest(dispatcher) {
        val repository = mockk<TrailRepository>()
        val finalTrail = answeredTrail(currentPosition = 4)
        coEvery { repository.islandProgress(USER_ID) } returns mapProgress()
        coEvery { repository.loadActiveTrail(USER_ID) } returns TrailLoadResult.Active(finalTrail)
        coEvery { repository.completeTrail(USER_ID) } returns TrailCompletionResult.InvalidTrail
        val viewModel = WordIslesViewModel(repository, adventureRepo())

        viewModel.start(USER_ID)
        advanceUntilIdle()
        viewModel.resumeTrail()
        viewModel.next()
        advanceUntilIdle()

        assertEquals(WordIslesPhase.UNAVAILABLE, viewModel.state.value.phase)
        assertFalse(viewModel.state.value.canRetrySettlement)
        assertNull(viewModel.state.value.activeTrail)
        assertEquals(TrailUnavailableReason.INVALID_TRAIL, viewModel.state.value.unavailableReason)
    }

    @Test
    fun `final not ready settlement ends at unavailable instead of retrying`() = runTest(dispatcher) {
        val repository = mockk<TrailRepository>()
        val finalTrail = answeredTrail(currentPosition = 4)
        coEvery { repository.islandProgress(USER_ID) } returns mapProgress()
        coEvery { repository.loadActiveTrail(USER_ID) } returns TrailLoadResult.Active(finalTrail)
        coEvery { repository.completeTrail(USER_ID) } returns TrailCompletionResult.NotReady
        val viewModel = WordIslesViewModel(repository, adventureRepo())

        viewModel.start(USER_ID)
        advanceUntilIdle()
        viewModel.resumeTrail()
        viewModel.next()
        advanceUntilIdle()

        assertEquals(WordIslesPhase.UNAVAILABLE, viewModel.state.value.phase)
        assertFalse(viewModel.state.value.canRetrySettlement)
        assertNull(viewModel.state.value.activeTrail)
        assertEquals(TrailUnavailableReason.INVALID_TRAIL, viewModel.state.value.unavailableReason)
    }

    @Test
    fun `settling trail resumes automatically and shows recovery progress`() = runTest(dispatcher) {
        val repository = mockk<TrailRepository>()
        val recovery = CompletableDeferred<TrailCompletionResult>()
        coEvery { repository.islandProgress(USER_ID) } returns mapProgress()
        coEvery {
            repository.loadActiveTrail(USER_ID)
        } returns TrailLoadResult.Active(trail(phase = TrailPhase.SETTLING, currentPosition = 4))
        coEvery { repository.resumeSettlingTrail(USER_ID) } coAnswers { recovery.await() }
        val viewModel = WordIslesViewModel(repository, adventureRepo())

        viewModel.start(USER_ID)
        runCurrent()

        assertEquals(WordIslesPhase.SETTLING, viewModel.state.value.phase)
        viewModel.requestAbandon()
        assertFalse(viewModel.state.value.showAbandonConfirmation)
        recovery.complete(
            TrailCompletionResult.Completed(
                stars = 3,
                session = SessionResult(bonusXp = 10L, unlockedBadge = null),
            ),
        )
        advanceUntilIdle()

        assertEquals(WordIslesPhase.RESULTS, viewModel.state.value.phase)
        assertEquals(3, viewModel.state.value.resultStars)
        coVerify(exactly = 1) { repository.resumeSettlingTrail(USER_ID) }
        coVerify(exactly = 0) { repository.answerCurrentQuestion(any(), any(), any()) }
        coVerify(exactly = 0) { repository.completeTrail(any()) }
    }

    @Test
    fun `failed settling recovery remains retryable and resumes again`() = runTest(dispatcher) {
        val repository = mockk<TrailRepository>()
        coEvery { repository.islandProgress(USER_ID) } returns mapProgress()
        coEvery {
            repository.loadActiveTrail(USER_ID)
        } returns TrailLoadResult.Active(trail(phase = TrailPhase.SETTLING, currentPosition = 4))
        coEvery {
            repository.resumeSettlingTrail(USER_ID)
        } throws IllegalStateException("recovery interrupted") andThen TrailCompletionResult.Completed(
            stars = 1,
            session = SessionResult(bonusXp = 0L, unlockedBadge = null),
        )
        val viewModel = WordIslesViewModel(repository, adventureRepo())

        viewModel.start(USER_ID)
        advanceUntilIdle()

        assertEquals(WordIslesPhase.SETTLING, viewModel.state.value.phase)
        assertTrue(viewModel.state.value.canRetrySettlement)
        viewModel.retrySettlement()
        advanceUntilIdle()

        assertEquals(WordIslesPhase.RESULTS, viewModel.state.value.phase)
        assertEquals(1, viewModel.state.value.resultStars)
        coVerify(exactly = 2) { repository.resumeSettlingTrail(USER_ID) }
    }

    @Test
    fun `initial invalid settling recovery ends at unavailable instead of retrying`() = runTest(dispatcher) {
        val repository = mockk<TrailRepository>()
        coEvery { repository.islandProgress(USER_ID) } returns mapProgress()
        coEvery {
            repository.loadActiveTrail(USER_ID)
        } returns TrailLoadResult.Active(trail(phase = TrailPhase.SETTLING, currentPosition = 4))
        coEvery { repository.resumeSettlingTrail(USER_ID) } returns TrailCompletionResult.InvalidTrail
        val viewModel = WordIslesViewModel(repository, adventureRepo())

        viewModel.start(USER_ID)
        advanceUntilIdle()

        assertEquals(WordIslesPhase.UNAVAILABLE, viewModel.state.value.phase)
        assertFalse(viewModel.state.value.canRetrySettlement)
        assertNull(viewModel.state.value.activeTrail)
        assertEquals(TrailUnavailableReason.INVALID_TRAIL, viewModel.state.value.unavailableReason)
    }

    @Test
    fun `initial not ready settling recovery ends at unavailable instead of retrying`() = runTest(dispatcher) {
        val repository = mockk<TrailRepository>()
        coEvery { repository.islandProgress(USER_ID) } returns mapProgress()
        coEvery {
            repository.loadActiveTrail(USER_ID)
        } returns TrailLoadResult.Active(trail(phase = TrailPhase.SETTLING, currentPosition = 4))
        coEvery { repository.resumeSettlingTrail(USER_ID) } returns TrailCompletionResult.NotReady
        val viewModel = WordIslesViewModel(repository, adventureRepo())

        viewModel.start(USER_ID)
        advanceUntilIdle()

        assertEquals(WordIslesPhase.UNAVAILABLE, viewModel.state.value.phase)
        assertFalse(viewModel.state.value.canRetrySettlement)
        assertNull(viewModel.state.value.activeTrail)
        assertEquals(TrailUnavailableReason.INVALID_TRAIL, viewModel.state.value.unavailableReason)
    }

    @Test
    fun `stale first user load cannot overwrite the active user's map`() = runTest(dispatcher) {
        val repository = mockk<TrailRepository>()
        val firstUserProgress = CompletableDeferred<IslandProgressSnapshot>()
        coEvery { repository.islandProgress(USER_ID) } coAnswers { firstUserProgress.await() }
        coEvery { repository.loadActiveTrail(USER_ID) } returns null
        coEvery { repository.islandProgress(OTHER_USER_ID) } returns mapProgress(totalStars = 6)
        coEvery { repository.loadActiveTrail(OTHER_USER_ID) } returns null
        val viewModel = WordIslesViewModel(repository, adventureRepo())

        viewModel.start(USER_ID)
        runCurrent()
        viewModel.start(OTHER_USER_ID)
        advanceUntilIdle()
        assertEquals(6, viewModel.state.value.totalStars)

        firstUserProgress.complete(mapProgress(totalStars = 1))
        advanceUntilIdle()

        assertEquals(WordIslesPhase.MAP, viewModel.state.value.phase)
        assertEquals(6, viewModel.state.value.totalStars)
    }

    @Test
    fun `stale answer result cannot update the new user's state`() = runTest(dispatcher) {
        val repository = mockk<TrailRepository>()
        val initialTrail = trail(phase = TrailPhase.QUESTION)
        val gradedTrail = answeredTrail(currentPosition = 0)
        val answer = CompletableDeferred<TrailAnswerResult>()
        coEvery { repository.islandProgress(USER_ID) } returns mapProgress()
        coEvery { repository.loadActiveTrail(USER_ID) } returns null
        coEvery {
            repository.getOrCreateTrail(USER_ID, WordIsland.DEFINITION_DOCK.id)
        } returns TrailLoadResult.Active(initialTrail)
        coEvery {
            repository.answerCurrentQuestion(USER_ID, 0, ReviewGrade.GOOD)
        } coAnswers { answer.await() }
        coEvery { repository.islandProgress(OTHER_USER_ID) } returns mapProgress(totalStars = 6)
        coEvery { repository.loadActiveTrail(OTHER_USER_ID) } returns null
        val viewModel = WordIslesViewModel(repository, adventureRepo())

        viewModel.start(USER_ID)
        advanceUntilIdle()
        viewModel.startIsland(WordIsland.DEFINITION_DOCK)
        advanceUntilIdle()
        viewModel.answerChoice(initialTrail.steps.first().question.answer)
        runCurrent()

        viewModel.start(OTHER_USER_ID)
        advanceUntilIdle()
        answer.complete(
            TrailAnswerResult.Graded(
                trail = gradedTrail,
                review = ReviewResult(xpEarned = 8L, unlockedBadge = null),
            ),
        )
        advanceUntilIdle()

        assertEquals(WordIslesPhase.MAP, viewModel.state.value.phase)
        assertEquals(6, viewModel.state.value.totalStars)
        coVerify(exactly = 1) {
            repository.answerCurrentQuestion(USER_ID, 0, ReviewGrade.GOOD)
        }
        coVerify(exactly = 0) {
            repository.answerCurrentQuestion(OTHER_USER_ID, any(), any())
        }
    }

    @Test
    fun `stale non-final advance cannot update the new user or advance their trail`() = runTest(dispatcher) {
        val repository = mockk<TrailRepository>()
        val advance = CompletableDeferred<Boolean>()
        coEvery { repository.islandProgress(USER_ID) } returns mapProgress()
        coEvery { repository.loadActiveTrail(USER_ID) } returns TrailLoadResult.Active(answeredTrail(0))
        coEvery { repository.advanceFromFeedback(USER_ID, 0) } coAnswers { advance.await() }
        coEvery { repository.islandProgress(OTHER_USER_ID) } returns mapProgress(totalStars = 6)
        coEvery { repository.loadActiveTrail(OTHER_USER_ID) } returns null
        val viewModel = WordIslesViewModel(repository, adventureRepo())

        viewModel.start(USER_ID)
        advanceUntilIdle()
        viewModel.resumeTrail()
        viewModel.next()
        runCurrent()
        viewModel.start(OTHER_USER_ID)
        advanceUntilIdle()
        advance.complete(true)
        advanceUntilIdle()

        assertEquals(WordIslesPhase.MAP, viewModel.state.value.phase)
        assertEquals(6, viewModel.state.value.totalStars)
        coVerify(exactly = 1) { repository.advanceFromFeedback(USER_ID, 0) }
        coVerify(exactly = 0) { repository.advanceFromFeedback(OTHER_USER_ID, any()) }
    }

    @Test
    fun `stale final completion cannot update the new user or complete their trail`() = runTest(dispatcher) {
        val repository = mockk<TrailRepository>()
        val completion = CompletableDeferred<TrailCompletionResult>()
        coEvery { repository.islandProgress(USER_ID) } returns mapProgress()
        coEvery { repository.loadActiveTrail(USER_ID) } returns TrailLoadResult.Active(answeredTrail(4))
        coEvery { repository.completeTrail(USER_ID) } coAnswers { completion.await() }
        coEvery { repository.islandProgress(OTHER_USER_ID) } returns mapProgress(totalStars = 6)
        coEvery { repository.loadActiveTrail(OTHER_USER_ID) } returns null
        val viewModel = WordIslesViewModel(repository, adventureRepo())

        viewModel.start(USER_ID)
        advanceUntilIdle()
        viewModel.resumeTrail()
        viewModel.next()
        runCurrent()
        viewModel.start(OTHER_USER_ID)
        advanceUntilIdle()
        completion.complete(
            TrailCompletionResult.Completed(
                stars = 3,
                session = SessionResult(bonusXp = 10L, unlockedBadge = null),
            ),
        )
        advanceUntilIdle()

        assertEquals(WordIslesPhase.MAP, viewModel.state.value.phase)
        assertEquals(6, viewModel.state.value.totalStars)
        coVerify(exactly = 1) { repository.completeTrail(USER_ID) }
        coVerify(exactly = 0) { repository.completeTrail(OTHER_USER_ID) }
    }

    @Test
    fun `stale settlement recovery cannot update the new user or recover their trail`() = runTest(dispatcher) {
        val repository = mockk<TrailRepository>()
        val recovery = CompletableDeferred<TrailCompletionResult>()
        coEvery { repository.islandProgress(USER_ID) } returns mapProgress()
        coEvery {
            repository.loadActiveTrail(USER_ID)
        } returns TrailLoadResult.Active(trail(phase = TrailPhase.SETTLING, currentPosition = 4))
        coEvery {
            repository.resumeSettlingTrail(USER_ID)
        } coAnswers {
            withContext(NonCancellable) { recovery.await() }
        }
        coEvery { repository.islandProgress(OTHER_USER_ID) } returns mapProgress(totalStars = 6)
        coEvery { repository.loadActiveTrail(OTHER_USER_ID) } returns null
        val viewModel = WordIslesViewModel(repository, adventureRepo())

        viewModel.start(USER_ID)
        runCurrent()
        viewModel.start(OTHER_USER_ID)
        advanceUntilIdle()
        recovery.complete(
            TrailCompletionResult.Completed(
                stars = 3,
                session = SessionResult(bonusXp = 10L, unlockedBadge = null),
            ),
        )
        advanceUntilIdle()

        assertEquals(WordIslesPhase.MAP, viewModel.state.value.phase)
        assertEquals(6, viewModel.state.value.totalStars)
        coVerify(exactly = 1) { repository.resumeSettlingTrail(USER_ID) }
        coVerify(exactly = 0) { repository.resumeSettlingTrail(OTHER_USER_ID) }
    }

    @Test
    fun `process recreation restores persisted question without grading or changing stars`() = runTest(dispatcher) {
        val repository = mockk<TrailRepository>()
        val persistedTrail = trail(phase = TrailPhase.QUESTION)
        coEvery { repository.islandProgress(USER_ID) } returns mapProgress(totalStars = 3)
        coEvery { repository.loadActiveTrail(USER_ID) } returns TrailLoadResult.Active(persistedTrail)

        WordIslesViewModel(repository, adventureRepo()).apply {
            start(USER_ID)
            advanceUntilIdle()
        }
        val recreatedViewModel = WordIslesViewModel(repository, adventureRepo())
        recreatedViewModel.start(USER_ID)
        advanceUntilIdle()
        recreatedViewModel.resumeTrail()

        assertEquals(WordIslesPhase.QUESTION, recreatedViewModel.state.value.phase)
        assertEquals(persistedTrail.steps.first().question, recreatedViewModel.state.value.question)
        assertEquals(3, recreatedViewModel.state.value.totalStars)
        coVerify(exactly = 0) { repository.answerCurrentQuestion(any(), any(), any()) }
        coVerify(exactly = 0) { repository.completeTrail(any()) }
    }

    @Test
    fun `process recreation restores persisted feedback without grading or changing stars`() = runTest(dispatcher) {
        val repository = mockk<TrailRepository>()
        val persistedTrail = answeredTrail(currentPosition = 1)
        coEvery { repository.islandProgress(USER_ID) } returns mapProgress(totalStars = 3)
        coEvery { repository.loadActiveTrail(USER_ID) } returns TrailLoadResult.Active(persistedTrail)

        val recreatedViewModel = WordIslesViewModel(repository, adventureRepo())
        recreatedViewModel.start(USER_ID)
        advanceUntilIdle()
        recreatedViewModel.resumeTrail()

        assertEquals(WordIslesPhase.FEEDBACK, recreatedViewModel.state.value.phase)
        assertEquals(persistedTrail.steps[1].question, recreatedViewModel.state.value.question)
        assertEquals(3, recreatedViewModel.state.value.totalStars)
        coVerify(exactly = 0) { repository.answerCurrentQuestion(any(), any(), any()) }
        coVerify(exactly = 0) { repository.completeTrail(any()) }
    }

    @Test
    fun `process recreation restores persisted unavailable state without grading or changing stars`() = runTest(dispatcher) {
        val repository = mockk<TrailRepository>()
        coEvery { repository.islandProgress(USER_ID) } returns mapProgress(totalStars = 3)
        coEvery {
            repository.loadActiveTrail(USER_ID)
        } returns TrailLoadResult.Unavailable(TrailUnavailableReason.INVALID_TRAIL)

        val recreatedViewModel = WordIslesViewModel(repository, adventureRepo())
        recreatedViewModel.start(USER_ID)
        advanceUntilIdle()

        assertEquals(WordIslesPhase.UNAVAILABLE, recreatedViewModel.state.value.phase)
        assertEquals(TrailUnavailableReason.INVALID_TRAIL, recreatedViewModel.state.value.unavailableReason)
        assertEquals(3, recreatedViewModel.state.value.totalStars)
        coVerify(exactly = 0) { repository.answerCurrentQuestion(any(), any(), any()) }
        coVerify(exactly = 0) { repository.completeTrail(any()) }
    }

    private fun mapProgress(totalStars: Int = 3) = IslandProgressSnapshot(
        totalStars = totalStars,
        islands = WordIsles.islands.mapIndexed { index, island ->
            IslandProgress(island, stars = index, completedTrails = index)
        },
    )

    private fun answeredTrail(currentPosition: Int) =
        trail(phase = TrailPhase.FEEDBACK, currentPosition = currentPosition).let { session ->
            session.copy(
                steps = session.steps.map { step ->
                    if (step.position == currentPosition) {
                        step.copy(
                            gradeQuality = ReviewGrade.GOOD.quality,
                            correct = true,
                            xpEarned = 8L,
                            answeredAt = 3L,
                        )
                    } else {
                        step
                    }
                },
            )
        }

    private fun trail(
        phase: TrailPhase,
        currentPosition: Int = 0,
    ) = TrailSession(
        islandId = "definition_dock",
        currentPosition = currentPosition,
        correctCount = 0,
        xpThisTrail = 0L,
        allCorrect = true,
        phase = phase,
        createdAt = 1L,
        updatedAt = 2L,
        steps = (0 until WordIsles.TRAIL_QUESTION_COUNT).map { position ->
            TrailStep(
                position = position,
                wordId = position.toLong() + 1L,
                question = PracticeQuestion(
                    mode = PracticeMode.MULTIPLE_CHOICE,
                    wordId = position.toLong() + 1L,
                    inputKind = InputKind.CHOICE,
                    instruction = "Choose the definition",
                    promptText = "word$position",
                    answer = "definition$position",
                    options = listOf("definition$position", "other"),
                ),
                gradeQuality = null,
                correct = null,
                xpEarned = 0L,
                answeredAt = null,
            )
        },
    )

    private companion object {
        const val USER_ID = 7L
        const val OTHER_USER_ID = 8L
    }

    private fun adventureRepo(): AdventureRepository {
        val repo = mockk<AdventureRepository>()
        coEvery { repo.snapshot(any()) } returns null
        coEvery { repo.startOrResumeSeason(any()) } returns null
        return repo
    }

}

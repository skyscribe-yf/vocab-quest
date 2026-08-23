package com.vocablearn

import app.cash.turbine.test
import com.vocablearn.data.SettingsManager
import com.vocablearn.data.local.UserWordProgressEntity
import com.vocablearn.data.local.WordWithProgress
import com.vocablearn.data.repository.ReviewRepository
import com.vocablearn.data.repository.ReviewResult
import com.vocablearn.data.repository.RewardRepository
import com.vocablearn.data.repository.SessionResult
import com.vocablearn.data.repository.WordRepository
import com.vocablearn.domain.curriculum.LearnScope
import com.vocablearn.domain.Badge
import com.vocablearn.domain.ReviewGrade
import com.vocablearn.domain.Xp
import com.vocablearn.domain.practice.PracticeStyle
import com.vocablearn.domain.quest.DailyQuest
import com.vocablearn.domain.quest.QuestType
import com.vocablearn.domain.reward.RewardEconomy
import com.vocablearn.ui.learn.LearnPhase
import com.vocablearn.ui.learn.LearnViewModel
import com.vocablearn.ui.review.ReviewPhase
import com.vocablearn.ui.review.ReviewViewModel
import com.vocablearn.testutil.fakeAppContext
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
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
class QuestCompletionViewModelTest {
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
    fun `review final next finishes once despite repeated calls`() = runTest(dispatcher) {
        val finishGate = CompletableDeferred<SessionResult>()
        val harness = reviewHarness { finishGate.await() }
        driveReviewToFinalResult(harness.viewModel)

        harness.viewModel.next()
        assertTrue(harness.viewModel.state.value.finishing)
        repeat(2) { harness.viewModel.next() }
        runCurrent()
        finishGate.complete(sessionResult)
        advanceUntilIdle()
        repeat(2) { harness.viewModel.next() }
        advanceUntilIdle()

        assertEquals(ReviewPhase.DONE, harness.viewModel.state.value.phase)
        assertFalse(harness.viewModel.state.value.finishing)
        assertEquals(REVIEW_MESSAGE, harness.viewModel.state.value.finishedMessage)
        assertEquals(BONUS_XP, harness.viewModel.state.value.sessionBonus)
        coVerify(exactly = 1) { harness.repository.finishSession(USER_ID, true, any()) }

        harness.viewModel.start(USER_ID)
        advanceUntilIdle()
        assertEquals(ReviewPhase.DONE, harness.viewModel.state.value.phase)
        assertEquals(REVIEW_MESSAGE, harness.viewModel.state.value.finishedMessage)
        coVerify(exactly = 1) { harness.repository.reviewQueue(USER_ID, 30) }
    }

    @Test
    fun `learn final next finishes once despite repeated calls`() = runTest(dispatcher) {
        val finishGate = CompletableDeferred<SessionResult>()
        val harness = learnHarness { finishGate.await() }
        driveLearnToFinalResult(harness.viewModel)

        harness.viewModel.next()
        assertTrue(harness.viewModel.state.value.finishing)
        repeat(2) { harness.viewModel.next() }
        runCurrent()
        finishGate.complete(sessionResult)
        advanceUntilIdle()
        repeat(2) { harness.viewModel.next() }
        advanceUntilIdle()

        assertEquals(LearnPhase.DONE, harness.viewModel.state.value.phase)
        assertFalse(harness.viewModel.state.value.finishing)
        assertEquals(LEARN_MESSAGE, harness.viewModel.state.value.finishedMessage)
        assertEquals(BONUS_XP, harness.viewModel.state.value.sessionBonus)
        coVerify(exactly = 1) { harness.repository.finishSession(USER_ID, true, any()) }

        harness.viewModel.start(USER_ID)
        advanceUntilIdle()
        assertEquals(LearnPhase.DONE, harness.viewModel.state.value.phase)
        assertEquals(LEARN_MESSAGE, harness.viewModel.state.value.finishedMessage)
        coVerify(exactly = 1) { harness.repository.newQueue(USER_ID, 10, LearnScope.Textbook("grade7,starter1")) }
    }

    @Test
    fun `review rapid choice and text callbacks submit one answer`() = runTest(dispatcher) {
        val submitGate = CompletableDeferred<ReviewResult>()
        val harness = reviewHarness(submitResult = { submitGate.await() }) { sessionResult }
        harness.viewModel.start(USER_ID)
        advanceUntilIdle()

        harness.viewModel.answerChoice(DEFINITION)
        assertTrue(harness.viewModel.state.value.answering)
        harness.viewModel.answerText(DEFINITION)
        harness.viewModel.answerChoice(DEFINITION)
        runCurrent()
        submitGate.complete(answerResult)
        advanceUntilIdle()
        harness.viewModel.answerText(DEFINITION)
        advanceUntilIdle()

        assertEquals(ReviewPhase.GRADED, harness.viewModel.state.value.phase)
        assertFalse(harness.viewModel.state.value.answering)
        assertEquals(ANSWER_XP, harness.viewModel.state.value.xpThisSession)
        assertEquals(ANSWER_XP, harness.viewModel.state.value.lastXp)
        coVerify(exactly = 1) {
            harness.repository.submitReview(USER_ID, word, ReviewGrade.GOOD, xpBoostActive = any(), mode = any())
        }
    }

    @Test
    fun `learn rapid text and choice callbacks submit one answer`() = runTest(dispatcher) {
        val submitGate = CompletableDeferred<ReviewResult>()
        val harness = learnHarness(submitResult = { submitGate.await() }) { sessionResult }
        harness.viewModel.start(USER_ID)
        advanceUntilIdle()
        harness.viewModel.beginQuiz()

        harness.viewModel.answerText(DEFINITION)
        assertTrue(harness.viewModel.state.value.answering)
        harness.viewModel.answerChoice(DEFINITION)
        harness.viewModel.answerText(DEFINITION)
        runCurrent()
        submitGate.complete(answerResult)
        advanceUntilIdle()
        harness.viewModel.answerChoice(DEFINITION)
        advanceUntilIdle()

        assertEquals(LearnPhase.RESULT, harness.viewModel.state.value.phase)
        assertFalse(harness.viewModel.state.value.answering)
        assertEquals(ANSWER_XP, harness.viewModel.state.value.xpThisSession)
        assertEquals(1, harness.viewModel.state.value.correctCount)
        coVerify(exactly = 1) {
            harness.repository.submitReview(USER_ID, word, ReviewGrade.GOOD, xpBoostActive = any(), mode = any())
        }
    }

    @Test
    fun `review combo waits for a collector and is consumed once`() = runTest(dispatcher) {
        val harness = reviewHarness { sessionResult }
        driveReviewToFinalResult(harness.viewModel)
        harness.viewModel.next()
        advanceUntilIdle()
        harness.viewModel.start(USER_ID)
        advanceUntilIdle()

        harness.viewModel.questComboCelebration.test {
            assertEquals(USER_ID, awaitItem())
            expectNoEvents()
        }
        harness.viewModel.questComboCelebration.test { expectNoEvents() }
    }

    @Test
    fun `learn combo waits for a collector and is consumed once`() = runTest(dispatcher) {
        val harness = learnHarness { sessionResult }
        driveLearnToFinalResult(harness.viewModel)
        harness.viewModel.next()
        advanceUntilIdle()
        harness.viewModel.start(USER_ID)
        advanceUntilIdle()

        harness.viewModel.questComboCelebration.test {
            assertEquals(USER_ID, awaitItem())
            expectNoEvents()
        }
        harness.viewModel.questComboCelebration.test { expectNoEvents() }
    }

    @Test
    fun `review switching users drains buffered combo from previous user`() = runTest(dispatcher) {
        val harness = reviewHarness { sessionResult }
        driveReviewToFinalResult(harness.viewModel)
        harness.viewModel.next()
        advanceUntilIdle()

        harness.viewModel.start(OTHER_USER_ID)
        advanceUntilIdle()

        harness.viewModel.questComboCelebration.test { expectNoEvents() }
    }

    @Test
    fun `learn switching users drains buffered combo from previous user`() = runTest(dispatcher) {
        val harness = learnHarness { sessionResult }
        driveLearnToFinalResult(harness.viewModel)
        harness.viewModel.next()
        advanceUntilIdle()

        harness.viewModel.start(OTHER_USER_ID)
        advanceUntilIdle()

        harness.viewModel.questComboCelebration.test { expectNoEvents() }
    }

    @Test
    fun `review stale finish cannot update or celebrate new user`() = runTest(dispatcher) {
        val finishGate = CompletableDeferred<SessionResult>()
        val harness = reviewHarness { finishGate.await() }
        driveReviewToFinalResult(harness.viewModel)
        harness.viewModel.next()
        runCurrent()

        harness.viewModel.start(OTHER_USER_ID)
        advanceUntilIdle()
        finishGate.complete(sessionResult)
        advanceUntilIdle()

        assertEquals(ReviewPhase.QUESTION, harness.viewModel.state.value.phase)
        assertEquals("", harness.viewModel.state.value.finishedMessage)
        harness.viewModel.questComboCelebration.test { expectNoEvents() }
    }

    @Test
    fun `learn stale finish cannot update or celebrate new user`() = runTest(dispatcher) {
        val finishGate = CompletableDeferred<SessionResult>()
        val harness = learnHarness { finishGate.await() }
        driveLearnToFinalResult(harness.viewModel)
        harness.viewModel.next()
        runCurrent()

        harness.viewModel.start(OTHER_USER_ID)
        advanceUntilIdle()
        finishGate.complete(sessionResult)
        advanceUntilIdle()

        assertEquals(LearnPhase.INTRO, harness.viewModel.state.value.phase)
        assertEquals("", harness.viewModel.state.value.finishedMessage)
        harness.viewModel.questComboCelebration.test { expectNoEvents() }
    }

    @Test
    fun `review finish failure stays terminal and is not retried`() = runTest(dispatcher) {
        val harness = reviewHarness { error("finish failed") }
        driveReviewToFinalResult(harness.viewModel)
        harness.viewModel.next()
        advanceUntilIdle()
        harness.viewModel.next()
        advanceUntilIdle()

        assertEquals(ReviewPhase.DONE, harness.viewModel.state.value.phase)
        assertFalse(harness.viewModel.state.value.finishing)
        assertEquals(FINISH_FAILURE_MESSAGE, harness.viewModel.state.value.finishedMessage)
        coVerify(exactly = 1) { harness.repository.finishSession(USER_ID, true, any()) }
    }

    @Test
    fun `learn finish failure stays terminal and is not retried`() = runTest(dispatcher) {
        val harness = learnHarness { error("finish failed") }
        driveLearnToFinalResult(harness.viewModel)
        harness.viewModel.next()
        advanceUntilIdle()
        harness.viewModel.next()
        advanceUntilIdle()

        assertEquals(LearnPhase.DONE, harness.viewModel.state.value.phase)
        assertFalse(harness.viewModel.state.value.finishing)
        assertEquals(FINISH_FAILURE_MESSAGE, harness.viewModel.state.value.finishedMessage)
        coVerify(exactly = 1) { harness.repository.finishSession(USER_ID, true, any()) }
    }

    @Test
    fun `review canceled finish can retry once while duplicate retry taps are guarded`() = runTest(dispatcher) {
        var attempts = 0
        val retryGate = CompletableDeferred<SessionResult>()
        val harness = reviewHarness {
            if (++attempts == 1) throw CancellationException("cancel finish")
            retryGate.await()
        }
        driveReviewToFinalResult(harness.viewModel)
        harness.viewModel.next()
        advanceUntilIdle()

        assertFalse(harness.viewModel.state.value.finishing)
        harness.viewModel.next()
        assertTrue(harness.viewModel.state.value.finishing)
        repeat(2) { harness.viewModel.next() }
        runCurrent()
        retryGate.complete(sessionResult)
        advanceUntilIdle()

        assertEquals(ReviewPhase.DONE, harness.viewModel.state.value.phase)
        assertEquals(REVIEW_MESSAGE, harness.viewModel.state.value.finishedMessage)
        coVerify(exactly = 2) { harness.repository.finishSession(USER_ID, true, any()) }
    }

    @Test
    fun `learn canceled finish can retry once while duplicate retry taps are guarded`() = runTest(dispatcher) {
        var attempts = 0
        val retryGate = CompletableDeferred<SessionResult>()
        val harness = learnHarness {
            if (++attempts == 1) throw CancellationException("cancel finish")
            retryGate.await()
        }
        driveLearnToFinalResult(harness.viewModel)
        harness.viewModel.next()
        advanceUntilIdle()

        assertFalse(harness.viewModel.state.value.finishing)
        harness.viewModel.next()
        assertTrue(harness.viewModel.state.value.finishing)
        repeat(2) { harness.viewModel.next() }
        runCurrent()
        retryGate.complete(sessionResult)
        advanceUntilIdle()

        assertEquals(LearnPhase.DONE, harness.viewModel.state.value.phase)
        assertEquals(LEARN_MESSAGE, harness.viewModel.state.value.finishedMessage)
        coVerify(exactly = 2) { harness.repository.finishSession(USER_ID, true, any()) }
    }

    @Test
    fun `review different user starts a fresh finishable session`() = runTest(dispatcher) {
        val harness = reviewHarness { sessionResult }
        driveReviewToFinalResult(harness.viewModel)
        harness.viewModel.next()
        advanceUntilIdle()

        harness.viewModel.start(OTHER_USER_ID)
        advanceUntilIdle()
        assertEquals(ReviewPhase.QUESTION, harness.viewModel.state.value.phase)
        assertEquals(0L, harness.viewModel.state.value.xpThisSession)
        assertEquals("", harness.viewModel.state.value.finishedMessage)
        driveReviewAnswerToFinalResult(harness.viewModel)
        harness.viewModel.next()
        advanceUntilIdle()

        coVerify(exactly = 1) { harness.repository.reviewQueue(OTHER_USER_ID, 30) }
        coVerify(exactly = 1) { harness.repository.finishSession(OTHER_USER_ID, true, any()) }
    }

    @Test
    fun `learn different user starts a fresh finishable session`() = runTest(dispatcher) {
        val harness = learnHarness { sessionResult }
        driveLearnToFinalResult(harness.viewModel)
        harness.viewModel.next()
        advanceUntilIdle()

        harness.viewModel.start(OTHER_USER_ID)
        advanceUntilIdle()
        assertEquals(LearnPhase.INTRO, harness.viewModel.state.value.phase)
        assertEquals(0L, harness.viewModel.state.value.xpThisSession)
        assertEquals("", harness.viewModel.state.value.finishedMessage)
        driveLearnAnswerToFinalResult(harness.viewModel)
        harness.viewModel.next()
        advanceUntilIdle()

        coVerify(exactly = 1) { harness.repository.newQueue(OTHER_USER_ID, 10, LearnScope.Textbook("grade7,starter1")) }
        coVerify(exactly = 1) { harness.repository.finishSession(OTHER_USER_ID, true, any()) }
    }

    private fun reviewHarness(
        submitResult: suspend () -> ReviewResult = { answerResult },
        finishResult: suspend () -> SessionResult,
    ): ReviewHarness {
        val reviewRepository = mockk<ReviewRepository>()
        val wordRepository = mockk<WordRepository>()
        val settings = mockk<SettingsManager>()
        val rewardRepository = mockk<RewardRepository>()
        coEvery { reviewRepository.reviewQueue(USER_ID, 30) } returns listOf(word)
        coEvery { reviewRepository.reviewQueue(OTHER_USER_ID, 30) } returns listOf(word)
        coEvery { reviewRepository.submitReview(USER_ID, word, ReviewGrade.GOOD, xpBoostActive = any(), mode = any()) } coAnswers {
            submitResult()
        }
        coEvery { reviewRepository.submitReview(OTHER_USER_ID, word, ReviewGrade.GOOD, xpBoostActive = any(), mode = any()) } coAnswers {
            submitResult()
        }
        coEvery { reviewRepository.finishSession(USER_ID, true, any()) } coAnswers { finishResult() }
        coEvery { reviewRepository.finishSession(OTHER_USER_ID, true, any()) } coAnswers { finishResult() }
        coEvery { settings.practiceStyleNow(USER_ID) } returns PracticeStyle.MULTIPLE_CHOICE
        coEvery { settings.practiceStyleNow(OTHER_USER_ID) } returns PracticeStyle.MULTIPLE_CHOICE
        coEvery { settings.phoneticHintEnabledNow(any()) } returns false
        coEvery { wordRepository.distractorPool(any(), WORD_ID, 40) } returns emptyList()
        coEvery { rewardRepository.boostCount(any(), any()) } returns 0
        coEvery { rewardRepository.tryConsumeBoost(any(), any()) } returns true
        coEvery { rewardRepository.openSessionChest(any(), any(), any()) } returns null
        return ReviewHarness(
            repository = reviewRepository,
            rewardRepository = rewardRepository,
            viewModel = ReviewViewModel(
                reviewRepo = reviewRepository,
                wordRepo = wordRepository,
                settings = settings,
                rewardRepo = rewardRepository,
                appContext = fakeAppContext(),
            ),
        )
    }

    private fun learnHarness(
        submitResult: suspend () -> ReviewResult = { answerResult },
        finishResult: suspend () -> SessionResult,
    ): LearnHarness {
        val reviewRepository = mockk<ReviewRepository>()
        val wordRepository = mockk<WordRepository>()
        val settings = mockk<SettingsManager>()
        val rewardRepository = mockk<RewardRepository>()
        coEvery { reviewRepository.newQueue(USER_ID, 10, LearnScope.Textbook("grade7,starter1")) } returns listOf(word)
        coEvery { reviewRepository.newQueue(OTHER_USER_ID, 10, LearnScope.Textbook("grade7,starter1")) } returns listOf(word)
        coEvery { settings.currentUnitIdNow(USER_ID) } returns "g7s1_starter1"
        coEvery { settings.currentUnitIdNow(OTHER_USER_ID) } returns "g7s1_starter1"
        coEvery { reviewRepository.submitReview(USER_ID, word, ReviewGrade.GOOD, xpBoostActive = any(), mode = any()) } coAnswers {
            submitResult()
        }
        coEvery { reviewRepository.submitReview(OTHER_USER_ID, word, ReviewGrade.GOOD, xpBoostActive = any(), mode = any()) } coAnswers {
            submitResult()
        }
        coEvery { reviewRepository.finishSession(USER_ID, true, any()) } coAnswers { finishResult() }
        coEvery { reviewRepository.finishSession(OTHER_USER_ID, true, any()) } coAnswers { finishResult() }
        coEvery { settings.practiceStyleNow(USER_ID) } returns PracticeStyle.MULTIPLE_CHOICE
        coEvery { settings.practiceStyleNow(OTHER_USER_ID) } returns PracticeStyle.MULTIPLE_CHOICE
        coEvery { settings.phoneticHintEnabledNow(any()) } returns false
        coEvery { wordRepository.distractorPool(any(), WORD_ID, 40) } returns emptyList()
        coEvery { rewardRepository.boostCount(any(), any()) } returns 0
        coEvery { rewardRepository.tryConsumeBoost(any(), any()) } returns true
        coEvery { rewardRepository.openSessionChest(any(), any(), any()) } returns null
        return LearnHarness(
            repository = reviewRepository,
            rewardRepository = rewardRepository,
            viewModel = LearnViewModel(
                reviewRepo = reviewRepository,
                wordRepo = wordRepository,
                settings = settings,
                rewardRepo = rewardRepository,
                appContext = fakeAppContext(),
            ),
        )
    }

    private fun TestScope.driveReviewToFinalResult(viewModel: ReviewViewModel) {
        viewModel.start(USER_ID)
        advanceUntilIdle()
        assertEquals(ReviewPhase.QUESTION, viewModel.state.value.phase)
        viewModel.answerChoice(DEFINITION)
        advanceUntilIdle()
        assertEquals(ReviewPhase.GRADED, viewModel.state.value.phase)
    }

    private fun TestScope.driveReviewAnswerToFinalResult(viewModel: ReviewViewModel) {
        viewModel.answerChoice(DEFINITION)
        advanceUntilIdle()
        assertEquals(ReviewPhase.GRADED, viewModel.state.value.phase)
    }

    private fun TestScope.driveLearnToFinalResult(viewModel: LearnViewModel) {
        viewModel.start(USER_ID)
        advanceUntilIdle()
        assertEquals(LearnPhase.INTRO, viewModel.state.value.phase)
        viewModel.beginQuiz()
        assertEquals(LearnPhase.QUIZ, viewModel.state.value.phase)
        viewModel.answerChoice(DEFINITION)
        advanceUntilIdle()
        assertEquals(LearnPhase.RESULT, viewModel.state.value.phase)
    }

    private fun TestScope.driveLearnAnswerToFinalResult(viewModel: LearnViewModel) {
        viewModel.beginQuiz()
        assertEquals(LearnPhase.QUIZ, viewModel.state.value.phase)
        viewModel.answerChoice(DEFINITION)
        advanceUntilIdle()
        assertEquals(LearnPhase.RESULT, viewModel.state.value.phase)
    }

    private data class ReviewHarness(
        val repository: ReviewRepository,
        val rewardRepository: RewardRepository,
        val viewModel: ReviewViewModel,
    )

    private data class LearnHarness(
        val repository: ReviewRepository,
        val rewardRepository: RewardRepository,
        val viewModel: LearnViewModel,
    )

    companion object {
        private const val USER_ID = 7L
        private const val OTHER_USER_ID = 8L
        private const val WORD_ID = 41L
        private const val DEFINITION = "the curved path of one object around another"
        private const val ANSWER_XP = 7L
        private const val FINISH_FAILURE_MESSAGE =
            "Session ended, but bonus saving failed. Please go back home."

        private val answerResult = ReviewResult(
            xpEarned = ANSWER_XP,
            unlockedBadge = null,
        )
        private val word = WordWithProgress(
            wordId = WORD_ID,
            text = "orbit",
            phonetic = "/ˈɔːrbɪt/",
            partOfSpeech = "noun",
            definition = DEFINITION,
            example = "Earth follows an orbit around the Sun.",
            exampleTranslation = "",
            difficulty = 1,
            easeFactor = 2.5,
            intervalDays = 1,
            repetitions = 1,
            state = UserWordProgressEntity.STATE_REVIEW,
            dueAt = 0L,
            lapses = 0,
        )
        private val quests = listOf(
            DailyQuest(
                slot = 0,
                type = QuestType.REVIEW_COUNT,
                title = "Practice 5 words",
                emoji = "⚔️",
                target = 5,
                xpReward = Xp.QUEST_COMPLETE,
            ),
            DailyQuest(
                slot = 1,
                type = QuestType.CORRECT_COUNT,
                title = "Get 3 answers right",
                emoji = "🎯",
                target = 3,
                xpReward = Xp.QUEST_COMPLETE,
            ),
        )
        private val BONUS_XP = Xp.DAILY_GOAL_BONUS +
            quests.sumOf(DailyQuest::xpReward) +
            Xp.QUEST_COMBO
        private val sessionResult = SessionResult(
            bonusXp = BONUS_XP,
            unlockedBadge = Badge.PERFECT_DAY,
            dailyGoalMet = true,
            completedQuests = quests,
            questComboMet = true,
        )
        private val QUEST_LINES = listOf(
            "🎯 Daily goal complete! +${Xp.DAILY_GOAL_BONUS} XP",
            "⚔️ Quest done: Practice 5 words! +${Xp.QUEST_COMPLETE} XP",
            "⚔️ Quest done: Get 3 answers right! +${Xp.QUEST_COMPLETE} XP",
            "🏆 All quests complete! +${Xp.QUEST_COMBO} XP",
        ).joinToString("\n")
        private val SESSION_STARS =
            RewardEconomy.starsForCorrectAnswer() + RewardEconomy.starsForSessionBonus()
        private val REVIEW_MESSAGE = listOf(
            "Review done! ⭐ ${ANSWER_XP + BONUS_XP} XP earned.",
            "⭐ $SESSION_STARS Stars earned",
            "🏆 Badge unlocked: ${Badge.PERFECT_DAY.label}!",
            QUEST_LINES,
        ).joinToString("\n")
        private val LEARN_MESSAGE = listOf(
            "Session complete! ⭐ ${ANSWER_XP + BONUS_XP} XP earned.",
            "⭐ $SESSION_STARS Stars earned",
            "🏆 Badge: ${Badge.PERFECT_DAY.label}!",
            QUEST_LINES,
        ).joinToString("\n")
    }
}

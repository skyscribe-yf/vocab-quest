package com.vocablearn.ui.learn

import com.vocablearn.data.SettingsManager
import com.vocablearn.data.local.WordWithProgress
import com.vocablearn.data.repository.ReviewRepository
import com.vocablearn.data.repository.ReviewResult
import com.vocablearn.data.repository.RewardRepository
import com.vocablearn.data.repository.SessionResult
import com.vocablearn.data.repository.WordRepository
import com.vocablearn.domain.curriculum.LearnScope
import com.vocablearn.domain.ReviewGrade
import com.vocablearn.domain.practice.PracticeMode
import com.vocablearn.domain.practice.PracticeStyle
import com.vocablearn.domain.practice.WordCard
import com.vocablearn.domain.reward.BoostType
import com.vocablearn.testutil.fakeAppContext
import com.vocablearn.ui.components.WordListener
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LearnViewModelTest {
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
    fun `useXpBoost keeps the offer pending until consume completes`() = runTest(dispatcher) {
        val harness = learnHarness(newWords = listOf(word(1L, "alpha")))
        coEvery { harness.rewardRepo.boostCount(USER_ID, BoostType.XP_BOOST) } returns 1
        val consume = CompletableDeferred<Boolean>()
        coEvery { harness.rewardRepo.tryConsumeBoost(USER_ID, BoostType.XP_BOOST) } coAnswers { consume.await() }

        harness.viewModel.start(USER_ID)
        advanceUntilIdle()
        assertTrue(harness.viewModel.state.value.xpBoostOfferPending)

        harness.viewModel.useXpBoost()
        runCurrent()
        // Still awaiting the repository: the offer must stay up and block practice input.
        assertTrue(harness.viewModel.state.value.xpBoostOfferPending)
        assertTrue(harness.viewModel.state.value.xpBoostConsuming)
        assertFalse(harness.viewModel.state.value.xpBoostActive)

        consume.complete(true)
        advanceUntilIdle()

        assertFalse(harness.viewModel.state.value.xpBoostOfferPending)
        assertFalse(harness.viewModel.state.value.xpBoostConsuming)
        assertTrue(harness.viewModel.state.value.xpBoostActive)
    }

    @Test
    fun `new cards alternate Chinese guided modes and grade choices through review repository`() = runTest(dispatcher) {
        val chineseDistractors = chineseDistractors()
        val harness = learnHarness(
            newWords = listOf(
                word(1L, "analyze", chinese = "仔细分析"),
                word(2L, "orbit", chinese = "围绕运行"),
            ),
            distractorCards = chineseDistractors,
        )

        harness.viewModel.start(USER_ID)
        advanceUntilIdle()
        val first = harness.viewModel.state.value.question!!
        assertEquals(PracticeMode.CHINESE_MEANING_CHOICE, first.mode)
        assertEquals("analyze", first.promptText)
        assertTrue(first.answer in first.options)
        assertEquals(first.options.size, first.options.distinct().size)

        harness.viewModel.answerChoice(first.answer)
        advanceUntilIdle()
        coVerify {
            harness.reviewRepo.submitReview(
                USER_ID,
                any(),
                ReviewGrade.GOOD,
                xpBoostActive = false,
                mode = PracticeMode.CHINESE_MEANING_CHOICE,
            )
        }

        harness.viewModel.next()
        advanceUntilIdle()
        val second = harness.viewModel.state.value.question!!
        assertEquals(PracticeMode.CHINESE_REVERSE_CHOICE, second.mode)
        assertEquals("围绕运行", second.promptText)
        assertTrue(second.answer in second.options)
    }

    @Test
    fun `new card without Chinese context keeps practice selector fallback`() = runTest(dispatcher) {
        val harness = learnHarness(newWords = listOf(word(1L, "alpha")))

        harness.viewModel.start(USER_ID)
        advanceUntilIdle()

        assertEquals(PracticeMode.MULTIPLE_CHOICE, harness.viewModel.state.value.question!!.mode)
    }

    @Test
    fun `useXpBoost leaves the offer visible with an error when consume fails`() = runTest(dispatcher) {
        val harness = learnHarness(newWords = listOf(word(1L, "alpha")))
        coEvery { harness.rewardRepo.boostCount(USER_ID, BoostType.XP_BOOST) } returns 1
        coEvery { harness.rewardRepo.tryConsumeBoost(USER_ID, BoostType.XP_BOOST) } returns false

        harness.viewModel.start(USER_ID)
        advanceUntilIdle()

        harness.viewModel.useXpBoost()
        advanceUntilIdle()

        assertTrue(harness.viewModel.state.value.xpBoostOfferPending)
        assertFalse(harness.viewModel.state.value.xpBoostConsuming)
        assertFalse(harness.viewModel.state.value.xpBoostActive)
        assertTrue(harness.viewModel.state.value.xpBoostError != null)
    }

    @Test
    fun `openSessionChest is claimed for the completing user even after switching profiles`() = runTest(dispatcher) {
        val harness = learnHarness(newWords = listOf(word(1L, "alpha")))
        val finish = CompletableDeferred<SessionResult>()
        coEvery { harness.reviewRepo.finishSession(USER_ID, any(), completionKey = any()) } coAnswers { finish.await() }
        coEvery { harness.rewardRepo.openSessionChest(USER_ID, any(), 1) } returns null
        // The other user's session load, entered mid-flight below.
        coEvery { harness.reviewRepo.newQueue(OTHER_USER_ID, 10, LearnScope.Textbook("grade7,starter1")) } returns emptyList()
        coEvery { harness.rewardRepo.boostCount(OTHER_USER_ID, BoostType.XP_BOOST) } returns 0
        coEvery { harness.rewardRepo.boostCount(OTHER_USER_ID, BoostType.HINT_TOKEN) } returns 0

        harness.viewModel.start(USER_ID)
        advanceUntilIdle()
        harness.viewModel.beginQuiz()
        val question = harness.viewModel.state.value.question!!
        harness.viewModel.answerChoice(question.answer)
        advanceUntilIdle()
        harness.viewModel.next() // last card -> triggers finishAll(), which suspends on finishSession
        runCurrent()

        // The learner switches profiles while the session is still settling.
        harness.viewModel.start(OTHER_USER_ID)
        advanceUntilIdle()

        finish.complete(SessionResult(bonusXp = 0L, unlockedBadge = null))
        advanceUntilIdle()

        coVerify(exactly = 1) { harness.rewardRepo.openSessionChest(USER_ID, any(), 1) }
        // The now-stale completion must not clobber the new user's freshly loaded state.
        assertEquals(LearnPhase.DONE, harness.viewModel.state.value.phase)
        assertTrue(harness.viewModel.state.value.emptyUnit)
    }

    @Test
    fun `useHint does not apply a stale hint after the card advances`() = runTest(dispatcher) {
        val harness = learnHarness(newWords = listOf(word(1L, "alpha"), word(2L, "beta")))
        coEvery { harness.rewardRepo.boostCount(USER_ID, BoostType.HINT_TOKEN) } returns 5
        val consume = CompletableDeferred<Boolean>()
        coEvery { harness.rewardRepo.tryConsumeBoost(USER_ID, BoostType.HINT_TOKEN) } coAnswers { consume.await() }

        harness.viewModel.start(USER_ID)
        advanceUntilIdle()
        val firstWordId = harness.viewModel.state.value.question!!.wordId
        assertEquals(1L, firstWordId)

        harness.viewModel.useHint()
        runCurrent()
        assertTrue(harness.viewModel.state.value.hintPending)

        // Card advances to word 2 while the hint token spend is still in flight.
        harness.viewModel.next()
        advanceUntilIdle()
        assertEquals(2L, harness.viewModel.state.value.question!!.wordId)
        assertNull(harness.viewModel.state.value.hintRevealed)
        assertFalse(harness.viewModel.state.value.hintPending)

        consume.complete(true)
        advanceUntilIdle()

        // The stale reveal for word 1 must never land on word 2's card.
        assertEquals(2L, harness.viewModel.state.value.question!!.wordId)
        assertNull(harness.viewModel.state.value.hintRevealed)
        assertFalse(harness.viewModel.state.value.hintPending)
    }

    @Test
    fun `start does not corrupt the new profile hint count when boostCount resumes late`() = runTest(dispatcher) {
        val harness = learnHarness(newWords = listOf(word(1L, "alpha")))
        val hintCountA = CompletableDeferred<Int>()
        coEvery { harness.rewardRepo.boostCount(USER_ID, BoostType.XP_BOOST) } returns 0
        coEvery { harness.rewardRepo.boostCount(USER_ID, BoostType.HINT_TOKEN) } coAnswers { hintCountA.await() }
        coEvery { harness.rewardRepo.boostCount(OTHER_USER_ID, BoostType.XP_BOOST) } returns 0
        coEvery { harness.rewardRepo.boostCount(OTHER_USER_ID, BoostType.HINT_TOKEN) } returns 1
        coEvery { harness.reviewRepo.newQueue(OTHER_USER_ID, 10, LearnScope.Textbook("grade7,starter1")) } returns listOf(word(2L, "beta"))
        coEvery { harness.wordRepo.distractorPool(OTHER_USER_ID, any(), any()) } returns
            listOf(word(101L, "one"), word(102L, "two"), word(103L, "three")).map { it.toDistractorCard() }
        coEvery { harness.settings.practiceStyleNow(OTHER_USER_ID) } returns PracticeStyle.MULTIPLE_CHOICE

        harness.viewModel.start(USER_ID)
        runCurrent()

        harness.viewModel.start(OTHER_USER_ID)
        advanceUntilIdle()
        assertTrue(harness.viewModel.state.value.hintAvailable)

        hintCountA.complete(5)
        advanceUntilIdle()

        assertTrue(harness.viewModel.state.value.hintAvailable)
    }

    @Test
    fun `useHint does not corrupt the new profile hint count after switching profiles`() = runTest(dispatcher) {
        val harness = learnHarness(newWords = listOf(word(1L, "alpha")))
        coEvery { harness.rewardRepo.boostCount(USER_ID, BoostType.HINT_TOKEN) } returns 5
        coEvery { harness.rewardRepo.boostCount(OTHER_USER_ID, BoostType.XP_BOOST) } returns 0
        coEvery { harness.rewardRepo.boostCount(OTHER_USER_ID, BoostType.HINT_TOKEN) } returns 1
        coEvery { harness.reviewRepo.newQueue(OTHER_USER_ID, 10, LearnScope.Textbook("grade7,starter1")) } returns listOf(word(2L, "beta"))
        coEvery { harness.wordRepo.distractorPool(OTHER_USER_ID, any(), any()) } returns
            listOf(word(101L, "one"), word(102L, "two"), word(103L, "three")).map { it.toDistractorCard() }
        coEvery { harness.settings.practiceStyleNow(OTHER_USER_ID) } returns PracticeStyle.MULTIPLE_CHOICE
        val consume = CompletableDeferred<Boolean>()
        coEvery { harness.rewardRepo.tryConsumeBoost(USER_ID, BoostType.HINT_TOKEN) } coAnswers { consume.await() }

        harness.viewModel.start(USER_ID)
        advanceUntilIdle()
        harness.viewModel.useHint()
        runCurrent()

        harness.viewModel.start(OTHER_USER_ID)
        advanceUntilIdle()
        assertTrue(harness.viewModel.state.value.hintAvailable)

        consume.complete(true)
        advanceUntilIdle()

        assertTrue(harness.viewModel.state.value.hintAvailable)
        assertNull(harness.viewModel.state.value.hintRevealed)
        assertFalse(harness.viewModel.state.value.hintPending)
    }

    @Test
    fun `answerSpeech surfaces near-miss coaching in SPEAK mode`() = runTest(dispatcher) {
        mockkObject(WordListener)
        every { WordListener.isRecognitionAvailable(any()) } returns true
        try {
            // Production reps (>= 2) so PracticeModeSelector picks SPEAK, not first-exposure MC.
            val harness = learnHarness(newWords = listOf(word(1L, "alpha").copy(repetitions = 3)))
            coEvery { harness.settings.practiceStyleNow(USER_ID) } returns PracticeStyle.SPEAK

            harness.viewModel.start(USER_ID)
            advanceUntilIdle()
            harness.viewModel.beginQuiz()
            val question = harness.viewModel.state.value.question!!
            assertEquals(PracticeMode.SPEAK, question.mode)

            // "alph" is one edit from "alpha" -> CLOSE (near-miss), not WRONG.
            harness.viewModel.answerSpeech(listOf("alph"))
            advanceUntilIdle()
            assertEquals(
                "So close! Listen carefully and try saying it again.",
                harness.viewModel.state.value.speechCoaching,
            )
        } finally {
            unmockkObject(WordListener)
        }
    }

    @Test
    fun `answerChoice never sets speech coaching`() = runTest(dispatcher) {
        val harness = learnHarness(newWords = listOf(word(1L, "alpha")))
        harness.viewModel.start(USER_ID)
        advanceUntilIdle()
        harness.viewModel.beginQuiz()
        val question = harness.viewModel.state.value.question!!
        harness.viewModel.answerChoice(question.answer)
        advanceUntilIdle()
        assertNull(harness.viewModel.state.value.speechCoaching)
    }

    @Test
    fun `near-miss HARD grade still counts toward a perfect session`() = runTest(dispatcher) {
        val harness = learnHarness(newWords = listOf(word(1L, "alpha")))
        harness.viewModel.start(USER_ID)
        advanceUntilIdle()
        harness.viewModel.beginQuiz()
        val question = harness.viewModel.state.value.question!!

        // One edit from the expected answer -> AnswerCheck.CLOSE -> ReviewGrade.HARD. SM-2 counts
        // HARD (quality 3) as correct, so it must not break the perfect-session bonus.
        harness.viewModel.answerText(question.answer.dropLast(1))
        advanceUntilIdle()
        harness.viewModel.next()
        advanceUntilIdle()

        coVerify(exactly = 1) {
            harness.reviewRepo.submitReview(USER_ID, any(), ReviewGrade.HARD, xpBoostActive = false, mode = any())
        }
        coVerify(exactly = 1) { harness.reviewRepo.finishSession(USER_ID, true, completionKey = any()) }
    }

    private fun learnHarness(
        newWords: List<WordWithProgress>,
        distractorCards: List<WordCard> =
            listOf(word(101L, "one"), word(102L, "two"), word(103L, "three")).map { it.toDistractorCard() },
    ): LearnHarness {
        val reviewRepo = mockk<ReviewRepository>()
        val wordRepo = mockk<WordRepository>()
        val settings = mockk<SettingsManager>()
        val rewardRepo = mockk<RewardRepository>()

        coEvery { reviewRepo.newQueue(USER_ID, 10, LearnScope.Textbook("grade7,starter1")) } returns newWords
        coEvery { settings.currentUnitIdNow(USER_ID) } returns "g7s1_starter1"
        coEvery { settings.currentUnitIdNow(OTHER_USER_ID) } returns "g7s1_starter1"
        coEvery { settings.practiceStyleNow(USER_ID) } returns PracticeStyle.MULTIPLE_CHOICE
        coEvery { settings.phoneticHintEnabledNow(any()) } returns false
        coEvery { wordRepo.distractorPool(USER_ID, any(), any()) } returns distractorCards
        coEvery { reviewRepo.submitReview(any(), any(), any(), xpBoostActive = any(), mode = any()) } returns
            ReviewResult(xpEarned = 5L, unlockedBadge = null)
        coEvery { rewardRepo.boostCount(USER_ID, BoostType.XP_BOOST) } returns 0
        coEvery { rewardRepo.boostCount(USER_ID, BoostType.HINT_TOKEN) } returns 0
        coEvery { reviewRepo.finishSession(any(), any(), completionKey = any()) } returns
            SessionResult(bonusXp = 0L, unlockedBadge = null)
        coEvery { rewardRepo.openSessionChest(any(), any(), any()) } returns null

        val viewModel = LearnViewModel(reviewRepo, wordRepo, settings, rewardRepo, fakeAppContext())
        return LearnHarness(reviewRepo, wordRepo, settings, rewardRepo, viewModel)
    }

    private fun WordWithProgress.toDistractorCard() = WordCard(
        id = wordId,
        text = text,
        definition = definition,
        example = example,
        exampleTranslation = exampleTranslation,
        phonetic = phonetic,
        partOfSpeech = partOfSpeech,
    )

    private fun word(id: Long, text: String, chinese: String = "") = WordWithProgress(
        wordId = id,
        text = text,
        phonetic = "",
        partOfSpeech = "noun",
        definition = "$text-definition",
        example = "An example with $text in it.",
        exampleTranslation = chinese,
        difficulty = 1,
        easeFactor = 2.5,
        intervalDays = 0,
        repetitions = 0,
        state = 0,
        dueAt = 0L,
        lapses = 0,
    )

    private fun chineseDistractors() = listOf(
        WordCard(101L, "bright", "full of light", exampleTranslation = "明亮的"),
        WordCard(102L, "curious", "wanting to know", exampleTranslation = "好奇的"),
        WordCard(103L, "gentle", "kind and soft", exampleTranslation = "温柔的"),
    )

    private data class LearnHarness(
        val reviewRepo: ReviewRepository,
        val wordRepo: WordRepository,
        val settings: SettingsManager,
        val rewardRepo: RewardRepository,
        val viewModel: LearnViewModel,
    )

    private companion object {
        const val USER_ID = 7L
        const val OTHER_USER_ID = 8L
    }
}

package com.vocablearn

import com.vocablearn.data.SettingsManager
import com.vocablearn.data.local.UserWordProgressEntity
import com.vocablearn.data.local.WordWithProgress
import com.vocablearn.data.repository.ReviewRepository
import com.vocablearn.data.repository.ReviewResult
import com.vocablearn.data.repository.RewardRepository
import com.vocablearn.data.repository.SessionResult
import com.vocablearn.data.repository.WordRepository
import com.vocablearn.domain.curriculum.LearnScope
import com.vocablearn.domain.ReviewGrade
import com.vocablearn.domain.practice.PracticeStyle
import com.vocablearn.domain.reward.BoostType
import com.vocablearn.domain.reward.ChestLoot
import com.vocablearn.testutil.fakeAppContext
import com.vocablearn.ui.learn.LearnViewModel
import com.vocablearn.ui.review.ReviewViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Task 7: in-session XP Boost arming/consumption, Hint Token reveal, and session-chest exposure
 * for Learn/Review. Hard rule under test throughout: neither boost changes the [ReviewGrade]
 * passed to [ReviewRepository.submitReview] — they only flip `xpBoostActive` (an XP multiplier
 * applied downstream in [ReviewRepository], never touching [com.vocablearn.domain.Sm2]) or reveal
 * a hint string the learner still has to act on.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RewardLoopSessionTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // ---------------------------------------------------------------------
    // Review
    // ---------------------------------------------------------------------

    @Test
    fun `review start offers xp boost when inventory has one`() = runTest(dispatcher) {
        val harness = reviewHarness(xpBoostCount = 1)
        harness.viewModel.start(USER_ID)
        advanceUntilIdle()

        assertTrue(harness.viewModel.state.value.xpBoostOfferPending)
    }

    @Test
    fun `review start does not offer xp boost when inventory is empty`() = runTest(dispatcher) {
        val harness = reviewHarness(xpBoostCount = 0)
        harness.viewModel.start(USER_ID)
        advanceUntilIdle()

        assertFalse(harness.viewModel.state.value.xpBoostOfferPending)
    }

    @Test
    fun `review declineXpBoost clears offer without spending inventory`() = runTest(dispatcher) {
        val harness = reviewHarness(xpBoostCount = 1)
        harness.viewModel.start(USER_ID)
        advanceUntilIdle()

        harness.viewModel.declineXpBoost()

        assertFalse(harness.viewModel.state.value.xpBoostOfferPending)
        assertFalse(harness.viewModel.state.value.xpBoostActive)
        coVerify(exactly = 0) { harness.rewardRepository.tryConsumeBoost(any(), any()) }
    }

    @Test
    fun `review useXpBoost consumes one boost and is forwarded to submitReview, grade unchanged`() = runTest(dispatcher) {
        val harness = reviewHarness(xpBoostCount = 1)
        harness.viewModel.start(USER_ID)
        advanceUntilIdle()

        harness.viewModel.useXpBoost()
        advanceUntilIdle()
        assertTrue(harness.viewModel.state.value.xpBoostActive)
        assertFalse(harness.viewModel.state.value.xpBoostOfferPending)

        harness.viewModel.answerChoice(DEFINITION)
        advanceUntilIdle()

        coVerify(exactly = 1) { harness.rewardRepository.tryConsumeBoost(USER_ID, BoostType.XP_BOOST) }
        coVerify(exactly = 1) {
            harness.repository.submitReview(USER_ID, word, ReviewGrade.GOOD, xpBoostActive = true, mode = any())
        }
    }

    @Test
    fun `review useXpBoost leaves boost inactive when the repository consume fails`() = runTest(dispatcher) {
        val harness = reviewHarness(xpBoostCount = 1, consumeSucceeds = false)
        harness.viewModel.start(USER_ID)
        advanceUntilIdle()

        harness.viewModel.useXpBoost()
        advanceUntilIdle()

        assertFalse(harness.viewModel.state.value.xpBoostActive)
    }

    @Test
    fun `review useHint reveals first-letter hint for typed recall without changing the submitted grade`() = runTest(dispatcher) {
        val harness = reviewHarness(hintCount = 1, style = PracticeStyle.TYPED)
        harness.viewModel.start(USER_ID)
        advanceUntilIdle()
        assertTrue(harness.viewModel.state.value.hintAvailable)

        harness.viewModel.useHint()
        advanceUntilIdle()

        assertEquals("o", harness.viewModel.state.value.hintRevealed)
        assertFalse(harness.viewModel.state.value.hintAvailable)
        coVerify(exactly = 1) { harness.rewardRepository.tryConsumeBoost(USER_ID, BoostType.HINT_TOKEN) }

        harness.viewModel.answerText(word.text)
        advanceUntilIdle()

        coVerify(exactly = 1) {
            harness.repository.submitReview(USER_ID, word, ReviewGrade.GOOD, xpBoostActive = false, mode = any())
        }
    }

    @Test
    fun `review finishAll opens a session chest and dismiss clears it`() = runTest(dispatcher) {
        val loot = ChestLoot(stars = 3)
        val harness = reviewHarness(sessionChestLoot = loot)
        harness.viewModel.start(USER_ID)
        advanceUntilIdle()
        harness.viewModel.answerChoice(DEFINITION)
        advanceUntilIdle()
        harness.viewModel.next()
        advanceUntilIdle()

        assertEquals(loot, harness.viewModel.state.value.sessionChestLoot)

        harness.viewModel.dismissSessionChest()

        assertNull(harness.viewModel.state.value.sessionChestLoot)
    }

    // ---------------------------------------------------------------------
    // Learn
    // ---------------------------------------------------------------------

    @Test
    fun `learn start offers xp boost when inventory has one`() = runTest(dispatcher) {
        val harness = learnHarness(xpBoostCount = 2)
        harness.viewModel.start(USER_ID)
        advanceUntilIdle()

        assertTrue(harness.viewModel.state.value.xpBoostOfferPending)
    }

    @Test
    fun `learn declineXpBoost clears offer without spending inventory`() = runTest(dispatcher) {
        val harness = learnHarness(xpBoostCount = 1)
        harness.viewModel.start(USER_ID)
        advanceUntilIdle()

        harness.viewModel.declineXpBoost()

        assertFalse(harness.viewModel.state.value.xpBoostOfferPending)
        coVerify(exactly = 0) { harness.rewardRepository.tryConsumeBoost(any(), any()) }
    }

    @Test
    fun `learn useXpBoost consumes one boost and is forwarded to submitReview, grade unchanged`() = runTest(dispatcher) {
        val harness = learnHarness(xpBoostCount = 1)
        harness.viewModel.start(USER_ID)
        advanceUntilIdle()
        harness.viewModel.useXpBoost()
        advanceUntilIdle()
        harness.viewModel.beginQuiz()

        harness.viewModel.answerChoice(DEFINITION)
        advanceUntilIdle()

        coVerify(exactly = 1) { harness.rewardRepository.tryConsumeBoost(USER_ID, BoostType.XP_BOOST) }
        coVerify(exactly = 1) {
            harness.repository.submitReview(USER_ID, word, ReviewGrade.GOOD, xpBoostActive = true, mode = any())
        }
    }

    @Test
    fun `learn useHint reveals first-letter hint for typed recall without changing the submitted grade`() = runTest(dispatcher) {
        val harness = learnHarness(hintCount = 1, style = PracticeStyle.TYPED)
        harness.viewModel.start(USER_ID)
        advanceUntilIdle()
        harness.viewModel.beginQuiz()
        assertTrue(harness.viewModel.state.value.hintAvailable)

        harness.viewModel.useHint()
        advanceUntilIdle()
        assertEquals("o", harness.viewModel.state.value.hintRevealed)

        harness.viewModel.answerText(word.text)
        advanceUntilIdle()

        coVerify(exactly = 1) {
            harness.repository.submitReview(USER_ID, word, ReviewGrade.GOOD, xpBoostActive = false, mode = any())
        }
    }

    @Test
    fun `learn finishAll opens a session chest and dismiss clears it`() = runTest(dispatcher) {
        val loot = ChestLoot(stars = 4)
        val harness = learnHarness(sessionChestLoot = loot)
        harness.viewModel.start(USER_ID)
        advanceUntilIdle()
        harness.viewModel.beginQuiz()
        harness.viewModel.answerChoice(DEFINITION)
        advanceUntilIdle()
        harness.viewModel.next()
        advanceUntilIdle()

        assertEquals(loot, harness.viewModel.state.value.sessionChestLoot)

        harness.viewModel.dismissSessionChest()

        assertNull(harness.viewModel.state.value.sessionChestLoot)
    }

    // ---------------------------------------------------------------------
    // Harnesses
    // ---------------------------------------------------------------------

    private fun reviewHarness(
        xpBoostCount: Int = 0,
        hintCount: Int = 0,
        consumeSucceeds: Boolean = true,
        style: PracticeStyle = PracticeStyle.MULTIPLE_CHOICE,
        sessionChestLoot: ChestLoot? = null,
    ): ReviewHarness {
        val reviewRepository = mockk<ReviewRepository>()
        val wordRepository = mockk<WordRepository>()
        val settings = mockk<SettingsManager>()
        val rewardRepository = mockk<RewardRepository>()

        coEvery { reviewRepository.reviewQueue(USER_ID, 30) } returns listOf(word)
        coEvery { reviewRepository.submitReview(USER_ID, word, any(), xpBoostActive = any(), mode = any()) } returns answerResult
        coEvery { reviewRepository.finishSession(USER_ID, any(), any()) } returns sessionResult
        coEvery { settings.practiceStyleNow(USER_ID) } returns style
        coEvery { settings.phoneticHintEnabledNow(any()) } returns false
        coEvery { wordRepository.distractorPool(any(), WORD_ID, 40) } returns emptyList()
        coEvery { rewardRepository.boostCount(USER_ID, BoostType.XP_BOOST) } returns xpBoostCount
        coEvery { rewardRepository.boostCount(USER_ID, BoostType.HINT_TOKEN) } returns hintCount
        coEvery { rewardRepository.tryConsumeBoost(USER_ID, any()) } returns consumeSucceeds
        coEvery { rewardRepository.openSessionChest(USER_ID, any(), any()) } returns sessionChestLoot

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
        xpBoostCount: Int = 0,
        hintCount: Int = 0,
        consumeSucceeds: Boolean = true,
        style: PracticeStyle = PracticeStyle.MULTIPLE_CHOICE,
        sessionChestLoot: ChestLoot? = null,
    ): LearnHarness {
        val reviewRepository = mockk<ReviewRepository>()
        val wordRepository = mockk<WordRepository>()
        val settings = mockk<SettingsManager>()
        val rewardRepository = mockk<RewardRepository>()

        coEvery { reviewRepository.newQueue(USER_ID, 10, LearnScope.Textbook("grade7,starter1")) } returns listOf(word)
        coEvery { settings.currentUnitIdNow(USER_ID) } returns "g7s1_starter1"
        coEvery { reviewRepository.submitReview(USER_ID, word, any(), xpBoostActive = any(), mode = any()) } returns answerResult
        coEvery { reviewRepository.finishSession(USER_ID, any(), any()) } returns sessionResult
        coEvery { settings.practiceStyleNow(USER_ID) } returns style
        coEvery { settings.phoneticHintEnabledNow(any()) } returns false
        coEvery { wordRepository.distractorPool(any(), WORD_ID, 40) } returns emptyList()
        coEvery { rewardRepository.boostCount(USER_ID, BoostType.XP_BOOST) } returns xpBoostCount
        coEvery { rewardRepository.boostCount(USER_ID, BoostType.HINT_TOKEN) } returns hintCount
        coEvery { rewardRepository.tryConsumeBoost(USER_ID, any()) } returns consumeSucceeds
        coEvery { rewardRepository.openSessionChest(USER_ID, any(), any()) } returns sessionChestLoot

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
        private const val WORD_ID = 41L
        private const val DEFINITION = "the curved path of one object around another"
        private const val ANSWER_XP = 7L

        private val answerResult = ReviewResult(xpEarned = ANSWER_XP, unlockedBadge = null)
        private val sessionResult = SessionResult(bonusXp = 0, unlockedBadge = null)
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
    }
}

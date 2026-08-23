package com.vocablearn.ui.home

import com.vocablearn.data.SettingsManager
import com.vocablearn.data.local.UserEntity
import com.vocablearn.data.repository.QuestRepository
import com.vocablearn.data.repository.QuestSnapshot
import com.vocablearn.data.repository.ReviewRepository
import com.vocablearn.data.repository.RewardRepository
import com.vocablearn.data.repository.UserRepository
import com.vocablearn.data.repository.WordRepository
import com.vocablearn.domain.NextStep
import com.vocablearn.domain.quest.DailyQuest
import com.vocablearn.domain.quest.QuestProgress
import com.vocablearn.domain.quest.QuestRefreshSchedule
import com.vocablearn.domain.quest.QuestType
import com.vocablearn.domain.reward.ChestLoot
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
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

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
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
    fun `failed refresh clears quests captured on a previous local day`() = runTest(dispatcher) {
        val clock = MutableClock(Instant.parse("2026-07-12T12:00:00Z"))
        val harness = homeHarness(clock)
        val oldDay = QuestRefreshSchedule.epochDay(clock.instant(), ZoneId.systemDefault())
        coEvery { harness.questRepository.todayQuestSnapshot(USER_ID) } returns
            QuestSnapshot(oldDay, quests)

        harness.viewModel.load(USER_ID)
        advanceUntilIdle()
        assertEquals(quests, harness.viewModel.state.value.quests)
        assertEquals(oldDay, harness.viewModel.state.value.questEpochDay)

        clock.current = Instant.parse("2026-07-14T12:00:00Z")
        coEvery { harness.questRepository.todayQuestSnapshot(USER_ID) } throws
            IllegalStateException("quest refresh failed")
        harness.viewModel.load(USER_ID)
        advanceUntilIdle()

        assertTrue(harness.viewModel.state.value.questsUnavailable)
        assertEquals(emptyList<QuestProgress>(), harness.viewModel.state.value.quests)
        assertNull(harness.viewModel.state.value.questEpochDay)
    }

    @Test
    fun `failed same-day refresh preserves matching quest snapshot`() = runTest(dispatcher) {
        val clock = MutableClock(Instant.parse("2026-07-12T06:00:00Z"))
        val harness = homeHarness(clock)
        val epochDay = QuestRefreshSchedule.epochDay(clock.instant(), ZoneId.systemDefault())
        coEvery { harness.questRepository.todayQuestSnapshot(USER_ID) } returns
            QuestSnapshot(epochDay, quests)

        harness.viewModel.load(USER_ID)
        advanceUntilIdle()

        clock.current = Instant.parse("2026-07-12T07:00:00Z")
        coEvery { harness.questRepository.todayQuestSnapshot(USER_ID) } throws
            IllegalStateException("quest refresh failed")
        harness.viewModel.load(USER_ID)
        advanceUntilIdle()

        assertTrue(harness.viewModel.state.value.questsUnavailable)
        assertEquals(quests, harness.viewModel.state.value.quests)
        assertEquals(epochDay, harness.viewModel.state.value.questEpochDay)
    }

    @Test
    fun `load exposes daily chest availability from repository`() = runTest(dispatcher) {
        val clock = MutableClock(Instant.parse("2026-07-12T12:00:00Z"))
        val harness = homeHarness(clock)
        coEvery { harness.questRepository.todayQuestSnapshot(USER_ID) } returns QuestSnapshot(1, emptyList())
        coEvery { harness.rewardRepository.isDailyChestClaimed(USER_ID, any()) } returns true

        harness.viewModel.load(USER_ID)
        advanceUntilIdle()

        assertFalse(harness.viewModel.state.value.dailyChestAvailable)
    }

    @Test
    fun `load marks daily chest available when not yet claimed`() = runTest(dispatcher) {
        val clock = MutableClock(Instant.parse("2026-07-12T12:00:00Z"))
        val harness = homeHarness(clock)
        coEvery { harness.questRepository.todayQuestSnapshot(USER_ID) } returns QuestSnapshot(1, emptyList())
        coEvery { harness.rewardRepository.isDailyChestClaimed(USER_ID, any()) } returns false

        harness.viewModel.load(USER_ID)
        advanceUntilIdle()

        assertTrue(harness.viewModel.state.value.dailyChestAvailable)
    }

    @Test
    fun `openDailyChest grants loot, flips availability, and emits chestLoot`() = runTest(dispatcher) {
        val clock = MutableClock(Instant.parse("2026-07-12T12:00:00Z"))
        val harness = homeHarness(clock)
        coEvery { harness.questRepository.todayQuestSnapshot(USER_ID) } returns QuestSnapshot(1, emptyList())
        coEvery { harness.rewardRepository.isDailyChestClaimed(USER_ID, any()) } returns false
        val loot = ChestLoot(stars = 5)
        coEvery { harness.rewardRepository.openDailyChest(USER_ID, any()) } returns loot

        harness.viewModel.load(USER_ID)
        advanceUntilIdle()

        val emitted = mutableListOf<ChestLoot>()
        val job = launch { harness.viewModel.chestLoot.collect { emitted.add(it) } }
        harness.viewModel.openDailyChest(USER_ID)
        advanceUntilIdle()
        job.cancel()

        assertEquals(listOf(loot), emitted)
        assertFalse(harness.viewModel.state.value.dailyChestAvailable)
    }

    @Test
    fun `openDailyChest for a non-active user is a no-op`() = runTest(dispatcher) {
        val clock = MutableClock(Instant.parse("2026-07-12T12:00:00Z"))
        val harness = homeHarness(clock)
        coEvery { harness.questRepository.todayQuestSnapshot(USER_ID) } returns QuestSnapshot(1, emptyList())
        coEvery { harness.rewardRepository.isDailyChestClaimed(USER_ID, any()) } returns false

        harness.viewModel.load(USER_ID)
        advanceUntilIdle()

        harness.viewModel.openDailyChest(OTHER_USER_ID)
        advanceUntilIdle()

        coVerify(exactly = 0) { harness.rewardRepository.openDailyChest(OTHER_USER_ID, any()) }
    }

    private fun homeHarness(clock: Clock): HomeHarness {
        val userRepository = mockk<UserRepository>()
        val reviewRepository = mockk<ReviewRepository>()
        val wordRepository = mockk<WordRepository>()
        val settings = mockk<SettingsManager>()
        val questRepository = mockk<QuestRepository>()
        // relaxed: isDailyChestClaimed/openDailyChest default their epochDay param via a
        // private currentEpochDay() call that mockk intercepts too; relaxed avoids stubbing it.
        val rewardRepository = mockk<RewardRepository>(relaxed = true)

        every { userRepository.observeUser(USER_ID) } returns flowOf(user)
        coEvery { wordRepository.totalWords(USER_ID) } returns 10
        coEvery { reviewRepository.recommendNext(USER_ID, 10) } returns nextStep
        coEvery { reviewRepository.dueCount(USER_ID) } returns 0
        coEvery { reviewRepository.learnedCount(USER_ID) } returns 0
        coEvery { reviewRepository.masteredCount(USER_ID) } returns 0
        coEvery { reviewRepository.todayReviews(USER_ID) } returns 0
        coEvery { reviewRepository.todayCorrect(USER_ID) } returns 0
        coEvery { reviewRepository.dueForecast(USER_ID, 14) } returns emptyList()
        coEvery { settings.dailyGoalNow(USER_ID) } returns SettingsManager.DEFAULT_GOAL
        coEvery { settings.currentUnitIdNow(USER_ID) } returns "g7s1_starter1"
        coEvery {
            reviewRepository.newRemaining(USER_ID, com.vocablearn.domain.curriculum.LearnScope.Textbook("grade7,starter1"))
        } returns 4
        coEvery { rewardRepository.isDailyChestClaimed(USER_ID, any()) } returns false

        return HomeHarness(
            questRepository = questRepository,
            rewardRepository = rewardRepository,
            viewModel = HomeViewModel(
                userRepo = userRepository,
                reviewRepo = reviewRepository,
                wordRepo = wordRepository,
                settings = settings,
                questRepo = questRepository,
                rewardRepo = rewardRepository,
                clock = clock,
            ),
        )
    }

    private data class HomeHarness(
        val questRepository: QuestRepository,
        val rewardRepository: RewardRepository,
        val viewModel: HomeViewModel,
    )

    private class MutableClock(
        var current: Instant,
    ) : Clock() {
        override fun instant(): Instant = current
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = Clock.fixed(current, zone)
    }

    companion object {
        private const val USER_ID = 7L
        private const val OTHER_USER_ID = 8L

        private val user = UserEntity(
            id = USER_ID,
            name = "Learner",
            avatarSeed = "seed",
        )
        private val nextStep = NextStep(
            action = NextStep.Action.EXPLORE,
            title = "Explore",
            detail = "Browse words",
            count = 0,
            priority = 3,
        )
        private val quests = listOf(
            QuestProgress(
                quest = DailyQuest(
                    slot = 0,
                    type = QuestType.REVIEW_COUNT,
                    title = "Practice 5 words",
                    emoji = "⚔️",
                    target = 5,
                    xpReward = 15L,
                ),
                done = 2,
            ),
        )
    }
}

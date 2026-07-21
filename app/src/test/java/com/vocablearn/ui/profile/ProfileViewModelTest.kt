package com.vocablearn.ui.profile

import com.vocablearn.data.SettingsManager
import com.vocablearn.data.local.RewardEquippedFlairEntity
import com.vocablearn.data.local.UserEntity
import com.vocablearn.data.repository.RewardRepository
import com.vocablearn.data.repository.ReviewRepository
import com.vocablearn.data.repository.UserRepository
import com.vocablearn.data.work.ReminderScheduler
import com.vocablearn.domain.reward.FlairFrame
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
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
class ProfileViewModelTest {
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
    fun `switching learners cancels the previous user's observers, including equipped flair`() =
        runTest(dispatcher) {
            val firstUserFlow = MutableSharedFlow<UserEntity?>()
            val secondUserFlow = MutableSharedFlow<UserEntity?>()
            val firstEquipped = MutableSharedFlow<RewardEquippedFlairEntity?>()
            val secondEquipped = MutableSharedFlow<RewardEquippedFlairEntity?>()

            val userRepo = mockk<UserRepository>()
            val reviewRepo = mockk<ReviewRepository>()
            val rewardRepo = mockk<RewardRepository>()
            val settings = mockk<SettingsManager>()
            val scheduler = mockk<ReminderScheduler>()

            every { userRepo.observeUser(FIRST_USER) } returns firstUserFlow
            every { userRepo.observeUser(SECOND_USER) } returns secondUserFlow
            every { userRepo.observeAll() } returns MutableStateFlow(emptyList())
            every { reviewRepo.observeAchievements(any()) } returns MutableStateFlow(emptyList())
            every { settings.dailyGoal(any()) } returns MutableStateFlow(SettingsManager.DEFAULT_GOAL)
            every { settings.practiceStyle(any()) } returns
                MutableStateFlow(com.vocablearn.domain.practice.PracticeStyle.MIXED)
            every { settings.reminderEnabled } returns MutableStateFlow(false)
            every { settings.reminderHour } returns MutableStateFlow(SettingsManager.DEFAULT_HOUR)
            every { rewardRepo.observeEquipped(FIRST_USER) } returns firstEquipped
            every { rewardRepo.observeEquipped(SECOND_USER) } returns secondEquipped
            coEvery { reviewRepo.learnedCount(any()) } returns 0
            coEvery { reviewRepo.masteredCount(any()) } returns 0
            coEvery { reviewRepo.dueCount(any()) } returns 0
            coEvery { reviewRepo.todayReviews(any()) } returns 0
            coEvery { reviewRepo.todayCorrect(any()) } returns 0

            val viewModel = ProfileViewModel(userRepo, reviewRepo, rewardRepo, settings, scheduler, mockk(relaxed = true))

            viewModel.load(FIRST_USER)
            runCurrent()
            firstUserFlow.emit(UserEntity(id = FIRST_USER, name = "Ann", avatarSeed = "a"))
            firstEquipped.emit(RewardEquippedFlairEntity(FIRST_USER, frameKey = FlairFrame.BRONZE.key))
            advanceUntilIdle()
            assertEquals("Ann", viewModel.state.value.user?.name)
            assertEquals(FlairFrame.BRONZE.emoji, viewModel.state.value.equippedFrameEmoji)

            viewModel.load(SECOND_USER)
            runCurrent()
            secondUserFlow.emit(UserEntity(id = SECOND_USER, name = "Bo", avatarSeed = "b"))
            secondEquipped.emit(RewardEquippedFlairEntity(SECOND_USER, frameKey = FlairFrame.GOLD.key))
            advanceUntilIdle()
            assertEquals("Bo", viewModel.state.value.user?.name)
            assertEquals(FlairFrame.GOLD.emoji, viewModel.state.value.equippedFrameEmoji)

            // Stale emissions for the first user must no longer reach the (now second-user) state.
            firstUserFlow.emit(UserEntity(id = FIRST_USER, name = "Stale Ann", avatarSeed = "a"))
            firstEquipped.emit(RewardEquippedFlairEntity(FIRST_USER, frameKey = FlairFrame.SILVER.key))
            advanceUntilIdle()

            assertEquals("Bo", viewModel.state.value.user?.name)
            assertEquals(FlairFrame.GOLD.emoji, viewModel.state.value.equippedFrameEmoji)
        }

    private companion object {
        const val FIRST_USER = 3L
        const val SECOND_USER = 4L
    }
}

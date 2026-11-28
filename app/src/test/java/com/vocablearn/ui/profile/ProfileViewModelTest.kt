package com.vocablearn.ui.profile

import com.vocablearn.data.AvatarImageStore
import com.vocablearn.data.SettingsManager
import com.vocablearn.data.local.RewardEquippedFlairEntity
import com.vocablearn.data.local.UserEntity
import com.vocablearn.data.repository.RewardRepository
import com.vocablearn.data.repository.ReviewRepository
import com.vocablearn.data.repository.ThemeRepository
import com.vocablearn.data.repository.ThemeUiState
import com.vocablearn.data.repository.UserRepository
import com.vocablearn.data.tts.MimoTtsCache
import com.vocablearn.data.work.ReminderScheduler
import com.vocablearn.data.tts.MimoVoice
import com.vocablearn.domain.reward.FlairFrame
import com.vocablearn.domain.theme.AppThemeId
import io.mockk.coEvery
import io.mockk.coVerify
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
import org.junit.Assert.assertTrue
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
            val firstTheme = MutableSharedFlow<ThemeUiState>()
            val secondTheme = MutableSharedFlow<ThemeUiState>()

            val userRepo = mockk<UserRepository>()
            val reviewRepo = mockk<ReviewRepository>()
            val rewardRepo = mockk<RewardRepository>()
            val themeRepo = mockk<ThemeRepository>()
            val settings = mockk<SettingsManager>()
            val scheduler = mockk<ReminderScheduler>()

            every { userRepo.observeUser(FIRST_USER) } returns firstUserFlow
            every { userRepo.observeUser(SECOND_USER) } returns secondUserFlow
            every { userRepo.observeAll() } returns MutableStateFlow(emptyList())
            every { reviewRepo.observeAchievements(any()) } returns MutableStateFlow(emptyList())
            every { settings.dailyGoal(any()) } returns MutableStateFlow(SettingsManager.DEFAULT_GOAL)
            every { settings.practiceStyle(any()) } returns
                MutableStateFlow(com.vocablearn.domain.practice.PracticeStyle.MIXED)
            every { settings.phoneticHintEnabled(any()) } returns MutableStateFlow(false)
            every { settings.reminderEnabled } returns MutableStateFlow(false)
            every { settings.reminderHour } returns MutableStateFlow(SettingsManager.DEFAULT_HOUR)
            every { settings.settingsGuideWanted } returns MutableStateFlow(false)
            every { settings.mimoVoice } returns MutableStateFlow(MimoVoice.DEFAULT)
            every { rewardRepo.observeEquipped(FIRST_USER) } returns firstEquipped
            every { rewardRepo.observeEquipped(SECOND_USER) } returns secondEquipped
            every { themeRepo.observeThemeState(FIRST_USER) } returns firstTheme
            every { themeRepo.observeThemeState(SECOND_USER) } returns secondTheme
            coEvery { reviewRepo.learnedCount(any()) } returns 0
            coEvery { reviewRepo.masteredCount(any()) } returns 0
            coEvery { reviewRepo.dueCount(any()) } returns 0
            coEvery { reviewRepo.todayReviews(any()) } returns 0
            coEvery { reviewRepo.todayCorrect(any()) } returns 0

            val viewModel = ProfileViewModel(
                userRepo,
                reviewRepo,
                rewardRepo,
                themeRepo,
                settings,
                scheduler,
                mockk(relaxed = true),
            )

            viewModel.load(FIRST_USER)
            runCurrent()
            firstUserFlow.emit(UserEntity(id = FIRST_USER, name = "Ann", avatarSeed = "a"))
            firstEquipped.emit(RewardEquippedFlairEntity(FIRST_USER, frameKey = FlairFrame.BRONZE.key))
            firstTheme.emit(ThemeUiState(equipped = AppThemeId.SUNRISE, totalWordIslesStars = 0))
            advanceUntilIdle()
            assertEquals("Ann", viewModel.state.value.user?.name)
            assertEquals(FlairFrame.BRONZE.emoji, viewModel.state.value.equippedFrameEmoji)

            viewModel.load(SECOND_USER)
            runCurrent()
            secondUserFlow.emit(UserEntity(id = SECOND_USER, name = "Bo", avatarSeed = "b"))
            secondEquipped.emit(RewardEquippedFlairEntity(SECOND_USER, frameKey = FlairFrame.GOLD.key))
            secondTheme.emit(
                ThemeUiState(
                    equipped = AppThemeId.LAGOON,
                    totalWordIslesStars = 3,
                    unlocked = listOf(AppThemeId.SUNRISE, AppThemeId.LAGOON),
                ),
            )
            advanceUntilIdle()
            assertEquals("Bo", viewModel.state.value.user?.name)
            assertEquals(FlairFrame.GOLD.emoji, viewModel.state.value.equippedFrameEmoji)
            assertEquals(AppThemeId.LAGOON, viewModel.state.value.equippedTheme)

            firstUserFlow.emit(UserEntity(id = FIRST_USER, name = "Stale Ann", avatarSeed = "a"))
            firstEquipped.emit(RewardEquippedFlairEntity(FIRST_USER, frameKey = FlairFrame.SILVER.key))
            firstTheme.emit(ThemeUiState(equipped = AppThemeId.EMBER, totalWordIslesStars = 99))
            advanceUntilIdle()

            assertEquals("Bo", viewModel.state.value.user?.name)
            assertEquals(FlairFrame.GOLD.emoji, viewModel.state.value.equippedFrameEmoji)
            assertEquals(AppThemeId.LAGOON, viewModel.state.value.equippedTheme)
        }

    @Test
    fun `voice selection is saved and clearing the shared cache updates state`() = runTest(dispatcher) {
        val userRepo = mockk<UserRepository>()
        val reviewRepo = mockk<ReviewRepository>()
        val rewardRepo = mockk<RewardRepository>()
        val themeRepo = mockk<ThemeRepository>()
        val settings = mockk<SettingsManager>()
        val scheduler = mockk<ReminderScheduler>()
        val cacheRoot = java.nio.file.Files.createTempDirectory("profile-mimo-cache").toFile()
        val context = mockk<android.content.Context>()
        every { context.filesDir } returns cacheRoot
        coEvery { settings.setMimoVoice(MimoVoice.MIA) } returns Unit

        try {
            val viewModel = ProfileViewModel(
                userRepo,
                reviewRepo,
                rewardRepo,
                themeRepo,
                settings,
                scheduler,
                context,
                MimoTtsCache(java.io.File(cacheRoot, MimoTtsCache.DIRECTORY_NAME), dispatcher),
            )

            viewModel.setMimoVoice(MimoVoice.MIA)
            viewModel.clearMimoVoiceCache()
            advanceUntilIdle()

            coVerify { settings.setMimoVoice(MimoVoice.MIA) }
            assertTrue(viewModel.state.value.mimoVoiceCacheCleared)
        } finally {
            cacheRoot.deleteRecursively()
        }
    }

    @Test
    fun `picking a local image stores it and removes the previous local file`() =
        runTest(dispatcher) {
            val (userRepo, deps) = profileTestDeps()
            val store = mockk<AvatarImageStore>()
            coEvery { store.saveFromUri(any()) } returns "new.img"
            coEvery { store.delete(any()) } returns Unit
            coEvery { userRepo.updateAvatarImage(any(), any()) } returns Unit
            every { userRepo.observeUser(FIRST_USER) } returns
                MutableStateFlow(UserEntity(id = FIRST_USER, name = "Ann", avatarSeed = "local:old.img"))
            val cacheRoot = java.nio.file.Files.createTempDirectory("profile-avatar-cache").toFile()

            try {
                val viewModel = ProfileViewModel(
                    userRepo, deps.reviewRepo, deps.rewardRepo, deps.themeRepo,
                    deps.settings, deps.scheduler, deps.context, store,
                    MimoTtsCache(java.io.File(cacheRoot, MimoTtsCache.DIRECTORY_NAME), dispatcher),
                )
                viewModel.load(FIRST_USER)
                advanceUntilIdle()

                viewModel.updateAvatarImage(FIRST_USER, mockk<android.net.Uri>())
                advanceUntilIdle()

                coVerify { userRepo.updateAvatarImage(FIRST_USER, "new.img") }
                coVerify { store.delete("old.img") }
            } finally {
                cacheRoot.deleteRecursively()
            }
        }

    @Test
    fun `failed image copy leaves the profile untouched`() = runTest(dispatcher) {
        val (userRepo, deps) = profileTestDeps()
        val store = mockk<AvatarImageStore>()
        coEvery { store.saveFromUri(any()) } returns null
        val cacheRoot = java.nio.file.Files.createTempDirectory("profile-avatar-cache").toFile()

        try {
            val viewModel = ProfileViewModel(
                userRepo, deps.reviewRepo, deps.rewardRepo, deps.themeRepo,
                deps.settings, deps.scheduler, deps.context, store,
                MimoTtsCache(java.io.File(cacheRoot, MimoTtsCache.DIRECTORY_NAME), dispatcher),
            )
            viewModel.load(FIRST_USER)
            advanceUntilIdle()

            viewModel.updateAvatarImage(FIRST_USER, mockk<android.net.Uri>())
            advanceUntilIdle()

            coVerify(exactly = 0) { userRepo.updateAvatarImage(any(), any()) }
            coVerify(exactly = 0) { store.delete(any()) }
        } finally {
            cacheRoot.deleteRecursively()
        }
    }

    /** Mocks the common observer dependencies; user/theme flows default to idle. */
    private fun profileTestDeps(): Pair<UserRepository, ProfileDeps> {
        val userRepo = mockk<UserRepository>()
        val reviewRepo = mockk<ReviewRepository>()
        val rewardRepo = mockk<RewardRepository>()
        val themeRepo = mockk<ThemeRepository>()
        val settings = mockk<SettingsManager>()
        val scheduler = mockk<ReminderScheduler>()
        val cacheRoot = java.nio.file.Files.createTempDirectory("profile-deps-context").toFile()
        val context = mockk<android.content.Context>()
        every { context.filesDir } returns cacheRoot

        every { userRepo.observeAll() } returns MutableStateFlow(emptyList())
        every { userRepo.observeUser(any()) } returns MutableStateFlow(null)
        every { reviewRepo.observeAchievements(any()) } returns MutableStateFlow(emptyList())
        every { settings.dailyGoal(any()) } returns MutableStateFlow(SettingsManager.DEFAULT_GOAL)
        every { settings.practiceStyle(any()) } returns
            MutableStateFlow(com.vocablearn.domain.practice.PracticeStyle.MIXED)
        every { settings.phoneticHintEnabled(any()) } returns MutableStateFlow(false)
        every { settings.reminderEnabled } returns MutableStateFlow(false)
        every { settings.reminderHour } returns MutableStateFlow(SettingsManager.DEFAULT_HOUR)
        every { settings.settingsGuideWanted } returns MutableStateFlow(false)
        every { settings.mimoVoice } returns MutableStateFlow(MimoVoice.DEFAULT)
        every { rewardRepo.observeEquipped(any()) } returns MutableStateFlow(null)
        every { themeRepo.observeThemeState(any()) } returns
            MutableStateFlow(ThemeUiState(equipped = AppThemeId.SUNRISE, totalWordIslesStars = 0))
        coEvery { reviewRepo.learnedCount(any()) } returns 0
        coEvery { reviewRepo.masteredCount(any()) } returns 0
        coEvery { reviewRepo.dueCount(any()) } returns 0
        coEvery { reviewRepo.todayReviews(any()) } returns 0
        coEvery { reviewRepo.todayCorrect(any()) } returns 0

        return userRepo to ProfileDeps(reviewRepo, rewardRepo, themeRepo, settings, scheduler, context)
    }

    private data class ProfileDeps(
        val reviewRepo: ReviewRepository,
        val rewardRepo: RewardRepository,
        val themeRepo: ThemeRepository,
        val settings: SettingsManager,
        val scheduler: ReminderScheduler,
        val context: android.content.Context,
    )

    private companion object {
        const val FIRST_USER = 3L
        const val SECOND_USER = 4L
    }
}

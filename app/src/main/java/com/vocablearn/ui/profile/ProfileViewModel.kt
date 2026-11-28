package com.vocablearn.ui.profile

import android.net.Uri
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vocablearn.data.AvatarImageStore
import com.vocablearn.data.SettingsManager
import com.vocablearn.data.local.AchievementEntity
import com.vocablearn.data.local.UserEntity
import com.vocablearn.data.repository.RewardRepository
import com.vocablearn.data.repository.ReviewRepository
import com.vocablearn.data.repository.ThemeRepository
import com.vocablearn.data.repository.UserRepository
import com.vocablearn.data.tts.MimoTtsCache
import com.vocablearn.data.tts.MimoVoice
import com.vocablearn.data.work.ReminderScheduler
import com.vocablearn.domain.LocalAvatar
import com.vocablearn.domain.practice.PracticeStyle
import com.vocablearn.domain.reward.FlairFrame
import com.vocablearn.domain.reward.FlairTitle
import com.vocablearn.domain.theme.AppThemeCatalog
import com.vocablearn.domain.theme.AppThemeId
import com.vocablearn.ui.i18n.flairTitleLabel
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ProfileUiState(
    val loading: Boolean = true,
    val user: UserEntity? = null,
    val allUsers: List<UserEntity> = emptyList(),
    val achievements: List<AchievementEntity> = emptyList(),
    val learned: Int = 0,
    val mastered: Int = 0,
    val dueToday: Int = 0,
    val todayReviews: Int = 0,
    val todayCorrect: Int = 0,
    val dailyGoal: Int = SettingsManager.DEFAULT_GOAL,
    val practiceStyle: PracticeStyle = PracticeStyle.MIXED,
    val phoneticHintEnabled: Boolean = false,
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = SettingsManager.DEFAULT_HOUR,
    /** null until the stored preference arrives — the guide must not flash before that. */
    val settingsGuideWanted: Boolean? = null,
    val mimoVoice: MimoVoice = MimoVoice.DEFAULT,
    val mimoVoiceCacheCleared: Boolean = false,
    val equippedFrameKey: String? = null,
    val equippedFrameEmoji: String? = null,
    val equippedTitleLabel: String? = null,
    val equippedTheme: AppThemeId = AppThemeId.SUNRISE,
    val unlockedThemes: List<AppThemeId> = listOf(AppThemeId.SUNRISE),
    val wordIslesStars: Int = 0,
)

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val userRepo: UserRepository,
    private val reviewRepo: ReviewRepository,
    private val rewardRepo: RewardRepository,
    private val themeRepo: ThemeRepository,
    private val settings: SettingsManager,
    private val scheduler: ReminderScheduler,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private var mimoTtsCacheOverride: MimoTtsCache? = null
    private val defaultMimoTtsCache by lazy { MimoTtsCache.inFilesDir(appContext.filesDir) }
    private val mimoTtsCache: MimoTtsCache
        get() = mimoTtsCacheOverride ?: defaultMimoTtsCache

    private var avatarImageStoreOverride: AvatarImageStore? = null
    private val defaultAvatarImageStore by lazy { AvatarImageStore(appContext) }
    private val avatarImageStore: AvatarImageStore
        get() = avatarImageStoreOverride ?: defaultAvatarImageStore

    internal constructor(
        userRepo: UserRepository,
        reviewRepo: ReviewRepository,
        rewardRepo: RewardRepository,
        themeRepo: ThemeRepository,
        settings: SettingsManager,
        scheduler: ReminderScheduler,
        appContext: Context,
        mimoTtsCache: MimoTtsCache,
    ) : this(userRepo, reviewRepo, rewardRepo, themeRepo, settings, scheduler, appContext) {
        mimoTtsCacheOverride = mimoTtsCache
    }

    internal constructor(
        userRepo: UserRepository,
        reviewRepo: ReviewRepository,
        rewardRepo: RewardRepository,
        themeRepo: ThemeRepository,
        settings: SettingsManager,
        scheduler: ReminderScheduler,
        appContext: Context,
        avatarImageStore: AvatarImageStore,
        mimoTtsCache: MimoTtsCache,
    ) : this(userRepo, reviewRepo, rewardRepo, themeRepo, settings, scheduler, appContext, mimoTtsCache) {
        avatarImageStoreOverride = avatarImageStore
    }

    private val _state = MutableStateFlow(ProfileUiState(loading = true))
    val state: StateFlow<ProfileUiState> = _state.asStateFlow()

    private var activeUserId: Long? = null
    private var loadJob: Job? = null

    /**
     * Cancels any observers from a previously loaded user before starting new ones, so a
     * still-emitting flow for the old user (including the equipped-flair observer) can never
     * clobber the newly active user's state (see docs/agents/operating-rules.md §7).
     */
    fun load(userId: Long) {
        loadJob?.cancel()
        activeUserId = userId
        _state.value = ProfileUiState(loading = true)
        loadJob = viewModelScope.launch {
            launch {
                userRepo.observeUser(userId).collect { user ->
                    if (activeUserId != userId) return@collect
                    val learned = reviewRepo.learnedCount(userId)
                    val mastered = reviewRepo.masteredCount(userId)
                    val dueToday = reviewRepo.dueCount(userId)
                    val todayReviews = reviewRepo.todayReviews(userId)
                    val todayCorrect = reviewRepo.todayCorrect(userId)
                    _state.update { state -> state.copy(
                        loading = false,
                        user = user,
                        learned = learned,
                        mastered = mastered,
                        dueToday = dueToday,
                        todayReviews = todayReviews,
                        todayCorrect = todayCorrect,
                    ) }
                }
            }
            launch {
                userRepo.observeAll().collect { all ->
                    _state.update { state -> state.copy(allUsers = all) }
                }
            }
            launch {
                reviewRepo.observeAchievements(userId).collect { achievements ->
                    if (activeUserId != userId) return@collect
                    _state.update { state -> state.copy(achievements = achievements) }
                }
            }
            launch {
                settings.dailyGoal(userId).collect { goal ->
                    if (activeUserId != userId) return@collect
                    _state.update { state -> state.copy(dailyGoal = goal) }
                }
            }
            launch {
                settings.practiceStyle(userId).collect { style ->
                    if (activeUserId != userId) return@collect
                    _state.update { state -> state.copy(practiceStyle = style) }
                }
            }
            launch {
                settings.phoneticHintEnabled(userId).collect { enabled ->
                    if (activeUserId != userId) return@collect
                    _state.update { state -> state.copy(phoneticHintEnabled = enabled) }
                }
            }
            launch {
                settings.reminderEnabled.collect { enabled ->
                    _state.update { state -> state.copy(reminderEnabled = enabled) }
                }
            }
            launch {
                settings.reminderHour.collect { hour ->
                    _state.update { state -> state.copy(reminderHour = hour) }
                }
            }
            launch {
                settings.settingsGuideWanted.collect { wanted ->
                    _state.update { state -> state.copy(settingsGuideWanted = wanted) }
                }
            }
            launch {
                settings.mimoVoice.collect { voice ->
                    _state.update { state -> state.copy(mimoVoice = voice) }
                }
            }
            launch {
                rewardRepo.observeEquipped(userId).collect { equipped ->
                    if (activeUserId != userId) return@collect
                    val frameEmoji = equipped?.frameKey?.let { key ->
                        FlairFrame.entries.find { it.key == key }?.emoji
                    }
                    val titleLabel = equipped?.titleKey?.let { key ->
                        FlairTitle.entries.find { it.key == key }?.let { appContext.flairTitleLabel(it) }
                    }
                    _state.update { state -> state.copy(
                        equippedFrameKey = equipped?.frameKey,
                        equippedFrameEmoji = frameEmoji,
                        equippedTitleLabel = titleLabel,
                    ) }
                }
            }
            launch {
                themeRepo.observeThemeState(userId).collect { theme ->
                    if (activeUserId != userId) return@collect
                    _state.update { state -> state.copy(
                        equippedTheme = theme.equipped,
                        unlockedThemes = theme.unlocked,
                        wordIslesStars = theme.totalWordIslesStars,
                    ) }
                }
            }
        }
    }

    fun setGoal(userId: Long, goal: Int) = viewModelScope.launch {
        settings.setDailyGoal(userId, goal)
    }

    fun setPracticeStyle(userId: Long, style: PracticeStyle) = viewModelScope.launch {
        settings.setPracticeStyle(userId, style)
    }

    fun setPhoneticHintEnabled(userId: Long, enabled: Boolean) = viewModelScope.launch {
        settings.setPhoneticHintEnabled(userId, enabled)
    }

    fun setReminderEnabled(enabled: Boolean, hour: Int) = viewModelScope.launch {
        settings.setReminderEnabled(enabled)
        if (enabled) scheduler.schedule(hour) else scheduler.cancel()
    }

    fun setReminderHour(hour: Int, enabled: Boolean) = viewModelScope.launch {
        settings.setReminderHour(hour)
        if (enabled) scheduler.schedule(hour)
    }

    fun setSettingsGuideWanted(wanted: Boolean) = viewModelScope.launch {
        // Optimistic update so Skip/Done feels instant even if DataStore Flow is delayed.
        _state.update { state -> state.copy(settingsGuideWanted = wanted) }
        settings.setSettingsGuideWanted(wanted)
    }

    /** Wipes this learner's learning record (progress, XP, streak, badges, Word Isles stars). */
    fun resetLearning(userId: Long) = viewModelScope.launch {
        if (activeUserId != userId) return@launch
        reviewRepo.resetAllLearning(userId)
    }

    fun setMimoVoice(voice: MimoVoice) = viewModelScope.launch {
        _state.update { state -> state.copy(mimoVoiceCacheCleared = false) }
        settings.setMimoVoice(voice)
    }

    fun clearMimoVoiceCache() = viewModelScope.launch {
        mimoTtsCache.clear()
        _state.update { state -> state.copy(mimoVoiceCacheCleared = true) }
    }

    fun equipTheme(userId: Long, themeId: AppThemeId) = viewModelScope.launch {
        if (activeUserId != userId) return@launch
        if (!AppThemeCatalog.isUnlocked(themeId, _state.value.wordIslesStars)) return@launch
        themeRepo.equip(userId, themeId)
    }

    fun updateAvatar(userId: Long, avatarKey: String) = viewModelScope.launch {
        if (activeUserId != userId) return@launch
        userRepo.updateAvatar(userId, avatarKey)
    }

    /**
     * Deletes another learner profile. Progress rows go with it via FK cascade; a locally-picked
     * avatar image is removed explicitly (ponytail: no cleanup for users deleted elsewhere).
     */
    fun deleteUser(userId: Long) = viewModelScope.launch {
        if (activeUserId == userId) return@launch
        val seed = userRepo.get(userId)?.avatarSeed
        userRepo.delete(userId)
        seed?.let { LocalAvatar.fileNameOf(it) }?.let { avatarImageStore.delete(it) }
    }

    fun updateAvatarImage(userId: Long, imageUri: Uri) = viewModelScope.launch {
        if (activeUserId != userId) return@launch
        val fileName = avatarImageStore.saveFromUri(imageUri) ?: return@launch
        val previous = _state.value.user?.avatarSeed?.let { LocalAvatar.fileNameOf(it) }
        userRepo.updateAvatarImage(userId, fileName)
        if (previous != null && previous != fileName) {
            avatarImageStore.delete(previous)
        }
    }
}

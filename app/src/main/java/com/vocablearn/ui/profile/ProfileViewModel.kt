package com.vocablearn.ui.profile

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
    val settingsGuideWanted: Boolean = true,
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
                    _state.value = _state.value.copy(
                        loading = false,
                        user = user,
                        learned = reviewRepo.learnedCount(userId),
                        mastered = reviewRepo.masteredCount(userId),
                        dueToday = reviewRepo.dueCount(userId),
                        todayReviews = reviewRepo.todayReviews(userId),
                        todayCorrect = reviewRepo.todayCorrect(userId),
                    )
                }
            }
            launch {
                userRepo.observeAll().collect { all ->
                    _state.value = _state.value.copy(allUsers = all)
                }
            }
            launch {
                reviewRepo.observeAchievements(userId).collect { achievements ->
                    if (activeUserId != userId) return@collect
                    _state.value = _state.value.copy(achievements = achievements)
                }
            }
            launch {
                settings.dailyGoal(userId).collect { goal ->
                    if (activeUserId != userId) return@collect
                    _state.value = _state.value.copy(dailyGoal = goal)
                }
            }
            launch {
                settings.practiceStyle(userId).collect { style ->
                    if (activeUserId != userId) return@collect
                    _state.value = _state.value.copy(practiceStyle = style)
                }
            }
            launch {
                settings.phoneticHintEnabled(userId).collect { enabled ->
                    if (activeUserId != userId) return@collect
                    _state.value = _state.value.copy(phoneticHintEnabled = enabled)
                }
            }
            launch {
                settings.reminderEnabled.collect { enabled ->
                    _state.value = _state.value.copy(reminderEnabled = enabled)
                }
            }
            launch {
                settings.reminderHour.collect { hour ->
                    _state.value = _state.value.copy(reminderHour = hour)
                }
            }
            launch {
                settings.settingsGuideWanted.collect { wanted ->
                    _state.value = _state.value.copy(settingsGuideWanted = wanted)
                }
            }
            launch {
                settings.mimoVoice.collect { voice ->
                    _state.value = _state.value.copy(mimoVoice = voice)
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
                    _state.value = _state.value.copy(
                        equippedFrameKey = equipped?.frameKey,
                        equippedFrameEmoji = frameEmoji,
                        equippedTitleLabel = titleLabel,
                    )
                }
            }
            launch {
                themeRepo.observeThemeState(userId).collect { theme ->
                    if (activeUserId != userId) return@collect
                    _state.value = _state.value.copy(
                        equippedTheme = theme.equipped,
                        unlockedThemes = theme.unlocked,
                        wordIslesStars = theme.totalWordIslesStars,
                    )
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
        _state.value = _state.value.copy(settingsGuideWanted = wanted)
        settings.setSettingsGuideWanted(wanted)
    }

    fun setMimoVoice(voice: MimoVoice) = viewModelScope.launch {
        _state.value = _state.value.copy(mimoVoiceCacheCleared = false)
        settings.setMimoVoice(voice)
    }

    fun clearMimoVoiceCache() = viewModelScope.launch {
        mimoTtsCache.clear()
        _state.value = _state.value.copy(mimoVoiceCacheCleared = true)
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
}

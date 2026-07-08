package com.vocablearn.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vocablearn.data.SettingsManager
import com.vocablearn.data.local.DayCount
import com.vocablearn.data.local.UserEntity
import com.vocablearn.data.repository.ReviewRepository
import com.vocablearn.data.repository.UserRepository
import com.vocablearn.data.repository.WordRepository
import com.vocablearn.domain.NextStep
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.vocablearn.domain.Badge

data class HomeUiState(
    val loading: Boolean = true,
    val user: UserEntity? = null,
    val nextStep: NextStep? = null,
    val dueToday: Int = 0,
    val learned: Int = 0,
    val mastered: Int = 0,
    val totalWords: Int = 0,
    val todayReviews: Int = 0,
    val todayCorrect: Int = 0,
    val dailyDone: Int = 0,
    val dailyGoal: Int = SettingsManager.DEFAULT_GOAL,
    val forecast: List<DayCount> = emptyList(),
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val userRepo: UserRepository,
    private val reviewRepo: ReviewRepository,
    private val wordRepo: WordRepository,
    private val settings: SettingsManager,
) : ViewModel() {

    private val _state = MutableStateFlow(HomeUiState(loading = true))
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    private val _badgeUnlocked = MutableSharedFlow<Badge>()
    val badgeUnlocked: SharedFlow<Badge> = _badgeUnlocked.asSharedFlow()

    private val _levelUp = MutableSharedFlow<Int>()
    val levelUp: SharedFlow<Int> = _levelUp.asSharedFlow()

    private var lastLevel = 0

    fun onBadgeUnlocked(badge: Badge) {
        viewModelScope.launch { _badgeUnlocked.emit(badge) }
    }

    fun load(userId: Long) {
        viewModelScope.launch {
            userRepo.observeUser(userId).collect { user ->
                val currentLevel = ((user?.totalXp ?: 0) / 100).toInt()
                if (lastLevel > 0 && currentLevel > lastLevel) {
                    _levelUp.emit(currentLevel)
                }
                lastLevel = currentLevel
                val total = wordRepo.totalWords()
                val next = reviewRepo.recommendNext(userId, total)
                _state.value = HomeUiState(
                    loading = false,
                    user = user,
                    nextStep = next,
                    dueToday = reviewRepo.dueCount(userId),
                    learned = reviewRepo.learnedCount(userId),
                    mastered = reviewRepo.masteredCount(userId),
                    totalWords = total,
                    todayReviews = reviewRepo.todayReviews(userId),
                    todayCorrect = reviewRepo.todayCorrect(userId),
                    dailyDone = reviewRepo.todayReviews(userId),
                    dailyGoal = settings.dailyGoalNow(userId),
                    forecast = reviewRepo.dueForecast(userId, 14),
                )
            }
        }
    }
}
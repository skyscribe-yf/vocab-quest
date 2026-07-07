package com.vocablearn.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vocablearn.data.local.AchievementEntity
import com.vocablearn.data.local.UserEntity
import com.vocablearn.data.repository.ReviewRepository
import com.vocablearn.data.repository.UserRepository
import dagger.hilt.android.lifecycle.HiltViewModel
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
)

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val userRepo: UserRepository,
    private val reviewRepo: ReviewRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(ProfileUiState(loading = true))
    val state: StateFlow<ProfileUiState> = _state.asStateFlow()

    fun load(userId: Long) {
        viewModelScope.launch {
            userRepo.observeUser(userId).collect { user ->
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
        viewModelScope.launch {
            userRepo.observeAll().collect { all ->
                _state.value = _state.value.copy(allUsers = all)
            }
        }
        viewModelScope.launch {
            reviewRepo.observeAchievements(userId).collect { achievements ->
                _state.value = _state.value.copy(achievements = achievements)
            }
        }
    }
}

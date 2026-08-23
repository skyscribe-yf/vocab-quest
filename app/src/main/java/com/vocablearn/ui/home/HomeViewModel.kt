package com.vocablearn.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vocablearn.data.SettingsManager
import com.vocablearn.data.local.DayCount
import com.vocablearn.data.local.UserEntity
import com.vocablearn.data.repository.QuestRepository
import com.vocablearn.data.repository.ReviewRepository
import com.vocablearn.data.repository.RewardRepository
import com.vocablearn.data.repository.UserRepository
import com.vocablearn.data.repository.WordRepository
import com.vocablearn.domain.curriculum.UnitCatalog
import com.vocablearn.domain.Badge
import com.vocablearn.domain.NextStep
import com.vocablearn.domain.quest.QuestProgress
import com.vocablearn.domain.quest.QuestRefreshSchedule
import com.vocablearn.domain.reward.ChestLoot
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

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
    val quests: List<QuestProgress> = emptyList(),
    val questEpochDay: Int? = null,
    val questsUnavailable: Boolean = false,
    val dailyChestAvailable: Boolean = false,
    val dailyChestEpochDay: Int? = null,
    val currentUnitId: String = UnitCatalog.DEFAULT_ID,
    val currentUnitUnseen: Int = 0,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val userRepo: UserRepository,
    private val reviewRepo: ReviewRepository,
    private val wordRepo: WordRepository,
    private val settings: SettingsManager,
    private val questRepo: QuestRepository,
    private val rewardRepo: RewardRepository,
    private val clock: Clock,
) : ViewModel() {

    private val _state = MutableStateFlow(HomeUiState(loading = true))
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    private val _badgeUnlocked = MutableSharedFlow<Badge>()
    val badgeUnlocked: SharedFlow<Badge> = _badgeUnlocked.asSharedFlow()

    private val _levelUp = MutableSharedFlow<Int>()
    val levelUp: SharedFlow<Int> = _levelUp.asSharedFlow()

    private val _chestLoot = MutableSharedFlow<ChestLoot>()
    val chestLoot: SharedFlow<ChestLoot> = _chestLoot.asSharedFlow()

    private var lastLevel = 0
    private var activeUserId: Long? = null
    private var loadJob: Job? = null

    fun onBadgeUnlocked(badge: Badge) {
        viewModelScope.launch { _badgeUnlocked.emit(badge) }
    }

    fun nextQuestRefreshDelayMillis(): Long =
        QuestRefreshSchedule.delayMillis(clock.instant(), ZoneId.systemDefault())

    fun load(userId: Long) {
        loadJob?.cancel()
        if (activeUserId != userId) {
            activeUserId = userId
            lastLevel = 0
            _state.value = HomeUiState(loading = true)
        } else {
            _state.update { it.copy(loading = true, questsUnavailable = false) }
        }

        loadJob = viewModelScope.launch {
            userRepo.observeUser(userId).collect { user ->
                if (activeUserId != userId) return@collect

                val currentLevel = ((user?.totalXp ?: 0) / 100).toInt()
                if (lastLevel > 0 && currentLevel > lastLevel) {
                    _levelUp.emit(currentLevel)
                }
                if (activeUserId != userId) return@collect
                lastLevel = currentLevel
                val total = wordRepo.totalWords(userId)
                val next = reviewRepo.recommendNext(userId, total)
                val previousState = _state.value
                // Same local-day computation quests use, shared with the daily chest below so
                // both features agree on what "today" means (see RewardRepository.currentEpochDay).
                val today = QuestRefreshSchedule.epochDay(clock.instant(), ZoneId.systemDefault())
                var questEpochDay: Int? = null
                var questsUnavailable = false
                val quests = try {
                    val snapshot = questRepo.todayQuestSnapshot(userId)
                    questEpochDay = snapshot.epochDay
                    snapshot.progress
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    questsUnavailable = true
                    if (previousState.questEpochDay == today) {
                        questEpochDay = previousState.questEpochDay
                        previousState.quests
                    } else {
                        emptyList()
                    }
                }
                val dailyChestAvailable = !rewardRepo.isDailyChestClaimed(userId, today)
                val currentUnitId = settings.currentUnitIdNow(userId)
                val currentUnitUnseen = reviewRepo.newRemaining(
                    userId,
                    UnitCatalog.scopeFor(UnitCatalog.resolve(currentUnitId)),
                )
                if (activeUserId != userId) return@collect
                val loadedState = HomeUiState(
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
                    quests = quests,
                    questEpochDay = questEpochDay,
                    questsUnavailable = questsUnavailable,
                    dailyChestAvailable = dailyChestAvailable,
                    dailyChestEpochDay = today,
                    currentUnitId = currentUnitId,
                    currentUnitUnseen = currentUnitUnseen,
                )
                if (activeUserId != userId) return@collect
                _state.value = loadedState
            }
        }
    }

    /** Opens the daily chest if not already claimed today; emits [chestLoot] for the dialog/confetti. */
    fun openDailyChest(userId: Long) {
        if (activeUserId != userId) return
        // Reuse the local day computed by the last load() so the open matches what the
        // availability check saw, even if real time crosses midnight in between.
        val epochDay = _state.value.dailyChestEpochDay ?: return
        viewModelScope.launch {
            val loot = rewardRepo.openDailyChest(userId, epochDay) ?: return@launch
            if (activeUserId != userId) return@launch
            _state.update { it.copy(dailyChestAvailable = false) }
            _chestLoot.emit(loot)
        }
    }
}
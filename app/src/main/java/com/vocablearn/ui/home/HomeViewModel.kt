package com.vocablearn.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vocablearn.data.SettingsManager
import com.vocablearn.data.local.DayCount
import com.vocablearn.data.local.UserEntity
import com.vocablearn.data.repository.AdventureRepository
import com.vocablearn.data.repository.QuestRepository
import com.vocablearn.data.repository.ReviewRepository
import com.vocablearn.data.repository.UserRepository
import com.vocablearn.data.repository.WordRepository
import com.vocablearn.domain.Badge
import com.vocablearn.domain.NextStep
import com.vocablearn.domain.quest.QuestProgress
import com.vocablearn.domain.quest.QuestRefreshSchedule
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
    val adventureAvailable: Boolean = false,
    val adventureEpisodeTitle: String? = null,
    val adventureProgressLabel: String? = null,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val userRepo: UserRepository,
    private val reviewRepo: ReviewRepository,
    private val wordRepo: WordRepository,
    private val settings: SettingsManager,
    private val questRepo: QuestRepository,
    private val adventureRepo: AdventureRepository,
    private val clock: Clock,
) : ViewModel() {

    private val _state = MutableStateFlow(HomeUiState(loading = true))
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    private val _badgeUnlocked = MutableSharedFlow<Badge>()
    val badgeUnlocked: SharedFlow<Badge> = _badgeUnlocked.asSharedFlow()

    private val _levelUp = MutableSharedFlow<Int>()
    val levelUp: SharedFlow<Int> = _levelUp.asSharedFlow()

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
                    val currentEpochDay = QuestRefreshSchedule.epochDay(
                        clock.instant(),
                        ZoneId.systemDefault(),
                    )
                    if (previousState.questEpochDay == currentEpochDay) {
                        questEpochDay = previousState.questEpochDay
                        previousState.quests
                    } else {
                        emptyList()
                    }
                }
                val adventureSnap = try {
                    adventureRepo.snapshot(userId)
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    null
                }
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
                    adventureAvailable = adventureSnap != null,
                    adventureEpisodeTitle = adventureSnap?.currentEpisode?.title
                        ?: adventureSnap?.season?.title,
                    adventureProgressLabel = adventureSnap?.let { snap ->
                        val done = snap.progress.completedEpisodeIds.size
                        val totalEpisodes = snap.season.episodes.size
                        val node = snap.currentNode?.title
                        if (node != null) "$node · $done/$totalEpisodes episodes"
                        else "$done/$totalEpisodes episodes"
                    },
                )
                if (activeUserId != userId) return@collect
                _state.value = loadedState
            }
        }
    }
}
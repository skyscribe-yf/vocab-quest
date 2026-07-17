package com.vocablearn.ui.wordisles

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vocablearn.data.repository.AdventureRepository
import com.vocablearn.data.repository.AdventureSnapshot
import com.vocablearn.data.repository.SessionResult
import com.vocablearn.data.repository.TrailAnswerResult
import com.vocablearn.data.repository.TrailCompletionResult
import com.vocablearn.data.repository.TrailLoadResult
import com.vocablearn.data.repository.TrailPhase
import com.vocablearn.data.repository.TrailRepository
import com.vocablearn.data.repository.TrailSession
import com.vocablearn.data.repository.TrailUnavailableReason
import com.vocablearn.domain.ReviewGrade
import com.vocablearn.domain.adventure.AdventureNextAction
import com.vocablearn.domain.adventure.AdventureNode
import com.vocablearn.domain.adventure.DialogueLine
import com.vocablearn.domain.adventure.StoryChoice
import com.vocablearn.domain.practice.AnswerCheck
import com.vocablearn.domain.practice.PracticeGrading
import com.vocablearn.domain.practice.PracticeQuestion
import com.vocablearn.domain.wordisles.WordIsland
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class WordIslesPhase {
    LOADING,
    MAP,
    ADVENTURE_HUB,
    DIALOGUE,
    PREPARE,
    EPISODE_MAP,
    QUESTION,
    FEEDBACK,
    SETTLING,
    RESULTS,
    UNAVAILABLE,
    ERROR,
}

enum class WordIslesError {
    MAP_LOAD,
    TRAIL_CREATION,
    ABANDON,
    ADVANCE,
    ANSWER,
    ADVENTURE,
}

data class WordIslesIslandUiState(
    val island: WordIsland,
    val stars: Int,
    val completedTrails: Int,
)

data class WordIslesFeedback(
    val correct: Boolean,
    val xpEarned: Long,
)

data class AdventureHubUi(
    val seasonTitle: String,
    val theme: String,
    val episodeTitle: String?,
    val episodeSynopsis: String?,
    val completedEpisodes: Int,
    val totalEpisodes: Int,
    val journal: List<String>,
    val canContinue: Boolean,
)

data class WordIslesUiState(
    val phase: WordIslesPhase = WordIslesPhase.LOADING,
    val totalStars: Int = 0,
    val islands: List<WordIslesIslandUiState> = emptyList(),
    val activeTrail: TrailSession? = null,
    val question: PracticeQuestion? = null,
    val feedback: WordIslesFeedback? = null,
    val showAbandonConfirmation: Boolean = false,
    val unavailableReason: TrailUnavailableReason? = null,
    val resultStars: Int = 0,
    val resultTrailXp: Long = 0L,
    val newlyRestoredLandmarks: List<String> = emptyList(),
    val sessionResult: SessionResult? = null,
    val answering: Boolean = false,
    val advancing: Boolean = false,
    val startingIslandId: String? = null,
    val abandoning: Boolean = false,
    val settlingMessage: String = "",
    val canRetrySettlement: Boolean = false,
    val error: WordIslesError? = null,
    val adventureAvailable: Boolean = false,
    val adventureHub: AdventureHubUi? = null,
    val adventureDialogue: List<DialogueLine> = emptyList(),
    val adventureChoices: List<StoryChoice> = emptyList(),
    val adventureNodeTitle: String = "",
    val adventureEpisodeTitle: String = "",
    val preparationDone: Int = 0,
    val preparationTarget: Int = 0,
    val episodeNodes: List<AdventureNode> = emptyList(),
    val currentAdventureNodeId: String? = null,
    val completedAdventureNodeIds: Set<String> = emptySet(),
    val storyMode: Boolean = false,
)

@HiltViewModel
class WordIslesViewModel @Inject constructor(
    private val trailRepository: TrailRepository,
    private val adventureRepository: AdventureRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(WordIslesUiState())
    val state: StateFlow<WordIslesUiState> = _state.asStateFlow()

    private var activeUserId: Long? = null
    private var sessionGeneration = 0L
    private var loadJob: Job? = null

    fun start(userId: Long) {
        if (activeUserId == userId) return
        loadJob?.cancel()
        sessionGeneration += 1
        activeUserId = userId
        _state.value = WordIslesUiState()
        loadMap(currentSession())
    }

    private fun loadMap(session: WordIslesSession) {
        loadJob = viewModelScope.launch {
            try {
                val progress = trailRepository.islandProgress(session.userId)
                if (!isCurrent(session)) return@launch
                val adventure = adventureRepository.snapshot(session.userId)
                val mapState = WordIslesUiState(
                    totalStars = progress.totalStars,
                    islands = progress.islands.map {
                        WordIslesIslandUiState(
                            island = it.island,
                            stars = it.stars,
                            completedTrails = it.completedTrails,
                        )
                    },
                    adventureAvailable = adventure != null,
                )
                when (val loaded = trailRepository.loadActiveTrail(session.userId)) {
                    null -> if (isCurrent(session)) {
                        _state.value = mapState.copy(phase = WordIslesPhase.MAP)
                    }

                    is TrailLoadResult.Active -> {
                        if (!isCurrent(session)) return@launch
                        if (loaded.trail.phase == TrailPhase.SETTLING) {
                            _state.value = mapState.copy(
                                phase = WordIslesPhase.SETTLING,
                                activeTrail = loaded.trail,
                                storyMode = loaded.trail.adventureNodeId != null,
                                settlingMessage = "Finishing your adventure…",
                            )
                            recoverSettlingTrail(session)
                        } else {
                            _state.value = mapState.copy(
                                phase = WordIslesPhase.MAP,
                                activeTrail = loaded.trail,
                                storyMode = loaded.trail.adventureNodeId != null,
                            )
                        }
                    }

                    is TrailLoadResult.Unavailable -> {
                        if (isCurrent(session)) {
                            _state.value = mapState.copy(
                                phase = WordIslesPhase.UNAVAILABLE,
                                unavailableReason = loaded.reason,
                            )
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                showOperationError(session, WordIslesError.MAP_LOAD)
            }
        }
    }

    private data class WordIslesSession(
        val userId: Long,
        val generation: Long,
    )

    private fun currentSession(): WordIslesSession =
        WordIslesSession(
            userId = requireNotNull(activeUserId),
            generation = sessionGeneration,
        )

    private fun isCurrent(session: WordIslesSession): Boolean =
        activeUserId == session.userId && sessionGeneration == session.generation

    fun retryAfterError() {
        if (activeUserId == null || _state.value.phase != WordIslesPhase.ERROR) return
        _state.value = WordIslesUiState()
        loadMap(currentSession())
    }

    private fun showOperationError(session: WordIslesSession, error: WordIslesError) {
        if (!isCurrent(session)) return
        _state.value = WordIslesUiState(
            phase = WordIslesPhase.ERROR,
            totalStars = _state.value.totalStars,
            islands = _state.value.islands,
            adventureAvailable = _state.value.adventureAvailable,
            error = error,
        )
    }

    fun openAdventure() {
        val userId = activeUserId ?: return
        val session = currentSession()
        viewModelScope.launch {
            try {
                val snap = adventureRepository.startOrResumeSeason(userId)
                    ?: run {
                        showOperationError(session, WordIslesError.ADVENTURE)
                        return@launch
                    }
                if (isCurrent(session)) showAdventureSnapshot(snap)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                showOperationError(session, WordIslesError.ADVENTURE)
            }
        }
    }

    fun backToIslandMap() {
        val session = currentSession()
        _state.update {
            it.copy(
                phase = WordIslesPhase.MAP,
                adventureHub = null,
                adventureDialogue = emptyList(),
                adventureChoices = emptyList(),
                storyMode = false,
            )
        }
        loadMap(session)
    }

    fun continueAdventureNode() {
        val userId = activeUserId ?: return
        val session = currentSession()
        viewModelScope.launch {
            try {
                val snap = adventureRepository.snapshot(userId) ?: return@launch
                if (!isCurrent(session)) return@launch
                when (snap.nextAction?.type) {
                    AdventureNextAction.Type.STORY,
                    AdventureNextAction.Type.CAMP,
                    -> showDialogue(snap)

                    AdventureNextAction.Type.PREPARE -> showPrepare(snap)
                    AdventureNextAction.Type.ENCOUNTER,
                    AdventureNextAction.Type.DISCOVERY,
                    AdventureNextAction.Type.BOSS,
                    -> startStoryEncounter(session)

                    AdventureNextAction.Type.EPISODE_COMPLETE,
                    null,
                    -> showAdventureSnapshot(snap)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                showOperationError(session, WordIslesError.ADVENTURE)
            }
        }
    }

    fun chooseStory(choiceId: String) {
        val userId = activeUserId ?: return
        val session = currentSession()
        viewModelScope.launch {
            try {
                val snap = adventureRepository.applyChoice(userId, choiceId) ?: return@launch
                if (isCurrent(session)) showAdventureSnapshot(snap)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                showOperationError(session, WordIslesError.ADVENTURE)
            }
        }
    }

    fun advanceDialogue() {
        val userId = activeUserId ?: return
        val session = currentSession()
        viewModelScope.launch {
            try {
                val snap = adventureRepository.advanceStoryOrCamp(userId) ?: return@launch
                if (isCurrent(session)) showAdventureSnapshot(snap)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                showOperationError(session, WordIslesError.ADVENTURE)
            }
        }
    }

    fun refreshPreparation() {
        val userId = activeUserId ?: return
        val session = currentSession()
        viewModelScope.launch {
            try {
                adventureRepository.completePreparationIfReady(userId)
                val snap = adventureRepository.snapshot(userId) ?: return@launch
                if (isCurrent(session)) showAdventureSnapshot(snap)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                showOperationError(session, WordIslesError.ADVENTURE)
            }
        }
    }

    fun skipDiscovery() {
        val userId = activeUserId ?: return
        val session = currentSession()
        viewModelScope.launch {
            try {
                val snap = adventureRepository.skipDiscovery(userId) ?: return@launch
                if (isCurrent(session)) showAdventureSnapshot(snap)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                showOperationError(session, WordIslesError.ADVENTURE)
            }
        }
    }

    private fun showAdventureSnapshot(snap: AdventureSnapshot) {
        val hub = AdventureHubUi(
            seasonTitle = snap.season.title,
            theme = snap.season.theme,
            episodeTitle = snap.currentEpisode?.title,
            episodeSynopsis = snap.currentEpisode?.synopsis,
            completedEpisodes = snap.progress.completedEpisodeIds.size,
            totalEpisodes = snap.season.episodes.size,
            journal = snap.progress.journalUnlocked,
            canContinue = snap.nextAction != null &&
                snap.nextAction.type != AdventureNextAction.Type.EPISODE_COMPLETE,
        )
        val base = _state.value.copy(
            adventureAvailable = true,
            adventureHub = hub,
            adventureEpisodeTitle = snap.currentEpisode?.title.orEmpty(),
            episodeNodes = snap.currentEpisode?.nodes.orEmpty(),
            currentAdventureNodeId = snap.progress.currentNodeId,
            completedAdventureNodeIds = snap.progress.completedNodeIds,
            storyMode = true,
            error = null,
        )
        when (snap.nextAction?.type) {
            AdventureNextAction.Type.STORY,
            AdventureNextAction.Type.CAMP,
            -> _state.value = base.copy(
                phase = WordIslesPhase.DIALOGUE,
                adventureDialogue = snap.visibleDialogue,
                adventureChoices = snap.currentNode?.choices.orEmpty(),
                adventureNodeTitle = snap.currentNode?.title.orEmpty(),
            )

            AdventureNextAction.Type.PREPARE -> _state.value = base.copy(
                phase = WordIslesPhase.PREPARE,
                adventureNodeTitle = snap.currentNode?.title.orEmpty(),
                preparationDone = snap.nextAction.preparationDone,
                preparationTarget = snap.nextAction.preparationTarget,
            )

            AdventureNextAction.Type.ENCOUNTER,
            AdventureNextAction.Type.DISCOVERY,
            AdventureNextAction.Type.BOSS,
            -> _state.value = base.copy(
                phase = WordIslesPhase.EPISODE_MAP,
                adventureNodeTitle = snap.currentNode?.title.orEmpty(),
            )

            AdventureNextAction.Type.EPISODE_COMPLETE,
            null,
            -> _state.value = base.copy(phase = WordIslesPhase.ADVENTURE_HUB)
        }
    }

    private fun showDialogue(snap: AdventureSnapshot) {
        showAdventureSnapshot(snap)
    }

    private fun showPrepare(snap: AdventureSnapshot) {
        showAdventureSnapshot(snap)
    }

    private fun startStoryEncounter(session: WordIslesSession) {
        viewModelScope.launch {
            try {
                when (val result = adventureRepository.startCurrentEncounter(session.userId)) {
                    is TrailLoadResult.Active -> showTrail(session, result.trail, storyMode = true)
                    is TrailLoadResult.Unavailable -> {
                        if (!isCurrent(session)) return@launch
                        _state.value = _state.value.copy(
                            phase = WordIslesPhase.UNAVAILABLE,
                            unavailableReason = result.reason,
                            storyMode = true,
                        )
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                showOperationError(session, WordIslesError.TRAIL_CREATION)
            }
        }
    }

    fun resumeTrail() {
        if (activeUserId == null) return
        val trail = _state.value.activeTrail ?: return
        showTrail(currentSession(), trail, storyMode = trail.adventureNodeId != null)
    }

    private fun showTrail(
        session: WordIslesSession,
        trail: TrailSession,
        storyMode: Boolean = trail.adventureNodeId != null,
    ) {
        if (!isCurrent(session)) return
        val step = trail.steps.getOrNull(trail.currentPosition) ?: return
        val phase = when (trail.phase) {
            TrailPhase.QUESTION -> WordIslesPhase.QUESTION
            TrailPhase.FEEDBACK -> WordIslesPhase.FEEDBACK
            TrailPhase.SETTLING -> return
        }
        _state.value = _state.value.copy(
            phase = phase,
            activeTrail = trail,
            question = step.question,
            feedback = if (phase == WordIslesPhase.FEEDBACK) {
                step.correct?.let { WordIslesFeedback(it, step.xpEarned) }
            } else {
                null
            },
            answering = false,
            advancing = false,
            startingIslandId = null,
            abandoning = false,
            settlingMessage = "",
            canRetrySettlement = false,
            error = null,
            storyMode = storyMode,
        )
    }

    fun requestAbandon() {
        if (
            _state.value.activeTrail == null ||
            _state.value.phase == WordIslesPhase.SETTLING ||
            _state.value.abandoning
        ) {
            return
        }
        _state.value = _state.value.copy(showAbandonConfirmation = true)
    }

    fun dismissAbandon() {
        if (_state.value.abandoning) return
        _state.value = _state.value.copy(showAbandonConfirmation = false)
    }

    fun confirmAbandon() {
        val userId = activeUserId ?: return
        val session = currentSession()
        if (!_state.value.showAbandonConfirmation || _state.value.abandoning) return
        val wasStory = _state.value.storyMode
        _state.value = _state.value.copy(abandoning = true)
        viewModelScope.launch {
            try {
                if (trailRepository.abandonTrail(userId) && isCurrent(session)) {
                    if (wasStory) {
                        val snap = adventureRepository.snapshot(userId)
                        if (snap != null) showAdventureSnapshot(snap)
                        else loadMap(session)
                    } else {
                        _state.value = _state.value.copy(
                            phase = WordIslesPhase.MAP,
                            activeTrail = null,
                            question = null,
                            feedback = null,
                            showAbandonConfirmation = false,
                            abandoning = false,
                            storyMode = false,
                        )
                    }
                } else {
                    showOperationError(session, WordIslesError.ABANDON)
                }
            } catch (cancelled: CancellationException) {
                if (isCurrent(session)) _state.update { it.copy(abandoning = false) }
                throw cancelled
            } catch (_: Exception) {
                showOperationError(session, WordIslesError.ABANDON)
            }
        }
    }

    fun answerChoice(option: String) {
        val question = _state.value.question ?: return
        submitAnswer(PracticeGrading.gradeForChoice(option == question.answer))
    }

    fun answerText(text: String) {
        val question = _state.value.question ?: return
        submitAnswer(PracticeGrading.gradeFor(AnswerCheck.match(text, question.answer)))
    }

    private fun submitAnswer(grade: ReviewGrade) {
        val current = _state.value
        val trail = current.activeTrail ?: return
        val userId = activeUserId ?: return
        val session = currentSession()
        if (current.phase != WordIslesPhase.QUESTION || current.answering) return
        _state.update { it.copy(answering = true) }
        viewModelScope.launch {
            try {
                when (val result = trailRepository.answerCurrentQuestion(userId, trail.currentPosition, grade)) {
                    is TrailAnswerResult.Graded -> {
                        if (!isCurrent(session)) return@launch
                        showTrail(session, result.trail)
                        _state.update { it.copy(answering = false) }
                    }

                    TrailAnswerResult.NoActiveTrail,
                    TrailAnswerResult.AlreadyAnswered,
                    TrailAnswerResult.InvalidTrail,
                    -> {
                        if (!isCurrent(session)) return@launch
                        _state.update {
                            it.copy(
                                phase = WordIslesPhase.UNAVAILABLE,
                                activeTrail = null,
                                question = null,
                                feedback = null,
                                unavailableReason = TrailUnavailableReason.INVALID_TRAIL,
                                answering = false,
                            )
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                if (isCurrent(session)) _state.update { it.copy(answering = false) }
                throw cancelled
            } catch (_: Exception) {
                showOperationError(session, WordIslesError.ANSWER)
            }
        }
    }

    fun next() {
        val trail = _state.value.activeTrail ?: return
        val userId = activeUserId ?: return
        val session = currentSession()
        if (_state.value.phase != WordIslesPhase.FEEDBACK) return
        if (trail.currentPosition == trail.steps.lastIndex) {
            _state.update {
                it.copy(
                    phase = WordIslesPhase.SETTLING,
                    showAbandonConfirmation = false,
                    settlingMessage = "Finishing your adventure…",
                    canRetrySettlement = false,
                )
            }
            viewModelScope.launch {
                try {
                    val completion = if (_state.value.storyMode) {
                        adventureRepository.completeCurrentEncounter(userId)
                    } else {
                        trailRepository.completeTrail(userId)
                    }
                    showCompletion(session, completion)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    showRetryableSettlement(session)
                }
            }
            return
        }
        if (_state.value.advancing) return
        _state.update { it.copy(advancing = true) }
        viewModelScope.launch {
            try {
                if (!trailRepository.advanceFromFeedback(userId, trail.currentPosition)) {
                    if (!isCurrent(session)) return@launch
                    _state.value = _state.value.copy(
                        phase = WordIslesPhase.UNAVAILABLE,
                        unavailableReason = TrailUnavailableReason.INVALID_TRAIL,
                        advancing = false,
                    )
                    return@launch
                }
                when (val loaded = trailRepository.loadActiveTrail(userId)) {
                    is TrailLoadResult.Active -> showTrail(session, loaded.trail)
                    null,
                    is TrailLoadResult.Unavailable,
                    -> {
                        if (!isCurrent(session)) return@launch
                        _state.value = _state.value.copy(
                            phase = WordIslesPhase.UNAVAILABLE,
                            activeTrail = null,
                            question = null,
                            feedback = null,
                            unavailableReason = TrailUnavailableReason.INVALID_TRAIL,
                            advancing = false,
                        )
                    }
                }
            } catch (cancelled: CancellationException) {
                if (isCurrent(session)) _state.update { it.copy(advancing = false) }
                throw cancelled
            } catch (_: Exception) {
                showOperationError(session, WordIslesError.ADVANCE)
            }
        }
    }

    private suspend fun recoverSettlingTrail(session: WordIslesSession) {
        try {
            val completion = if (_state.value.storyMode) {
                adventureRepository.resumeSettlingEncounter(session.userId)
            } else {
                trailRepository.resumeSettlingTrail(session.userId)
            }
            showCompletion(session, completion)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            showRetryableSettlement(session)
        }
    }

    fun retrySettlement() {
        val userId = activeUserId ?: return
        val session = currentSession()
        if (_state.value.phase != WordIslesPhase.SETTLING || !_state.value.canRetrySettlement) return
        _state.update {
            it.copy(
                settlingMessage = "Trying to finish your rewards…",
                canRetrySettlement = false,
            )
        }
        viewModelScope.launch {
            try {
                when (val loaded = trailRepository.loadActiveTrail(userId)) {
                    is TrailLoadResult.Active -> {
                        if (!isCurrent(session)) return@launch
                        when (loaded.trail.phase) {
                            TrailPhase.FEEDBACK,
                            TrailPhase.QUESTION,
                            -> showTrail(session, loaded.trail)

                            TrailPhase.SETTLING -> {
                                _state.update {
                                    it.copy(
                                        phase = WordIslesPhase.SETTLING,
                                        activeTrail = loaded.trail,
                                        storyMode = loaded.trail.adventureNodeId != null,
                                    )
                                }
                                recoverSettlingTrail(session)
                            }
                        }
                    }

                    null,
                    is TrailLoadResult.Unavailable,
                    -> showTerminalSettlementUnavailable(session)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                showRetryableSettlement(session)
            }
        }
    }

    private fun showRetryableSettlement(session: WordIslesSession) {
        if (!isCurrent(session)) return
        _state.update {
            it.copy(
                phase = WordIslesPhase.SETTLING,
                settlingMessage = "We can recover this completed trail. Tap Try again to finish it.",
                canRetrySettlement = true,
            )
        }
    }

    private fun showCompletion(session: WordIslesSession, completion: TrailCompletionResult) {
        if (!isCurrent(session)) return
        when (completion) {
            is TrailCompletionResult.Completed -> {
                _state.value = _state.value.copy(
                    phase = WordIslesPhase.RESULTS,
                    activeTrail = null,
                    question = null,
                    feedback = null,
                    resultStars = completion.stars,
                    resultTrailXp = completion.trailXp,
                    newlyRestoredLandmarks = completion.newlyRestoredLandmarks,
                    sessionResult = completion.session,
                )
            }

            TrailCompletionResult.NotReady,
            TrailCompletionResult.InvalidTrail,
            -> showTerminalSettlementUnavailable(session)
        }
    }

    private fun showTerminalSettlementUnavailable(session: WordIslesSession) {
        if (!isCurrent(session)) return
        _state.update {
            it.copy(
                phase = WordIslesPhase.UNAVAILABLE,
                activeTrail = null,
                question = null,
                feedback = null,
                showAbandonConfirmation = false,
                unavailableReason = TrailUnavailableReason.INVALID_TRAIL,
                settlingMessage = "",
                canRetrySettlement = false,
            )
        }
    }

    fun afterResultsContinue() {
        val userId = activeUserId ?: return
        val session = currentSession()
        if (_state.value.storyMode) {
            viewModelScope.launch {
                val snap = adventureRepository.snapshot(userId)
                if (snap != null && isCurrent(session)) showAdventureSnapshot(snap)
                else loadMap(session)
            }
        } else {
            loadMap(session)
        }
    }

    fun startIsland(island: WordIsland) {
        val userId = activeUserId ?: return
        val session = currentSession()
        if (_state.value.phase != WordIslesPhase.MAP || _state.value.startingIslandId != null) return
        _state.update { it.copy(startingIslandId = island.id) }
        viewModelScope.launch {
            try {
                when (val result = trailRepository.getOrCreateTrail(userId, island.id)) {
                    is TrailLoadResult.Active -> {
                        showTrail(session, result.trail, storyMode = false)
                    }

                    is TrailLoadResult.Unavailable -> {
                        if (!isCurrent(session)) return@launch
                        _state.value = _state.value.copy(
                            phase = WordIslesPhase.UNAVAILABLE,
                            unavailableReason = result.reason,
                            startingIslandId = null,
                        )
                    }
                }
            } catch (cancelled: CancellationException) {
                if (isCurrent(session)) _state.update { it.copy(startingIslandId = null) }
                throw cancelled
            } catch (_: Exception) {
                showOperationError(session, WordIslesError.TRAIL_CREATION)
            }
        }
    }
}

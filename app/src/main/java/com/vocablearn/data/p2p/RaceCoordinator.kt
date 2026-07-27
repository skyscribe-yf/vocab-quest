package com.vocablearn.data.p2p

import com.vocablearn.data.local.WordWithProgress
import com.vocablearn.data.p2p.protocol.RaceAnswerMessage
import com.vocablearn.data.p2p.protocol.RaceEndMessage
import com.vocablearn.data.p2p.protocol.RaceLobbyMessage
import com.vocablearn.data.p2p.protocol.RaceReadyMessage
import com.vocablearn.data.p2p.protocol.RaceStandingsMessage
import com.vocablearn.data.p2p.protocol.RaceStartMessage
import com.vocablearn.data.p2p.protocol.ProtocolValidator
import com.vocablearn.data.repository.ReviewRepository
import com.vocablearn.data.repository.WordRepository
import com.vocablearn.data.repository.toCard
import com.vocablearn.domain.practice.AnswerCheck
import com.vocablearn.domain.practice.InputKind
import com.vocablearn.domain.practice.PracticeGrading
import com.vocablearn.domain.practice.PracticeQuestion
import com.vocablearn.domain.race.RaceAnswerReport
import com.vocablearn.domain.race.RaceLevel
import com.vocablearn.domain.race.RacePhase
import com.vocablearn.domain.race.RacePlayerStatus
import com.vocablearn.domain.race.RaceQuestionSelector
import com.vocablearn.domain.race.RaceRules
import com.vocablearn.domain.race.RaceScoring
import com.vocablearn.domain.race.RaceStanding
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

data class RaceUiState(
    val phase: RacePhase = RacePhase.LOBBY,
    val raceId: String? = null,
    val level: RaceLevel = RaceLevel.EASY,
    val isHost: Boolean = false,
    val players: List<RaceStanding> = emptyList(),
    val questionIndex: Int = 0,
    val question: PracticeQuestion? = null,
    val timeLimitMs: Long = 0L,
    val questionStartedAt: Long = 0L,
    val startAtEpochMs: Long = 0L,
    val lastPoints: Int = 0,
    val error: String? = null,
)

/**
 * Host-authoritative personalized race. Each device freezes its own 10-card set;
 * only scores/readiness travel over the wire.
 */
@Singleton
class RaceCoordinator @Inject constructor(
    private val reviewRepo: ReviewRepository,
    private val wordRepo: WordRepository,
    private val transport: PeerTransport,
) {
    private val _state = MutableStateFlow(RaceUiState())
    val state: StateFlow<RaceUiState> = _state.asStateFlow()

    private var localCards: List<WordWithProgress> = emptyList()
    private var localUserId: Long = 0L
    private var localLearnerSyncId: String = ""
    private var localDeviceId: String = ""
    private var speechAvailable: Boolean = true
    private val answers = mutableMapOf<Int, RaceAnswerReport>()

    suspend fun createLobby(
        level: RaceLevel,
        hostDeviceId: String,
        hostLearnerSyncId: String,
        hostDisplayName: String,
        userId: Long,
    ) {
        localUserId = userId
        localDeviceId = hostDeviceId
        localLearnerSyncId = hostLearnerSyncId
        val raceId = UUID.randomUUID().toString()
        val host = RaceStanding(
            deviceId = hostDeviceId,
            learnerSyncId = hostLearnerSyncId,
            displayName = hostDisplayName,
            status = RacePlayerStatus.READY,
        )
        _state.value = RaceUiState(
            phase = RacePhase.LOBBY,
            raceId = raceId,
            level = level,
            isHost = true,
            players = listOf(host),
        )
        broadcastLobby()
    }

    suspend fun joinLobby(
        lobby: RaceLobbyMessage,
        deviceId: String,
        learnerSyncId: String,
        displayName: String,
        userId: Long,
    ) {
        if (ProtocolValidator.isDuplicateLearner(lobby.players, learnerSyncId)) {
            _state.update { it.copy(error = "That learner is already in this race") }
            return
        }
        if (!RaceRules.isValidPlayerCount(lobby.players.size + 1) &&
            lobby.players.none { it.deviceId == deviceId }
        ) {
            _state.update { it.copy(error = "Race is full") }
            return
        }
        localUserId = userId
        localDeviceId = deviceId
        localLearnerSyncId = learnerSyncId
        val players = lobby.players.filterNot { it.deviceId == deviceId } + RaceStanding(
            deviceId = deviceId,
            learnerSyncId = learnerSyncId,
            displayName = displayName,
            status = RacePlayerStatus.JOINED,
        )
        _state.value = RaceUiState(
            phase = RacePhase.LOBBY,
            raceId = lobby.raceId,
            level = lobby.level,
            isHost = false,
            players = players,
        )
        val ready = RaceReadyMessage(
            messageId = UUID.randomUUID().toString(),
            sentAt = System.currentTimeMillis(),
            raceId = lobby.raceId,
            deviceId = deviceId,
            learnerSyncId = learnerSyncId,
            displayName = displayName,
            ready = false,
        )
        transport.connectedDeviceIds().forEach { transport.send(it, ready) }
    }

    suspend fun setReady(ready: Boolean) {
        val s = _state.value
        val raceId = s.raceId ?: return
        _state.update {
            it.copy(
                players = it.players.map { p ->
                    if (p.deviceId == localDeviceId) {
                        p.copy(status = if (ready) RacePlayerStatus.READY else RacePlayerStatus.JOINED)
                    } else p
                },
            )
        }
        val msg = RaceReadyMessage(
            messageId = UUID.randomUUID().toString(),
            sentAt = System.currentTimeMillis(),
            raceId = raceId,
            deviceId = localDeviceId,
            learnerSyncId = localLearnerSyncId,
            displayName = s.players.firstOrNull { it.deviceId == localDeviceId }?.displayName.orEmpty(),
            ready = ready,
        )
        transport.connectedDeviceIds().forEach { transport.send(it, msg) }
        if (s.isHost) maybeStart()
    }

    suspend fun onReadyMessage(msg: RaceReadyMessage) {
        if (msg.raceId != _state.value.raceId) return
        if (ProtocolValidator.isDuplicateLearner(
                _state.value.players.filter { it.deviceId != msg.deviceId },
                msg.learnerSyncId,
            )
        ) return
        _state.update { state ->
            val exists = state.players.any { it.deviceId == msg.deviceId }
            val players = if (exists) {
                state.players.map {
                    if (it.deviceId == msg.deviceId) {
                        it.copy(
                            learnerSyncId = msg.learnerSyncId,
                            displayName = msg.displayName,
                            status = if (msg.ready) RacePlayerStatus.READY else RacePlayerStatus.JOINED,
                        )
                    } else it
                }
            } else {
                state.players + RaceStanding(
                    deviceId = msg.deviceId,
                    learnerSyncId = msg.learnerSyncId,
                    displayName = msg.displayName,
                    status = if (msg.ready) RacePlayerStatus.READY else RacePlayerStatus.JOINED,
                )
            }
            state.copy(players = players)
        }
        if (_state.value.isHost) {
            broadcastLobby()
            maybeStart()
        }
    }

    private suspend fun maybeStart() {
        val s = _state.value
        if (!s.isHost || s.phase != RacePhase.LOBBY) return
        if (!RaceRules.isValidPlayerCount(s.players.size)) return
        if (s.players.any { it.status != RacePlayerStatus.READY }) return
        startRace()
    }

    private suspend fun startRace() {
        val s = _state.value
        val raceId = s.raceId ?: return
        freezeLocalQuestions()
        val startAt = System.currentTimeMillis() + RaceRules.COUNTDOWN_SECONDS * 1000L
        val msg = RaceStartMessage(
            messageId = UUID.randomUUID().toString(),
            sentAt = System.currentTimeMillis(),
            raceId = raceId,
            level = s.level,
            startAtEpochMs = startAt,
            questionCount = RaceRules.QUESTION_COUNT,
        )
        transport.connectedDeviceIds().forEach { transport.send(it, msg) }
        onStartMessage(msg)
    }

    suspend fun onStartMessage(msg: RaceStartMessage) {
        if (localCards.isEmpty()) freezeLocalQuestions()
        _state.update {
            it.copy(
                phase = RacePhase.COUNTDOWN,
                startAtEpochMs = msg.startAtEpochMs,
                level = msg.level,
                players = it.players.map { p -> p.copy(status = RacePlayerStatus.PLAYING) },
            )
        }
    }

    suspend fun beginQuestion(index: Int) {
        val card = localCards.getOrNull(index) ?: return
        val level = _state.value.level
        val mode = RaceQuestionSelector.modeFor(level, card, index, speechAvailable, Random(index.toLong()))
        val pool = wordRepo.distractorPool(localUserId, card.wordId, 40)
        val question = RaceQuestionSelector.buildQuestion(
            level = level,
            target = card.toCard(),
            pool = pool,
            mode = mode,
            speechAvailable = speechAvailable,
            rng = Random(index.toLong()),
        )
        val now = System.currentTimeMillis()
        _state.update {
            it.copy(
                phase = RacePhase.QUESTION,
                questionIndex = index,
                question = question,
                timeLimitMs = level.secondsPerQuestion * 1000L,
                questionStartedAt = now,
            )
        }
    }

    suspend fun answerChoice(option: String) {
        val q = _state.value.question ?: return
        val correct = option == q.answer
        submitLocalAnswer(correct, PracticeGrading.gradeForChoice(correct))
    }

    suspend fun answerText(text: String) {
        val q = _state.value.question ?: return
        val match = AnswerCheck.match(text, q.answer)
        submitLocalAnswer(match != AnswerCheck.Match.WRONG, PracticeGrading.gradeFor(match))
    }

    suspend fun timeout() {
        submitLocalAnswer(correct = false, grade = com.vocablearn.domain.ReviewGrade.AGAIN)
    }

    private suspend fun submitLocalAnswer(correct: Boolean, grade: com.vocablearn.domain.ReviewGrade) {
        val s = _state.value
        val raceId = s.raceId ?: return
        val card = localCards.getOrNull(s.questionIndex) ?: return
        if (answers.containsKey(s.questionIndex)) return
        val elapsed = (System.currentTimeMillis() - s.questionStartedAt).coerceAtLeast(0L)
        val points = RaceScoring.pointsFor(correct, elapsed, s.timeLimitMs)
        reviewRepo.submitReview(localUserId, card, grade, mode = s.question?.mode)
        val report = RaceAnswerReport(
            raceId = raceId,
            questionIndex = s.questionIndex,
            deviceId = localDeviceId,
            learnerSyncId = localLearnerSyncId,
            correct = correct,
            elapsedMs = elapsed,
            points = points,
        )
        answers[s.questionIndex] = report
        _state.update {
            it.copy(
                lastPoints = points,
                players = it.players.map { p ->
                    if (p.deviceId == localDeviceId) {
                        p.copy(
                            totalPoints = p.totalPoints + points,
                            correctCount = p.correctCount + if (correct) 1 else 0,
                        )
                    } else p
                },
                phase = RacePhase.BETWEEN_QUESTIONS,
            )
        }
        val msg = RaceAnswerMessage(
            messageId = UUID.randomUUID().toString(),
            sentAt = System.currentTimeMillis(),
            report = report,
        )
        transport.connectedDeviceIds().forEach { transport.send(it, msg) }
        if (s.isHost) {
            broadcastStandings(s.questionIndex)
            if (s.questionIndex >= RaceRules.QUESTION_COUNT - 1) finishRace(cancelled = false)
        } else if (s.questionIndex >= RaceRules.QUESTION_COUNT - 1) {
            // guests wait for host RaceEndMessage; still finish local session rewards
            finishLocalSession()
        }
    }

    suspend fun onAnswerMessage(msg: RaceAnswerMessage) {
        val report = msg.report
        if (report.raceId != _state.value.raceId) return
        if (report.deviceId == localDeviceId) return
        _state.update {
            it.copy(
                players = it.players.map { p ->
                    if (p.deviceId == report.deviceId) {
                        p.copy(
                            totalPoints = p.totalPoints + report.points,
                            correctCount = p.correctCount + if (report.correct) 1 else 0,
                        )
                    } else p
                },
            )
        }
        if (_state.value.isHost) broadcastStandings(report.questionIndex)
    }

    suspend fun onStandingsMessage(msg: RaceStandingsMessage) {
        if (msg.raceId != _state.value.raceId) return
        _state.update { it.copy(players = RaceScoring.rank(msg.standings)) }
    }

    suspend fun onEndMessage(msg: RaceEndMessage) {
        if (msg.raceId != _state.value.raceId) return
        _state.update {
            it.copy(
                phase = if (msg.cancelled) RacePhase.CANCELLED else RacePhase.RESULTS,
                players = RaceScoring.rank(msg.standings),
            )
        }
        if (!msg.cancelled) finishLocalSession()
    }

    suspend fun markDisconnected(deviceId: String) {
        _state.update {
            it.copy(
                players = it.players.map { p ->
                    if (p.deviceId == deviceId) p.copy(status = RacePlayerStatus.DNF) else p
                },
            )
        }
        if (_state.value.isHost && deviceId != localDeviceId) {
            broadcastStandings(_state.value.questionIndex)
        }
        if (_state.value.isHost && deviceId == localDeviceId) {
            finishRace(cancelled = true)
        }
    }

    private suspend fun finishRace(cancelled: Boolean) {
        val s = _state.value
        val raceId = s.raceId ?: return
        val ranked = RaceScoring.rank(
            s.players.map {
                if (it.status == RacePlayerStatus.PLAYING) it.copy(status = RacePlayerStatus.FINISHED) else it
            },
        )
        val msg = RaceEndMessage(
            messageId = UUID.randomUUID().toString(),
            sentAt = System.currentTimeMillis(),
            raceId = raceId,
            standings = ranked,
            cancelled = cancelled,
        )
        transport.connectedDeviceIds().forEach { transport.send(it, msg) }
        _state.update {
            it.copy(
                phase = if (cancelled) RacePhase.CANCELLED else RacePhase.RESULTS,
                players = ranked,
            )
        }
        if (!cancelled) finishLocalSession()
    }

    private suspend fun finishLocalSession() {
        val key = SyncIds.raceCompletionKey(_state.value.raceId.orEmpty(), localLearnerSyncId)
        reviewRepo.finishSession(localUserId, allCorrect = answers.values.all { it.correct }, completionKey = key)
    }

    private suspend fun freezeLocalQuestions() {
        val due = reviewRepo.reviewQueue(localUserId, 40)
        val neu = reviewRepo.newQueue(localUserId, 40)
        val combined = (due + neu).distinctBy { it.wordId }
        localCards = RaceQuestionSelector.selectCards(combined, System.currentTimeMillis())
    }

    private suspend fun broadcastLobby() {
        val s = _state.value
        val raceId = s.raceId ?: return
        val msg = RaceLobbyMessage(
            messageId = UUID.randomUUID().toString(),
            sentAt = System.currentTimeMillis(),
            raceId = raceId,
            hostDeviceId = localDeviceId,
            level = s.level,
            players = s.players,
        )
        transport.connectedDeviceIds().forEach { transport.send(it, msg) }
    }

    private suspend fun broadcastStandings(questionIndex: Int) {
        val s = _state.value
        val raceId = s.raceId ?: return
        val msg = RaceStandingsMessage(
            messageId = UUID.randomUUID().toString(),
            sentAt = System.currentTimeMillis(),
            raceId = raceId,
            questionIndex = questionIndex,
            standings = RaceScoring.rank(s.players),
        )
        transport.connectedDeviceIds().forEach { transport.send(it, msg) }
        _state.update { it.copy(players = msg.standings) }
    }

    fun clear() {
        localCards = emptyList()
        answers.clear()
        _state.value = RaceUiState()
    }
}

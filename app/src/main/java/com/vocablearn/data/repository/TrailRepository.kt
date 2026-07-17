package com.vocablearn.data.repository

import androidx.room.withTransaction
import com.vocablearn.data.SettingsManager
import com.vocablearn.data.local.ActiveTrailEntity
import com.vocablearn.data.local.ActiveTrailStepEntity
import com.vocablearn.data.local.ActiveTrailWithSteps
import com.vocablearn.data.local.TrailDao
import com.vocablearn.domain.ReviewGrade
import com.vocablearn.domain.practice.PracticeModeSelector
import com.vocablearn.domain.practice.PracticeQuestion
import com.vocablearn.domain.practice.PracticeQuestionFactory
import com.vocablearn.domain.practice.PracticeQuestionValidator
import com.vocablearn.domain.wordisles.TrailAttempt
import com.vocablearn.domain.wordisles.WordIsland
import com.vocablearn.domain.wordisles.WordIsles
import java.time.Clock
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.SerializationException
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class TrailPhase {
    QUESTION,
    FEEDBACK,
    SETTLING,
}

enum class TrailUnavailableReason {
    UNKNOWN_ISLAND,
    LOCKED_ISLAND,
    NOT_ENOUGH_CARDS,
    INVALID_TRAIL,
}

data class TrailStep(
    val position: Int,
    val wordId: Long,
    val question: PracticeQuestion,
    val gradeQuality: Int?,
    val correct: Boolean?,
    val xpEarned: Long,
    val answeredAt: Long?,
)

data class TrailSession(
    val islandId: String,
    val currentPosition: Int,
    val correctCount: Int,
    val xpThisTrail: Long,
    val allCorrect: Boolean,
    val phase: TrailPhase,
    val createdAt: Long,
    val updatedAt: Long,
    val steps: List<TrailStep>,
    val adventureNodeId: String? = null,
)

data class IslandProgress(
    val island: WordIsland,
    val stars: Int,
    val completedTrails: Int,
)

data class IslandProgressSnapshot(
    val totalStars: Int,
    val islands: List<IslandProgress>,
)

sealed interface TrailLoadResult {
    data class Active(val trail: TrailSession) : TrailLoadResult
    data class Unavailable(val reason: TrailUnavailableReason) : TrailLoadResult
}

sealed interface TrailAnswerResult {
    data class Graded(val trail: TrailSession, val review: ReviewResult) : TrailAnswerResult
    data object NoActiveTrail : TrailAnswerResult
    data object AlreadyAnswered : TrailAnswerResult
    data object InvalidTrail : TrailAnswerResult
}

sealed interface TrailCompletionResult {
    data class Completed(
        val stars: Int,
        val session: SessionResult,
        val trailXp: Long = 0L,
        val newlyRestoredLandmarks: List<String> = emptyList(),
        val adventureNodeId: String? = null,
    ) : TrailCompletionResult
    data object NotReady : TrailCompletionResult
    data object InvalidTrail : TrailCompletionResult
}

/** Supplies the one Room transaction that couples a trail state transition to review grading. */
interface TrailTransactionRunner {
    suspend fun <T> inTransaction(block: suspend () -> T): T
}

class RoomTrailTransactionRunner(private val database: com.vocablearn.data.local.VocabDatabase) :
    TrailTransactionRunner {
    override suspend fun <T> inTransaction(block: suspend () -> T): T =
        database.withTransaction { block() }
}

@Singleton
class TrailRepository @Inject constructor(
    private val trailDao: TrailDao,
    private val reviewRepository: ReviewRepository,
    private val wordRepository: WordRepository,
    private val settings: SettingsManager,
    private val transactionRunner: TrailTransactionRunner,
    private val clock: Clock,
) {
    private val json = Json { ignoreUnknownKeys = false }

    /**
     * Reopens a durable trail exactly as generated, or creates its five immutable questions.
     * Candidate questions are prepared outside Room; a final transaction rechecks the one active
     * trail slot before writing so concurrent starts return the winning durable trail.
     *
     * [adventureNodeId] ties a story encounter to this trail; null keeps free-play behavior.
     */
    suspend fun getOrCreateTrail(
        userId: Long,
        islandId: String,
        adventureNodeId: String? = null,
    ): TrailLoadResult {
        val island = WordIsland.entries.find { it.id == islandId }
            ?: return TrailLoadResult.Unavailable(TrailUnavailableReason.UNKNOWN_ISLAND)
        val initial = transactionRunner.inTransaction {
            trailDao.activeTrail(userId)?.let { existing ->
                decodeActiveTrail(userId, existing)
                    ?.let(TrailLoadResult::Active)
                    ?: TrailLoadResult.Unavailable(TrailUnavailableReason.INVALID_TRAIL)
            } ?: if (island !in WordIsles.availableIslands(validatedIslandProgress(userId).totalStars)) {
                TrailLoadResult.Unavailable(TrailUnavailableReason.LOCKED_ISLAND)
            } else {
                null
            }
        }
        if (initial != null) return initial

        val dueCards = reviewRepository.reviewQueue(userId, WordIsles.TRAIL_QUESTION_COUNT)
        val remaining = WordIsles.TRAIL_QUESTION_COUNT - dueCards.size
        val cards = dueCards + if (remaining > 0) {
            reviewRepository.newQueue(userId = userId, limit = remaining)
        } else {
            emptyList()
        }
        if (cards.size < WordIsles.TRAIL_QUESTION_COUNT) {
            return TrailLoadResult.Unavailable(TrailUnavailableReason.NOT_ENOUGH_CARDS)
        }

        val now = clock.millis()
        val style = settings.practiceStyleNow(userId)
        val steps = cards.take(WordIsles.TRAIL_QUESTION_COUNT).mapIndexed { position, card ->
            val mode = PracticeModeSelector.select(
                style = style,
                repetitions = card.repetitions,
                hasCloze = card.example.contains(card.text, ignoreCase = true),
            )
            val question = PracticeQuestionFactory.build(
                target = card.toCard(),
                pool = wordRepository.distractorPool(userId, card.wordId, 40),
                mode = mode,
            )
            ActiveTrailStepEntity(
                userId = userId,
                position = position,
                wordId = card.wordId,
                questionJson = json.encodeToString(question),
            )
        }
        val session = ActiveTrailEntity(
            userId = userId,
            islandId = islandId,
            phase = TrailPhase.QUESTION.name,
            createdAt = now,
            updatedAt = now,
            sessionKey = UUID.randomUUID().toString(),
            adventureNodeId = adventureNodeId,
        )
        val generated = TrailSession(
            islandId = islandId,
            currentPosition = 0,
            correctCount = 0,
            xpThisTrail = 0L,
            allCorrect = true,
            phase = TrailPhase.QUESTION,
            createdAt = now,
            updatedAt = now,
            steps = steps.map { it.toTrailStep() },
            adventureNodeId = adventureNodeId,
        )

        return transactionRunner.inTransaction {
            trailDao.activeTrail(userId)?.let { existing ->
                decodeActiveTrail(userId, existing)
                    ?.let(TrailLoadResult::Active)
                    ?: TrailLoadResult.Unavailable(TrailUnavailableReason.INVALID_TRAIL)
            } ?: if (island !in WordIsles.availableIslands(validatedIslandProgress(userId).totalStars)) {
                TrailLoadResult.Unavailable(TrailUnavailableReason.LOCKED_ISLAND)
            } else {
                trailDao.insertTrail(session, steps)
                TrailLoadResult.Active(generated)
            }
        }
    }

    /**
     * Grades only the current unanswered step. Review writes and persisted feedback are one
     * Room transaction, so a duplicate tap cannot create a second review or XP award.
     */
    suspend fun answerCurrentQuestion(
        userId: Long,
        position: Int,
        grade: ReviewGrade,
    ): TrailAnswerResult = transactionRunner.inTransaction {
        val raw = trailDao.activeTrail(userId) ?: return@inTransaction TrailAnswerResult.NoActiveTrail
        val active = decodeActiveTrail(userId, raw) ?: return@inTransaction TrailAnswerResult.InvalidTrail
        if (
            active.currentPosition != position ||
            active.phase != TrailPhase.QUESTION ||
            active.steps.getOrNull(position)?.answeredAt != null
        ) {
            return@inTransaction TrailAnswerResult.AlreadyAnswered
        }

        val step = active.steps[position]
        val word = trailDao.wordWithProgress(userId, step.wordId)
            ?: return@inTransaction invalidateAnswer(userId)
        val review = reviewRepository.submitReviewInTransaction(userId, word, grade)
        val now = clock.millis()
        check(
            trailDao.markAnsweredIfCurrent(
                userId = userId,
                position = position,
                gradeQuality = grade.quality,
                correct = grade.correct,
                xpEarned = review.xpEarned,
                answeredAt = now,
            ) == 1,
        ) { "Trail step changed while grading" }
        val correctCount = active.correctCount + if (grade.correct) 1 else 0
        val xpThisTrail = active.xpThisTrail + review.xpEarned
        val allCorrect = active.allCorrect && grade.correct
        check(
            trailDao.showFeedbackIfCurrent(
                userId = userId,
                position = position,
                correctCount = correctCount,
                xpThisTrail = xpThisTrail,
                allCorrect = allCorrect,
                expectedPhase = TrailPhase.QUESTION.name,
                updatedAt = now,
            ) == 1,
        ) { "Trail session changed while grading" }

        TrailAnswerResult.Graded(
            trail = active.copy(
                correctCount = correctCount,
                xpThisTrail = xpThisTrail,
                allCorrect = allCorrect,
                phase = TrailPhase.FEEDBACK,
                updatedAt = now,
                steps = active.steps.map {
                    if (it.position == position) {
                        it.copy(
                            gradeQuality = grade.quality,
                            correct = grade.correct,
                            xpEarned = review.xpEarned,
                            answeredAt = now,
                        )
                    } else {
                        it
                    }
                },
            ),
            review = review,
        )
    }

    /** Moves away from persisted feedback only; the last answer must be completed instead. */
    suspend fun advanceFromFeedback(userId: Long, position: Int): Boolean =
        transactionRunner.inTransaction {
            val raw = trailDao.activeTrail(userId) ?: return@inTransaction false
            val active = decodeActiveTrail(userId, raw) ?: return@inTransaction false
            if (
                active.currentPosition != position ||
                active.phase != TrailPhase.FEEDBACK ||
                position >= WordIsles.TRAIL_QUESTION_COUNT - 1
            ) {
                return@inTransaction false
            }
            trailDao.advanceFromFeedback(
                userId = userId,
                position = position,
                nextPosition = position + 1,
                updatedAt = clock.millis(),
            ) == 1
        }

    /** Deletes only the resumable trail. Previously submitted reviews and XP stay durable. */
    suspend fun abandonTrail(userId: Long): Boolean =
        transactionRunner.inTransaction { trailDao.abandonTrail(userId) == 1 }

    /** Reserves a final trail, settles keyed rewards, then atomically awards stars and deletes it. */
    suspend fun completeTrail(userId: Long): TrailCompletionResult {
        val completion = transactionRunner.inTransaction {
            val raw = trailDao.activeTrail(userId) ?: return@inTransaction null
            val active = decodeActiveTrail(userId, raw) ?: return@inTransaction Completion.Invalid
            val ready = finalCompletion(raw, active) ?: return@inTransaction null
            when (active.phase) {
                TrailPhase.FEEDBACK -> {
                    if (
                        trailDao.reserveFinalFeedback(
                            userId = userId,
                            position = active.currentPosition,
                            sessionKey = ready.sessionKey,
                            updatedAt = clock.millis(),
                        ) == 1
                    ) {
                        ready
                    } else {
                        null
                    }
                }
                TrailPhase.SETTLING -> ready
                TrailPhase.QUESTION -> null
            }
        }

        return settleReservedTrail(userId, completion)
    }

    /** Retries reward settlement and finalization after process recreation for a reserved trail. */
    suspend fun resumeSettlingTrail(userId: Long): TrailCompletionResult {
        val completion = transactionRunner.inTransaction {
            val raw = trailDao.activeTrail(userId) ?: return@inTransaction null
            val active = decodeActiveTrail(userId, raw) ?: return@inTransaction Completion.Invalid
            if (active.phase != TrailPhase.SETTLING) return@inTransaction null
            finalCompletion(raw, active)
        }
        return settleReservedTrail(userId, completion)
    }

    private suspend fun settleReservedTrail(
        userId: Long,
        completion: Completion?,
    ): TrailCompletionResult =
        when (completion) {
            null -> TrailCompletionResult.NotReady
            Completion.Invalid -> TrailCompletionResult.InvalidTrail
            is Completion.Ready -> {
                val session = reviewRepository.finishSession(
                    userId = userId,
                    allCorrect = completion.allCorrect,
                    completionKey = completion.sessionKey,
                )
                val finalized = transactionRunner.inTransaction<FinalizedTrail?> {
                    val raw = trailDao.activeTrail(userId) ?: return@inTransaction null
                    val active = decodeActiveTrail(userId, raw) ?: return@inTransaction null
                    if (
                        raw.session.sessionKey != completion.sessionKey ||
                        active.currentPosition != WordIsles.TRAIL_QUESTION_COUNT - 1 ||
                        active.phase != TrailPhase.SETTLING
                    ) {
                        return@inTransaction null
                    }
                    val island = WordIsland.entries.firstOrNull { it.id == active.islandId }
                        ?: return@inTransaction null
                    val priorStars = trailDao.islandStars(userId, active.islandId) ?: 0
                    val newStars = priorStars + completion.stars
                    val newlyRestoredLandmarks = WordIsles
                        .restoredLandmarks(island, newStars)
                        .drop(WordIsles.restoredLandmarks(island, priorStars).size)
                    val adventureNodeId = active.adventureNodeId
                    if (
                        trailDao.deleteSettlingTrailIfCurrent(
                            userId = userId,
                            position = active.currentPosition,
                            sessionKey = completion.sessionKey,
                        ) != 1
                    ) {
                        return@inTransaction null
                    }
                    trailDao.deleteStepsForUser(userId)
                    trailDao.incrementIslandProgress(userId, active.islandId, completion.stars)
                    FinalizedTrail(newlyRestoredLandmarks, adventureNodeId)
                }
                if (finalized != null) {
                    TrailCompletionResult.Completed(
                        stars = completion.stars,
                        session = session,
                        trailXp = completion.trailXp,
                        newlyRestoredLandmarks = finalized.newlyRestoredLandmarks,
                        adventureNodeId = finalized.adventureNodeId,
                    )
                } else {
                    TrailCompletionResult.NotReady
                }
            }
        }

    /**
     * Loads the existing trail without generating a new one. Invalid persisted data is cleared
     * through the same validation path as trail creation.
     */
    suspend fun loadActiveTrail(userId: Long): TrailLoadResult? =
        transactionRunner.inTransaction {
            trailDao.activeTrail(userId)?.let { existing ->
                decodeActiveTrail(userId, existing)
                    ?.let(TrailLoadResult::Active)
                    ?: TrailLoadResult.Unavailable(TrailUnavailableReason.INVALID_TRAIL)
            }
        }

    suspend fun islandProgress(userId: Long): IslandProgressSnapshot =
        transactionRunner.inTransaction { validatedIslandProgress(userId) }

    suspend fun totalStars(userId: Long): Int = islandProgress(userId).totalStars

    private suspend fun decodeActiveTrail(
        userId: Long,
        raw: ActiveTrailWithSteps,
    ): TrailSession? {
        val island = WordIsland.entries.find { it.id == raw.session.islandId }
            ?: return invalidateTrail(userId)
        if (island !in WordIsles.availableIslands(validatedIslandProgress(userId).totalStars)) {
            return invalidateTrail(userId)
        }
        if (raw.session.sessionKey.isBlank()) {
            return invalidateTrail(userId)
        }
        if (
            raw.steps.size != WordIsles.TRAIL_QUESTION_COUNT ||
            raw.steps.map { it.position } != (0 until WordIsles.TRAIL_QUESTION_COUNT).toList()
        ) {
            return invalidateTrail(userId)
        }
        val phase = runCatching { TrailPhase.valueOf(raw.session.phase) }.getOrNull()
            ?: return invalidateTrail(userId)
        val steps = raw.steps.map { step ->
            if (trailDao.wordWithProgress(userId, step.wordId) == null) return invalidateTrail(userId)
            val question = try {
                json.decodeFromString<PracticeQuestion>(step.questionJson)
            } catch (_: SerializationException) {
                return invalidateTrail(userId)
            } catch (_: IllegalArgumentException) {
                return invalidateTrail(userId)
            }
            if (
                question.wordId != step.wordId ||
                !PracticeQuestionValidator.isValid(question)
            ) {
                return invalidateTrail(userId)
            }
            step.toTrailStep(question)
        }
        if (raw.session.currentPosition !in 0 until WordIsles.TRAIL_QUESTION_COUNT) {
            return invalidateTrail(userId)
        }
        if (!hasConsistentAnswerState(raw.session, phase, steps)) {
            return invalidateTrail(userId)
        }
        return TrailSession(
            islandId = raw.session.islandId,
            currentPosition = raw.session.currentPosition,
            correctCount = raw.session.correctCount,
            xpThisTrail = raw.session.xpThisTrail,
            allCorrect = raw.session.allCorrect,
            phase = phase,
            createdAt = raw.session.createdAt,
            updatedAt = raw.session.updatedAt,
            steps = steps,
            adventureNodeId = raw.session.adventureNodeId,
        )
    }

    private suspend fun validatedIslandProgress(userId: Long): IslandProgressSnapshot {
        trailDao.deleteCorruptIslandProgressForUser(userId)
        val persisted = trailDao.islandProgressForUser(userId)
        val totalStars = persisted.sumOf { it.totalStars.toLong() }
        if (totalStars > Int.MAX_VALUE) {
            trailDao.deleteIslandProgressForUser(userId)
            return IslandProgressSnapshot(
                totalStars = 0,
                islands = WordIsles.islands.map { IslandProgress(it, stars = 0, completedTrails = 0) },
            )
        }
        val byIslandId = persisted.associateBy { it.islandId }
        return IslandProgressSnapshot(
            totalStars = totalStars.toInt(),
            islands = WordIsles.islands.map { island ->
                byIslandId[island.id]?.let {
                    IslandProgress(
                        island = island,
                        stars = it.totalStars,
                        completedTrails = it.completedTrails,
                    )
                } ?: IslandProgress(island, stars = 0, completedTrails = 0)
            },
        )
    }

    private fun hasConsistentAnswerState(
        session: ActiveTrailEntity,
        phase: TrailPhase,
        steps: List<TrailStep>,
    ): Boolean {
        fun TrailStep.isAnswered(): Boolean {
            val grade = ReviewGrade.entries.firstOrNull { it.quality == gradeQuality } ?: return false
            return correct == grade.correct && answeredAt != null && xpEarned >= 0L
        }

        fun TrailStep.isUnanswered(): Boolean =
            gradeQuality == null && correct == null && answeredAt == null && xpEarned == 0L

        if (steps.any { !it.isAnswered() && !it.isUnanswered() }) return false
        if (
            phase == TrailPhase.SETTLING &&
            session.currentPosition != WordIsles.TRAIL_QUESTION_COUNT - 1
        ) {
            return false
        }
        val answeredCount = when (phase) {
            TrailPhase.QUESTION -> session.currentPosition
            TrailPhase.FEEDBACK,
            TrailPhase.SETTLING,
            -> session.currentPosition + 1
        }
        val answered = steps.take(answeredCount)
        val pending = steps.drop(answeredCount)
        if (!answered.all { it.isAnswered() } || !pending.all { it.isUnanswered() }) return false

        return session.correctCount == answered.count { it.correct == true } &&
            session.xpThisTrail == answered.sumOf { it.xpEarned } &&
            session.allCorrect == answered.all { it.correct == true }
    }

    private suspend fun invalidateTrail(userId: Long): Nothing? {
        trailDao.invalidateTrailForRecovery(userId)
        return null
    }

    private suspend fun invalidateAnswer(userId: Long): TrailAnswerResult.InvalidTrail {
        trailDao.invalidateTrailForRecovery(userId)
        return TrailAnswerResult.InvalidTrail
    }

    private fun ActiveTrailStepEntity.toTrailStep(question: PracticeQuestion): TrailStep =
        TrailStep(
            position = position,
            wordId = wordId,
            question = question,
            gradeQuality = gradeQuality,
            correct = correct,
            xpEarned = xpEarned,
            answeredAt = answeredAt,
        )

    private fun ActiveTrailStepEntity.toTrailStep(): TrailStep =
        toTrailStep(json.decodeFromString(questionJson))

    private fun finalCompletion(
        raw: ActiveTrailWithSteps,
        active: TrailSession,
    ): Completion.Ready? {
        val answered = active.steps.all { it.answeredAt != null && it.correct != null }
        if (
            !answered ||
            active.currentPosition != WordIsles.TRAIL_QUESTION_COUNT - 1 ||
            active.phase !in setOf(TrailPhase.FEEDBACK, TrailPhase.SETTLING)
        ) {
            return null
        }
        val correctCount = active.steps.count { it.correct == true }
        return Completion.Ready(
            stars = WordIsles.starsEarned(
                TrailAttempt(
                    questionCount = active.steps.size,
                    correctAnswers = correctCount,
                    isCompleted = true,
                ),
            ),
            allCorrect = active.steps.all { it.correct == true },
            sessionKey = raw.session.sessionKey,
            trailXp = active.xpThisTrail,
        )
    }

    private sealed interface Completion {
        data object Invalid : Completion
        data class Ready(
            val stars: Int,
            val allCorrect: Boolean,
            val sessionKey: String,
            val trailXp: Long,
        ) : Completion
    }

    private data class FinalizedTrail(
        val newlyRestoredLandmarks: List<String>,
        val adventureNodeId: String?,
    )
}

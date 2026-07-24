package com.vocablearn.data.repository

import com.vocablearn.data.SettingsManager
import com.vocablearn.data.local.ActiveTrailEntity
import com.vocablearn.data.local.ActiveTrailStepEntity
import com.vocablearn.data.local.ActiveTrailWithSteps
import com.vocablearn.data.local.IslandProgressEntity
import com.vocablearn.data.local.TrailDao
import com.vocablearn.data.local.WordWithProgress
import com.vocablearn.domain.ReviewGrade
import com.vocablearn.domain.practice.InputKind
import com.vocablearn.domain.practice.PracticeMode
import com.vocablearn.domain.practice.PracticeQuestion
import com.vocablearn.domain.practice.PracticeStyle
import com.vocablearn.domain.wordisles.WordIsles
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TrailRepositoryTest {

    @Test
    fun loadActiveTrailReturnsNullWithoutCreatingATrail() = runTest {
        val harness = harness()
        coEvery { harness.trailDao.activeTrail(USER_ID) } returns null

        val result = harness.repository.loadActiveTrail(USER_ID)

        assertEquals(null, result)
        coVerify(exactly = 0) { harness.reviewRepository.reviewQueue(any(), any()) }
        coVerify(exactly = 0) { harness.trailDao.insertTrail(any(), any()) }
    }

    @Test
    fun islandProgressMapsKnownIslandsInDomainOrder() = runTest {
        val harness = harness()
        coEvery { harness.trailDao.islandProgressForUser(USER_ID) } returns listOf(
            IslandProgressEntity(USER_ID, "listening_lagoon", totalStars = 2, completedTrails = 1),
            IslandProgressEntity(USER_ID, "definition_dock", totalStars = 1, completedTrails = 1),
        )

        val progress = harness.repository.islandProgress(USER_ID)

        assertEquals(3, progress.totalStars)
        assertEquals(WordIsles.islands, progress.islands.map { it.island })
        assertEquals(1, progress.islands.first().stars)
        assertEquals(2, progress.islands.last().stars)
    }

    @Test
    fun dueCardsArePersistedBeforeNewCards() = runTest {
        val harness = harness()
        val due = listOf(card(1), card(2), card(3))
        val fresh = listOf(card(4), card(5))
        val steps = slot<List<ActiveTrailStepEntity>>()
        coEvery { harness.trailDao.activeTrail(USER_ID) } returns null
        coEvery { harness.reviewRepository.reviewQueue(USER_ID, 5) } returns due
        coEvery { harness.reviewRepository.newQueue(USER_ID, 2) } returns fresh
        coEvery { harness.settings.practiceStyleNow(USER_ID) } returns PracticeStyle.MULTIPLE_CHOICE
        coEvery { harness.wordRepository.distractorPool(USER_ID, any(), 40) } returns emptyList()
        coEvery { harness.trailDao.insertTrail(any(), capture(steps)) } returns Unit

        val result = harness.repository.getOrCreateTrail(USER_ID, ISLAND_ID)

        assertTrue(result is TrailLoadResult.Active)
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), steps.captured.map { it.wordId })
    }

    @Test
    fun trailCreatedWhileQuestionsAreGeneratedIsReturnedInsteadOfInsertingAnother() = runTest {
        val harness = harness()
        val otherTrail = persistedTrail(
            currentPosition = 1,
            correctCount = 1,
            xpThisTrail = 8L,
            answeredAt = NOW,
            answeredPositions = setOf(0),
        )
        coEvery { harness.trailDao.activeTrail(USER_ID) } returnsMany listOf(null, otherTrail)
        coEvery { harness.trailDao.wordWithProgress(USER_ID, any()) } returns card(1)
        coEvery { harness.reviewRepository.reviewQueue(USER_ID, 5) } returns (1L..5L).map(::card)
        coEvery { harness.settings.practiceStyleNow(USER_ID) } returns PracticeStyle.MULTIPLE_CHOICE
        coEvery { harness.wordRepository.distractorPool(USER_ID, any(), 40) } returns emptyList()
        coEvery { harness.trailDao.insertTrail(any(), any()) } returns Unit

        val result = harness.repository.getOrCreateTrail(USER_ID, ISLAND_ID)

        val active = result as TrailLoadResult.Active
        assertEquals(1, active.trail.currentPosition)
        coVerify(exactly = 2) { harness.trailDao.activeTrail(USER_ID) }
        coVerify(exactly = 0) { harness.trailDao.insertTrail(any(), any()) }
    }

    @Test
    fun fewerThanFiveCardsReturnsUnavailableWithoutPersisting() = runTest {
        val harness = harness()
        coEvery { harness.trailDao.activeTrail(USER_ID) } returns null
        coEvery { harness.reviewRepository.reviewQueue(USER_ID, 5) } returns listOf(card(1), card(2))
        coEvery { harness.reviewRepository.newQueue(USER_ID, 3) } returns listOf(card(3), card(4))

        val result = harness.repository.getOrCreateTrail(USER_ID, ISLAND_ID)

        assertEquals(TrailUnavailableReason.NOT_ENOUGH_CARDS, (result as TrailLoadResult.Unavailable).reason)
        coVerify(exactly = 0) { harness.trailDao.insertTrail(any(), any()) }
    }

    @Test
    fun unknownIslandReturnsUnavailableWithoutStartingATrail() = runTest {
        val harness = harness()
        coEvery { harness.trailDao.activeTrail(USER_ID) } returns null
        coEvery { harness.trailDao.totalStars(USER_ID) } returns 99

        val result = harness.repository.getOrCreateTrail(USER_ID, "made_up_island")

        assertEquals(
            TrailUnavailableReason.UNKNOWN_ISLAND,
            (result as TrailLoadResult.Unavailable).reason,
        )
        coVerify(exactly = 0) { harness.trailDao.insertTrail(any(), any()) }
        coVerify(exactly = 0) { harness.reviewRepository.reviewQueue(any(), any()) }
    }

    @Test
    fun lockedIslandReturnsUnavailableWithoutStartingATrail() = runTest {
        val harness = harness()
        coEvery { harness.trailDao.activeTrail(USER_ID) } returns null
        coEvery { harness.trailDao.totalStars(USER_ID) } returns 0

        val result = harness.repository.getOrCreateTrail(USER_ID, "synonym_shore")

        assertEquals(
            TrailUnavailableReason.LOCKED_ISLAND,
            (result as TrailLoadResult.Unavailable).reason,
        )
        coVerify(exactly = 0) { harness.trailDao.insertTrail(any(), any()) }
        coVerify(exactly = 0) { harness.reviewRepository.reviewQueue(any(), any()) }
    }

    @Test
    fun existingTrailIsDecodedAndReturnedWithoutGeneratingAnother() = runTest {
        val harness = harness()
        val persisted = persistedTrail()
        coEvery { harness.trailDao.activeTrail(USER_ID) } returns persisted
        coEvery { harness.trailDao.wordWithProgress(USER_ID, any()) } returns card(1)

        val result = harness.repository.getOrCreateTrail(USER_ID, ISLAND_ID)

        val active = result as TrailLoadResult.Active
        assertEquals(persisted.session.islandId, active.trail.islandId)
        assertEquals(persisted.steps.map { it.wordId }, active.trail.steps.map { it.wordId })
        assertEquals(question(), active.trail.steps.first().question)
        coVerify(exactly = 0) { harness.trailDao.insertTrail(any(), any()) }
        coVerify(exactly = 0) { harness.reviewRepository.reviewQueue(any(), any()) }
    }

    @Test
    fun outOfRangeCurrentPositionInvalidatesAndDeletesTrail() = runTest {
        val harness = harness()
        coEvery { harness.trailDao.activeTrail(USER_ID) } returns persistedTrail(currentPosition = 5)
        coEvery { harness.trailDao.wordWithProgress(USER_ID, any()) } returns card(1)
        coEvery { harness.trailDao.invalidateTrailForRecovery(USER_ID) } returns 1

        val result = harness.repository.getOrCreateTrail(USER_ID, ISLAND_ID)

        assertEquals(
            TrailUnavailableReason.INVALID_TRAIL,
            (result as TrailLoadResult.Unavailable).reason,
        )
        coVerify(exactly = 1) { harness.trailDao.invalidateTrailForRecovery(USER_ID) }
    }

    @Test
    fun invalidPhaseInvalidatesAndDeletesTrail() = runTest {
        val harness = harness()
        coEvery { harness.trailDao.activeTrail(USER_ID) } returns persistedTrail(phase = "BROKEN")
        coEvery { harness.trailDao.wordWithProgress(USER_ID, any()) } returns card(1)
        coEvery { harness.trailDao.invalidateTrailForRecovery(USER_ID) } returns 1

        val result = harness.repository.getOrCreateTrail(USER_ID, ISLAND_ID)

        assertEquals(
            TrailUnavailableReason.INVALID_TRAIL,
            (result as TrailLoadResult.Unavailable).reason,
        )
        coVerify(exactly = 1) { harness.trailDao.invalidateTrailForRecovery(USER_ID) }
    }

    @Test
    fun jsonValidButUnanswerableQuestionInvalidatesAndDeletesTrail() = runTest {
        val harness = harness()
        val invalidQuestion = question().copy(instruction = " ", promptText = " ")
        val trail = persistedTrail().copy(
            steps = persistedTrail().steps.mapIndexed { index, step ->
                if (index == 0) {
                    step.copy(questionJson = Json.encodeToString(invalidQuestion))
                } else {
                    step
                }
            },
        )
        coEvery { harness.trailDao.activeTrail(USER_ID) } returns trail
        coEvery { harness.trailDao.wordWithProgress(USER_ID, any()) } returns card(1)
        coEvery { harness.trailDao.invalidateTrailForRecovery(USER_ID) } returns 1

        val result = harness.repository.getOrCreateTrail(USER_ID, ISLAND_ID)

        assertEquals(
            TrailUnavailableReason.INVALID_TRAIL,
            (result as TrailLoadResult.Unavailable).reason,
        )
        coVerify(exactly = 1) { harness.trailDao.invalidateTrailForRecovery(USER_ID) }
    }

    @Test
    fun questionWithSubmittedCurrentStepInvalidatesAndDeletesTrail() = runTest {
        val harness = harness()
        coEvery { harness.trailDao.activeTrail(USER_ID) } returns persistedTrail(answeredAt = NOW)
        coEvery { harness.trailDao.wordWithProgress(USER_ID, any()) } returns card(1)
        coEvery { harness.trailDao.invalidateTrailForRecovery(USER_ID) } returns 1

        val result = harness.repository.getOrCreateTrail(USER_ID, ISLAND_ID)

        assertEquals(
            TrailUnavailableReason.INVALID_TRAIL,
            (result as TrailLoadResult.Unavailable).reason,
        )
        coVerify(exactly = 1) { harness.trailDao.invalidateTrailForRecovery(USER_ID) }
    }

    @Test
    fun feedbackWithoutSubmittedCurrentStepInvalidatesAndDeletesTrail() = runTest {
        val harness = harness()
        coEvery { harness.trailDao.activeTrail(USER_ID) } returns persistedTrail(
            phase = TrailPhase.FEEDBACK.name,
        )
        coEvery { harness.trailDao.wordWithProgress(USER_ID, any()) } returns card(1)
        coEvery { harness.trailDao.invalidateTrailForRecovery(USER_ID) } returns 1

        val result = harness.repository.getOrCreateTrail(USER_ID, ISLAND_ID)

        assertEquals(
            TrailUnavailableReason.INVALID_TRAIL,
            (result as TrailLoadResult.Unavailable).reason,
        )
        coVerify(exactly = 1) { harness.trailDao.invalidateTrailForRecovery(USER_ID) }
    }

    @Test
    fun againMarkedCorrectInvalidatesAndDeletesTrail() = runTest {
        val harness = harness()
        coEvery { harness.trailDao.activeTrail(USER_ID) } returns persistedTrail(
            phase = TrailPhase.FEEDBACK.name,
            answeredAt = NOW,
            answeredPositions = setOf(0),
            answeredGradeQuality = ReviewGrade.AGAIN.quality,
            answeredCorrect = true,
            correctCount = 1,
            xpThisTrail = 8L,
            allCorrect = true,
        )
        coEvery { harness.trailDao.wordWithProgress(USER_ID, any()) } returns card(1)
        coEvery { harness.trailDao.invalidateTrailForRecovery(USER_ID) } returns 1

        val result = harness.repository.getOrCreateTrail(USER_ID, ISLAND_ID)

        assertEquals(
            TrailUnavailableReason.INVALID_TRAIL,
            (result as TrailLoadResult.Unavailable).reason,
        )
        coVerify(exactly = 1) { harness.trailDao.invalidateTrailForRecovery(USER_ID) }
    }

    @Test
    fun goodMarkedWrongInvalidatesAndDeletesTrail() = runTest {
        val harness = harness()
        coEvery { harness.trailDao.activeTrail(USER_ID) } returns persistedTrail(
            phase = TrailPhase.FEEDBACK.name,
            answeredAt = NOW,
            answeredPositions = setOf(0),
            answeredGradeQuality = ReviewGrade.GOOD.quality,
            answeredCorrect = false,
            correctCount = 0,
            xpThisTrail = 8L,
            allCorrect = false,
        )
        coEvery { harness.trailDao.wordWithProgress(USER_ID, any()) } returns card(1)
        coEvery { harness.trailDao.invalidateTrailForRecovery(USER_ID) } returns 1

        val result = harness.repository.getOrCreateTrail(USER_ID, ISLAND_ID)

        assertEquals(
            TrailUnavailableReason.INVALID_TRAIL,
            (result as TrailLoadResult.Unavailable).reason,
        )
        coVerify(exactly = 1) { harness.trailDao.invalidateTrailForRecovery(USER_ID) }
    }

    @Test
    fun persistedUnknownIslandInvalidatesBeforeItCanAwardStars() = runTest {
        val harness = harness()
        coEvery { harness.trailDao.activeTrail(USER_ID) } returns persistedTrail(islandId = "made_up_island")
        coEvery { harness.trailDao.wordWithProgress(USER_ID, any()) } returns card(1)
        coEvery { harness.trailDao.invalidateTrailForRecovery(USER_ID) } returns 1

        val result = harness.repository.getOrCreateTrail(USER_ID, ISLAND_ID)

        assertEquals(
            TrailUnavailableReason.INVALID_TRAIL,
            (result as TrailLoadResult.Unavailable).reason,
        )
        coVerify(exactly = 1) { harness.trailDao.invalidateTrailForRecovery(USER_ID) }
    }

    @Test
    fun abandonedTrailKeepsSubmittedReviewButDoesNotAwardStars() = runTest {
        val harness = harness()
        var answered = false
        var feedback = false
        coEvery { harness.trailDao.activeTrail(USER_ID) } answers {
            persistedTrail(
                phase = if (feedback) TrailPhase.FEEDBACK.name else TrailPhase.QUESTION.name,
                answeredAt = if (answered) NOW else null,
                answeredPositions = if (answered) setOf(0) else emptySet(),
                correctCount = if (answered) 1 else 0,
                xpThisTrail = if (answered) 8L else 0L,
            )
        }
        coEvery { harness.trailDao.wordWithProgress(USER_ID, any()) } returns card(1)
        coEvery { harness.trailDao.markAnsweredIfCurrent(any(), any(), any(), any(), any(), any()) } answers {
            answered = true
            1
        }
        coEvery { harness.trailDao.showFeedbackIfCurrent(any(), any(), any(), any(), any(), any(), any()) } answers {
            feedback = true
            1
        }
        coEvery {
            harness.reviewRepository.submitReviewInTransaction(USER_ID, card(1), ReviewGrade.GOOD, mode = PracticeMode.MULTIPLE_CHOICE)
        } returns ReviewResult(xpEarned = 8L, unlockedBadge = null)
        coEvery { harness.trailDao.abandonTrail(USER_ID) } returns 1

        val answer = harness.repository.answerCurrentQuestion(USER_ID, 0, ReviewGrade.GOOD)
        val abandoned = harness.repository.abandonTrail(USER_ID)

        assertEquals(8L, (answer as TrailAnswerResult.Graded).review.xpEarned)
        assertTrue(abandoned)
        coVerify(exactly = 1) {
            harness.reviewRepository.submitReviewInTransaction(USER_ID, card(1), ReviewGrade.GOOD, mode = PracticeMode.MULTIPLE_CHOICE)
        }
        coVerify(exactly = 0) { harness.trailDao.incrementIslandProgress(any(), any(), any()) }
    }

    @Test
    fun duplicateAnswerOnlyGradesCurrentUnansweredStepOnce() = runTest {
        val harness = harness()
        var answered = false
        var feedback = false
        coEvery { harness.trailDao.activeTrail(USER_ID) } answers {
            persistedTrail(
                phase = if (feedback) TrailPhase.FEEDBACK.name else TrailPhase.QUESTION.name,
                answeredAt = if (answered) NOW else null,
                answeredPositions = if (answered) setOf(0) else emptySet(),
                correctCount = if (answered) 1 else 0,
                xpThisTrail = if (answered) 8L else 0L,
            )
        }
        coEvery { harness.trailDao.wordWithProgress(USER_ID, any()) } returns card(1)
        coEvery { harness.trailDao.markAnsweredIfCurrent(any(), any(), any(), any(), any(), any()) } answers {
            answered = true
            1
        }
        coEvery { harness.trailDao.showFeedbackIfCurrent(any(), any(), any(), any(), any(), any(), any()) } answers {
            feedback = true
            1
        }
        coEvery {
            harness.reviewRepository.submitReviewInTransaction(USER_ID, card(1), ReviewGrade.GOOD, mode = PracticeMode.MULTIPLE_CHOICE)
        } returns ReviewResult(xpEarned = 8L, unlockedBadge = null)

        harness.repository.answerCurrentQuestion(USER_ID, 0, ReviewGrade.GOOD)
        val duplicate = harness.repository.answerCurrentQuestion(USER_ID, 0, ReviewGrade.GOOD)

        assertTrue(duplicate is TrailAnswerResult.AlreadyAnswered)
        coVerify(exactly = 1) {
            harness.reviewRepository.submitReviewInTransaction(USER_ID, card(1), ReviewGrade.GOOD, mode = PracticeMode.MULTIPLE_CHOICE)
        }
    }

    @Test
    fun operationsRemainScopedToTheirUser() = runTest {
        val harness = harness()
        coEvery { harness.trailDao.activeTrail(OTHER_USER_ID) } returns null
        coEvery { harness.reviewRepository.reviewQueue(OTHER_USER_ID, 5) } returns (6L..10L).map(::card)
        coEvery { harness.settings.practiceStyleNow(OTHER_USER_ID) } returns PracticeStyle.MULTIPLE_CHOICE
        coEvery { harness.wordRepository.distractorPool(any(), any(), 40) } returns emptyList()
        coEvery { harness.trailDao.insertTrail(any(), any()) } returns Unit

        harness.repository.getOrCreateTrail(OTHER_USER_ID, ISLAND_ID)

        coVerify(exactly = 2) { harness.trailDao.activeTrail(OTHER_USER_ID) }
        coVerify(exactly = 0) { harness.trailDao.activeTrail(USER_ID) }
        coVerify(exactly = 1) { harness.reviewRepository.reviewQueue(OTHER_USER_ID, 5) }
    }

    @Test
    fun finalizationAwardsStarsAndFinishesSessionExactlyOnce() = runTest {
        val harness = harness()
        val complete = persistedTrail(
            currentPosition = 4,
            phase = TrailPhase.FEEDBACK.name,
            correctCount = 5,
            allCorrect = true,
            answeredAt = NOW,
            xpThisTrail = 40L,
        )
        val settling = complete.copy(session = complete.session.copy(phase = TrailPhase.SETTLING.name))
        coEvery { harness.trailDao.activeTrail(USER_ID) } returnsMany listOf(complete, settling, null)
        coEvery { harness.trailDao.wordWithProgress(USER_ID, any()) } returns card(1)
        coEvery { harness.trailDao.reserveFinalFeedback(USER_ID, 4, "trail-session", NOW) } returns 1
        coEvery {
            harness.trailDao.deleteSettlingTrailIfCurrent(USER_ID, 4, "trail-session")
        } returns 1
        coEvery { harness.trailDao.deleteStepsForUser(USER_ID) } returns 5
        coEvery { harness.trailDao.incrementIslandProgress(USER_ID, ISLAND_ID, 3) } returns Unit
        coEvery { harness.reviewRepository.finishSession(USER_ID, true, "trail-session") } returns
            SessionResult(bonusXp = 0L, unlockedBadge = null)

        val first = harness.repository.completeTrail(USER_ID)
        val duplicate = harness.repository.completeTrail(USER_ID)

        assertEquals(3, (first as TrailCompletionResult.Completed).stars)
        assertTrue(duplicate is TrailCompletionResult.NotReady)
        coVerify(exactly = 1) { harness.trailDao.incrementIslandProgress(USER_ID, ISLAND_ID, 3) }
        coVerify(exactly = 1) {
            harness.reviewRepository.finishSession(USER_ID, true, "trail-session")
        }
    }

    @Test
    fun completionReportsTrailXpAndOnlyNewlyRestoredLandmarks() = runTest {
        val harness = harness()
        val complete = persistedTrail(
            currentPosition = 4,
            phase = TrailPhase.FEEDBACK.name,
            correctCount = 5,
            allCorrect = true,
            answeredAt = NOW,
            xpThisTrail = 40L,
        )
        val settling = complete.copy(session = complete.session.copy(phase = TrailPhase.SETTLING.name))
        coEvery { harness.trailDao.activeTrail(USER_ID) } returnsMany listOf(complete, settling)
        coEvery { harness.trailDao.wordWithProgress(USER_ID, any()) } returns card(1)
        coEvery { harness.trailDao.reserveFinalFeedback(USER_ID, 4, "trail-session", NOW) } returns 1
        coEvery {
            harness.trailDao.deleteSettlingTrailIfCurrent(USER_ID, 4, "trail-session")
        } returns 1
        coEvery { harness.trailDao.deleteStepsForUser(USER_ID) } returns 5
        coEvery { harness.trailDao.islandStars(USER_ID, ISLAND_ID) } returns 0
        coEvery { harness.trailDao.incrementIslandProgress(USER_ID, ISLAND_ID, 3) } returns Unit
        coEvery { harness.reviewRepository.finishSession(USER_ID, true, "trail-session") } returns
            SessionResult(bonusXp = 5L, unlockedBadge = null)

        val completion = harness.repository.completeTrail(USER_ID) as TrailCompletionResult.Completed

        assertEquals(40L, completion.trailXp)
        assertEquals(
            listOf("Clue Lighthouse", "Dictionary Dock"),
            completion.newlyRestoredLandmarks,
        )
    }

    @Test
    fun completionReportsNoLandmarksWhenItsStarsCrossNoThreshold() = runTest {
        val harness = harness()
        val complete = persistedTrail(
            currentPosition = 4,
            phase = TrailPhase.FEEDBACK.name,
            correctCount = 2,
            allCorrect = false,
            answeredAt = NOW,
            xpThisTrail = 40L,
        ).let { trail ->
            trail.copy(
                steps = trail.steps.map { step ->
                    if (step.position < 2) {
                        step.copy(gradeQuality = ReviewGrade.GOOD.quality, correct = true)
                    } else {
                        step.copy(gradeQuality = ReviewGrade.AGAIN.quality, correct = false)
                    }
                },
            )
        }
        val settling = complete.copy(session = complete.session.copy(phase = TrailPhase.SETTLING.name))
        coEvery { harness.trailDao.activeTrail(USER_ID) } returnsMany listOf(complete, settling)
        coEvery { harness.trailDao.wordWithProgress(USER_ID, any()) } returns card(1)
        coEvery { harness.trailDao.reserveFinalFeedback(USER_ID, 4, "trail-session", NOW) } returns 1
        coEvery {
            harness.trailDao.deleteSettlingTrailIfCurrent(USER_ID, 4, "trail-session")
        } returns 1
        coEvery { harness.trailDao.deleteStepsForUser(USER_ID) } returns 5
        coEvery { harness.trailDao.islandStars(USER_ID, ISLAND_ID) } returns 1
        coEvery { harness.trailDao.incrementIslandProgress(USER_ID, ISLAND_ID, 0) } returns Unit
        coEvery { harness.reviewRepository.finishSession(USER_ID, false, "trail-session") } returns
            SessionResult(bonusXp = 0L, unlockedBadge = null)

        val completion = harness.repository.completeTrail(USER_ID) as TrailCompletionResult.Completed

        assertEquals(40L, completion.trailXp)
        assertTrue(completion.newlyRestoredLandmarks.isEmpty())
    }

    @Test
    fun failedKeyedFinishLeavesTrailForRetryAndAwardsStarsOnce() = runTest {
        val harness = harness()
        val complete = persistedTrail(
            currentPosition = 4,
            phase = TrailPhase.FEEDBACK.name,
            correctCount = 5,
            xpThisTrail = 40L,
            answeredAt = NOW,
            sessionKey = "trail-session-key",
        )
        val settling = complete.copy(session = complete.session.copy(phase = TrailPhase.SETTLING.name))
        coEvery { harness.trailDao.activeTrail(USER_ID) } returnsMany listOf(complete, settling, settling)
        coEvery { harness.trailDao.wordWithProgress(USER_ID, any()) } returns card(1)
        coEvery {
            harness.trailDao.reserveFinalFeedback(USER_ID, 4, "trail-session-key", NOW)
        } returns 1
        coEvery {
            harness.reviewRepository.finishSession(USER_ID, true, "trail-session-key")
        } throws IllegalStateException("interrupted") andThen
            SessionResult(bonusXp = 0L, unlockedBadge = null)
        coEvery {
            harness.trailDao.deleteSettlingTrailIfCurrent(USER_ID, 4, "trail-session-key")
        } returns 1
        coEvery { harness.trailDao.deleteStepsForUser(USER_ID) } returns 5
        coEvery { harness.trailDao.incrementIslandProgress(USER_ID, ISLAND_ID, 3) } returns Unit

        try {
            harness.repository.completeTrail(USER_ID)
            throw AssertionError("A failed reward settlement must retain the active trail")
        } catch (_: IllegalStateException) {
            // Expected; the conditional delete must not have run.
        }
        val retried = harness.repository.completeTrail(USER_ID)

        assertEquals(3, (retried as TrailCompletionResult.Completed).stars)
        coVerify(exactly = 2) {
            harness.reviewRepository.finishSession(USER_ID, true, "trail-session-key")
        }
        coVerify(exactly = 1) { harness.trailDao.incrementIslandProgress(USER_ID, ISLAND_ID, 3) }
    }

    @Test
    fun completionReservesFinalFeedbackBeforeSettlementSoAbandonCannotWin() = runTest {
        val harness = harness()
        val complete = persistedTrail(
            currentPosition = 4,
            phase = TrailPhase.FEEDBACK.name,
            correctCount = 5,
            xpThisTrail = 40L,
            answeredAt = NOW,
            sessionKey = "reserved-session",
        )
        coEvery { harness.trailDao.activeTrail(USER_ID) } returns complete
        coEvery { harness.trailDao.wordWithProgress(USER_ID, any()) } returns card(1)
        coEvery {
            harness.trailDao.reserveFinalFeedback(USER_ID, 4, "reserved-session", NOW)
        } returns 1
        coEvery {
            harness.reviewRepository.finishSession(USER_ID, true, "reserved-session")
        } throws IllegalStateException("interrupted")
        coEvery { harness.trailDao.abandonTrail(USER_ID) } returns 0

        try {
            harness.repository.completeTrail(USER_ID)
            throw AssertionError("Settlement failure should leave the reservation durable")
        } catch (_: IllegalStateException) {
            // Expected.
        }

        assertFalse(harness.repository.abandonTrail(USER_ID))
        coVerify(exactly = 1) {
            harness.trailDao.reserveFinalFeedback(USER_ID, 4, "reserved-session", NOW)
        }
        coVerify(exactly = 1) { harness.trailDao.abandonTrail(USER_ID) }
    }

    @Test
    fun competingAbandonCannotDeleteTrailAfterCompletionReservesIt() = runTest {
        val harness = harness()
        val feedback = persistedTrail(
            currentPosition = 4,
            phase = TrailPhase.FEEDBACK.name,
            correctCount = 5,
            xpThisTrail = 40L,
            answeredAt = NOW,
            sessionKey = "competing-session",
        )
        val settling = feedback.copy(session = feedback.session.copy(phase = TrailPhase.SETTLING.name))
        val reserved = CompletableDeferred<Unit>()
        val releaseSettlement = CompletableDeferred<Unit>()
        coEvery { harness.trailDao.activeTrail(USER_ID) } returnsMany listOf(feedback, settling)
        coEvery { harness.trailDao.wordWithProgress(USER_ID, any()) } returns card(1)
        coEvery {
            harness.trailDao.reserveFinalFeedback(USER_ID, 4, "competing-session", NOW)
        } returns 1
        coEvery {
            harness.reviewRepository.finishSession(USER_ID, true, "competing-session")
        } coAnswers {
            reserved.complete(Unit)
            releaseSettlement.await()
            SessionResult(bonusXp = 0L, unlockedBadge = null)
        }
        coEvery { harness.trailDao.abandonTrail(USER_ID) } returns 0
        coEvery {
            harness.trailDao.deleteSettlingTrailIfCurrent(USER_ID, 4, "competing-session")
        } returns 1
        coEvery { harness.trailDao.deleteStepsForUser(USER_ID) } returns 5
        coEvery { harness.trailDao.incrementIslandProgress(USER_ID, ISLAND_ID, 3) } returns Unit

        val completion = async { harness.repository.completeTrail(USER_ID) }
        reserved.await()

        assertFalse(harness.repository.abandonTrail(USER_ID))
        releaseSettlement.complete(Unit)

        assertEquals(3, (completion.await() as TrailCompletionResult.Completed).stars)
        coVerify(exactly = 1) { harness.trailDao.abandonTrail(USER_ID) }
        coVerify(exactly = 1) { harness.trailDao.incrementIslandProgress(USER_ID, ISLAND_ID, 3) }
    }

    @Test
    fun resumeSettlingTrailRetriesKeyedSettlementAndFinalizesOnce() = runTest {
        val harness = harness()
        val settling = persistedTrail(
            currentPosition = 4,
            phase = TrailPhase.SETTLING.name,
            correctCount = 5,
            xpThisTrail = 40L,
            answeredAt = NOW,
            sessionKey = "recoverable-session",
        )
        coEvery { harness.trailDao.activeTrail(USER_ID) } returns settling
        coEvery { harness.trailDao.wordWithProgress(USER_ID, any()) } returns card(1)
        coEvery {
            harness.reviewRepository.finishSession(USER_ID, true, "recoverable-session")
        } returns SessionResult(bonusXp = 0L, unlockedBadge = null)
        coEvery {
            harness.trailDao.deleteSettlingTrailIfCurrent(USER_ID, 4, "recoverable-session")
        } returns 1
        coEvery { harness.trailDao.deleteStepsForUser(USER_ID) } returns 5
        coEvery { harness.trailDao.incrementIslandProgress(USER_ID, ISLAND_ID, 3) } returns Unit

        val result = harness.repository.resumeSettlingTrail(USER_ID)

        assertEquals(3, (result as TrailCompletionResult.Completed).stars)
        coVerify(exactly = 1) {
            harness.reviewRepository.finishSession(USER_ID, true, "recoverable-session")
        }
        coVerify(exactly = 1) {
            harness.trailDao.deleteSettlingTrailIfCurrent(USER_ID, 4, "recoverable-session")
        }
        coVerify(exactly = 1) { harness.trailDao.incrementIslandProgress(USER_ID, ISLAND_ID, 3) }
    }

    @Test
    fun nonfinalSettlingTrailIsInvalidatedBeforeItCanBeResumed() = runTest {
        val harness = harness()
        val malformed = persistedTrail(
            currentPosition = 3,
            phase = TrailPhase.SETTLING.name,
            correctCount = 4,
            xpThisTrail = 32L,
            answeredAt = NOW,
            answeredPositions = (0..3).toSet(),
        )
        coEvery { harness.trailDao.activeTrail(USER_ID) } returns malformed
        coEvery { harness.trailDao.wordWithProgress(USER_ID, any()) } returns card(1)
        coEvery { harness.trailDao.invalidateTrailForRecovery(USER_ID) } returns 1

        val result = harness.repository.resumeSettlingTrail(USER_ID)

        assertTrue(result is TrailCompletionResult.InvalidTrail)
        coVerify(exactly = 1) { harness.trailDao.invalidateTrailForRecovery(USER_ID) }
    }

    @Test
    fun missingWordSettlingTrailIsForceInvalidatedSoANewTrailCanStart() = runTest {
        val harness = harness()
        val settling = persistedTrail(
            currentPosition = 4,
            phase = TrailPhase.SETTLING.name,
            correctCount = 5,
            xpThisTrail = 40L,
            answeredAt = NOW,
            sessionKey = "missing-word-session",
        )
        coEvery { harness.trailDao.activeTrail(USER_ID) } returnsMany listOf(settling, null)
        coEvery { harness.trailDao.wordWithProgress(USER_ID, any()) } returns null
        coEvery { harness.trailDao.invalidateTrailForRecovery(USER_ID) } returns 1
        coEvery { harness.reviewRepository.reviewQueue(USER_ID, 5) } returns (1L..5L).map(::card)
        coEvery { harness.settings.practiceStyleNow(USER_ID) } returns PracticeStyle.MULTIPLE_CHOICE
        coEvery { harness.wordRepository.distractorPool(USER_ID, any(), 40) } returns emptyList()
        coEvery { harness.trailDao.insertTrail(any(), any()) } returns Unit

        val invalid = harness.repository.resumeSettlingTrail(USER_ID)
        val replacement = harness.repository.getOrCreateTrail(USER_ID, ISLAND_ID)

        assertTrue(invalid is TrailCompletionResult.InvalidTrail)
        assertTrue(replacement is TrailLoadResult.Active)
        coVerify(exactly = 1) { harness.trailDao.invalidateTrailForRecovery(USER_ID) }
        coVerify(exactly = 0) { harness.trailDao.abandonTrail(USER_ID) }
        coVerify(exactly = 1) { harness.trailDao.insertTrail(any(), any()) }
        coVerify(exactly = 0) { harness.reviewRepository.finishSession(any(), any(), any()) }
        coVerify(exactly = 0) { harness.trailDao.incrementIslandProgress(any(), any(), any()) }
    }

    private fun harness(): Harness {
        val trailDao = mockk<TrailDao>()
        coEvery { trailDao.totalStars(any()) } returns 0
        coEvery { trailDao.islandStars(any(), any()) } returns null
        coEvery { trailDao.deleteCorruptIslandProgressForUser(any()) } returns 0
        coEvery { trailDao.islandProgressForUser(any()) } returns emptyList()
        return Harness(
            trailDao = trailDao,
            reviewRepository = mockk(),
            wordRepository = mockk(),
            settings = mockk(),
            repository = TrailRepository(
                trailDao = trailDao,
                reviewRepository = mockk(),
                wordRepository = mockk(),
                settings = mockk(),
                transactionRunner = ImmediateTransactionRunner,
                clock = Clock.fixed(Instant.ofEpochMilli(NOW), ZoneOffset.UTC),
            ),
        ).let { harness ->
            harness.copy(
                repository = TrailRepository(
                    trailDao = harness.trailDao,
                    reviewRepository = harness.reviewRepository,
                    wordRepository = harness.wordRepository,
                    settings = harness.settings,
                    transactionRunner = ImmediateTransactionRunner,
                    clock = Clock.fixed(Instant.ofEpochMilli(NOW), ZoneOffset.UTC),
                ),
            )
        }
    }

    private fun persistedTrail(
        islandId: String = ISLAND_ID,
        currentPosition: Int = 0,
        phase: String = TrailPhase.QUESTION.name,
        correctCount: Int = 0,
        xpThisTrail: Long = 0L,
        allCorrect: Boolean = true,
        answeredAt: Long? = null,
        answeredPositions: Set<Int> = if (answeredAt == null) emptySet() else (0 until 5).toSet(),
        answeredGradeQuality: Int = ReviewGrade.GOOD.quality,
        answeredCorrect: Boolean = true,
        sessionKey: String = "trail-session",
    ) = ActiveTrailWithSteps(
        session = ActiveTrailEntity(
            userId = USER_ID,
            islandId = islandId,
            currentPosition = currentPosition,
            correctCount = correctCount,
            xpThisTrail = xpThisTrail,
            allCorrect = allCorrect,
            phase = phase,
            createdAt = NOW,
            updatedAt = NOW,
            sessionKey = sessionKey,
        ),
        steps = (0 until 5).map { position ->
            ActiveTrailStepEntity(
                userId = USER_ID,
                position = position,
                wordId = (position + 1).toLong(),
                questionJson = Json.encodeToString(question(wordId = position + 1L)),
                gradeQuality = if (position in answeredPositions) answeredGradeQuality else null,
                correct = if (position in answeredPositions) answeredCorrect else null,
                xpEarned = if (position in answeredPositions) 8L else 0L,
                answeredAt = if (position in answeredPositions) answeredAt else null,
            )
        },
    )

    private fun card(id: Long) = WordWithProgress(
        wordId = id,
        text = "word$id",
        phonetic = "",
        partOfSpeech = "noun",
        definition = "definition$id",
        example = "word$id is in this sentence.",
        exampleTranslation = "",
        difficulty = 1,
        easeFactor = 2.5,
        intervalDays = 0,
        repetitions = 0,
        state = 0,
        dueAt = 0L,
        lapses = 0,
    )

    private fun question(wordId: Long = 1L) = PracticeQuestion(
        mode = PracticeMode.MULTIPLE_CHOICE,
        wordId = wordId,
        inputKind = InputKind.CHOICE,
        instruction = "Choose",
        promptText = "word$wordId",
        answer = "definition$wordId",
        options = listOf("definition$wordId", "another"),
    )

    private data class Harness(
        val trailDao: TrailDao,
        val reviewRepository: ReviewRepository,
        val wordRepository: WordRepository,
        val settings: SettingsManager,
        val repository: TrailRepository,
    )

    private object ImmediateTransactionRunner : TrailTransactionRunner {
        override suspend fun <T> inTransaction(block: suspend () -> T): T = block()
    }

    companion object {
        private const val USER_ID = 7L
        private const val OTHER_USER_ID = 9L
        private const val ISLAND_ID = "definition_dock"
        private const val NOW = 1_700_000_000_000L
    }
}

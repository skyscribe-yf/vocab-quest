package com.vocablearn.domain.race

import com.vocablearn.data.local.UserWordProgressEntity
import com.vocablearn.data.local.WordWithProgress
import com.vocablearn.domain.practice.PracticeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RaceLevelTest {
    @Test
    fun easyUsesDefinitionChoicesAndTwentySeconds() {
        assertEquals(20, RaceLevel.EASY.secondsPerQuestion)
        assertEquals(listOf(PracticeMode.MULTIPLE_CHOICE), RaceLevel.EASY.modes)
        assertFalse(RaceLevel.EASY.hideDefinition)
    }

    @Test
    fun superHardHidesDefinitionAndIsTwelveSeconds() {
        assertEquals(12, RaceLevel.SUPER_HARD.secondsPerQuestion)
        assertTrue(RaceLevel.SUPER_HARD.hideDefinition)
        assertEquals(listOf(PracticeMode.TYPED_RECALL), RaceLevel.SUPER_HARD.modes)
    }

    @Test
    fun playerCountBounds() {
        assertFalse(RaceRules.isValidPlayerCount(1))
        assertTrue(RaceRules.isValidPlayerCount(2))
        assertTrue(RaceRules.isValidPlayerCount(4))
        assertFalse(RaceRules.isValidPlayerCount(5))
        assertEquals(10, RaceRules.QUESTION_COUNT)
    }
}

class RaceScoringTest {
    @Test
    fun wrongAnswerScoresZero() {
        assertEquals(0, RaceScoring.pointsFor(correct = false, elapsedMs = 100, timeLimitMs = 10_000))
    }

    @Test
    fun instantCorrectGetsMaxPoints() {
        assertEquals(
            RaceRules.MAX_POINTS_PER_QUESTION,
            RaceScoring.pointsFor(correct = true, elapsedMs = 0, timeLimitMs = 10_000),
        )
    }

    @Test
    fun lateCorrectScoresLessThanEarly() {
        val early = RaceScoring.pointsFor(true, 1_000, 10_000)
        val late = RaceScoring.pointsFor(true, 9_000, 10_000)
        assertTrue(early > late)
        assertTrue(late > 0)
    }

    @Test
    fun timeoutScoresZeroEvenIfMarkedCorrect() {
        assertEquals(0, RaceScoring.pointsFor(true, 10_000, 10_000))
    }

    @Test
    fun rankPrefersHigherScoreThenNonDnfThenId() {
        val ranked = RaceScoring.rank(
            listOf(
                RaceStanding("d2", "b", "Bob", totalPoints = 100, status = RacePlayerStatus.FINISHED),
                RaceStanding("d1", "a", "Ann", totalPoints = 100, status = RacePlayerStatus.DNF),
                RaceStanding("d3", "c", "Cat", totalPoints = 200, status = RacePlayerStatus.FINISHED),
            ),
        )
        assertEquals(listOf("c", "b", "a"), ranked.map { it.learnerSyncId })
    }
}

class RaceQuestionSelectorTest {
    private val now = 1_000_000L

    @Test
    fun prioritizesDueBeforeUnseen() {
        val due = card(1, state = UserWordProgressEntity.STATE_REVIEW, dueAt = now - 1)
        val unseen = card(2, state = UserWordProgressEntity.STATE_NEW, dueAt = 0, repetitions = 0)
        val ranked = RaceQuestionSelector.rankCandidates(listOf(unseen, due), now)
        assertEquals(listOf(1L, 2L), ranked.map { it.card.wordId })
        assertEquals(0, ranked[0].priority)
        assertEquals(3, ranked[1].priority)
    }

    @Test
    fun selectCardsCapsAtTen() {
        val cards = (1L..15L).map { card(it, dueAt = now - it) }
        assertEquals(10, RaceQuestionSelector.selectCards(cards, now).size)
    }

    @Test
    fun easyModeIsAlwaysMultipleChoice() {
        val mode = RaceQuestionSelector.modeFor(
            level = RaceLevel.EASY,
            card = card(1),
            questionIndex = 3,
            speechAvailable = true,
        )
        assertEquals(PracticeMode.MULTIPLE_CHOICE, mode)
    }

    @Test
    fun mediumFallsBackWithoutSpeech() {
        val mode = RaceQuestionSelector.modeFor(
            level = RaceLevel.MEDIUM,
            card = card(1),
            questionIndex = 1,
            speechAvailable = false,
        )
        assertEquals(PracticeMode.REVERSE_CHOICE, mode)
    }

    @Test
    fun hardUsesTypedWhenNoClozeExample() {
        val mode = RaceQuestionSelector.modeFor(
            level = RaceLevel.HARD,
            card = card(1, text = "apple", example = "I like fruit."),
            questionIndex = 0,
            speechAvailable = true,
        )
        assertEquals(PracticeMode.TYPED_RECALL, mode)
    }

    private fun card(
        id: Long,
        text: String = "word$id",
        example: String = "",
        state: Int = UserWordProgressEntity.STATE_REVIEW,
        dueAt: Long = now + 10_000,
        repetitions: Int = 2,
        lapses: Int = 0,
        ease: Double = 2.5,
    ) = WordWithProgress(
        wordId = id,
        text = text,
        phonetic = "",
        partOfSpeech = "n",
        definition = "def $id",
        example = example,
        exampleTranslation = "",
        difficulty = 3,
        easeFactor = ease,
        intervalDays = 1,
        repetitions = repetitions,
        state = state,
        dueAt = dueAt,
        lapses = lapses,
    )
}

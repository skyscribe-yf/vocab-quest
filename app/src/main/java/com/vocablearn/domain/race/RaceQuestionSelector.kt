package com.vocablearn.domain.race

import com.vocablearn.data.local.UserWordProgressEntity
import com.vocablearn.data.local.WordWithProgress
import com.vocablearn.domain.practice.PracticeMode
import com.vocablearn.domain.practice.PracticeQuestion
import com.vocablearn.domain.practice.PracticeQuestionFactory
import com.vocablearn.domain.practice.WordCard
import kotlin.random.Random

/**
 * Builds a frozen, personalized 10-card race set for one learner from their own
 * visible vocabulary — never from another player's cards.
 */
object RaceQuestionSelector {
    data class Candidate(
        val card: WordWithProgress,
        val priority: Int,
    )

    /**
     * Priority bands (lower = earlier):
     * 0 — due / relearning
     * 1 — weak (lapses > 0 or low ease)
     * 2 — learning / review not due
     * 3 — unseen (new)
     */
    fun rankCandidates(cards: List<WordWithProgress>, nowMs: Long): List<Candidate> =
        cards
            .map { card -> Candidate(card, priorityOf(card, nowMs)) }
            .sortedWith(
                compareBy<Candidate> { it.priority }
                    .thenBy { it.card.dueAt }
                    .thenBy { it.card.wordId },
            )

    fun selectCards(
        cards: List<WordWithProgress>,
        nowMs: Long,
        count: Int = RaceRules.QUESTION_COUNT,
    ): List<WordWithProgress> =
        rankCandidates(cards, nowMs).take(count).map { it.card }

    fun modeFor(
        level: RaceLevel,
        card: WordWithProgress,
        questionIndex: Int,
        speechAvailable: Boolean,
        rng: Random = Random.Default,
    ): PracticeMode {
        val modes = when (level) {
            RaceLevel.EASY -> listOf(PracticeMode.MULTIPLE_CHOICE)
            RaceLevel.MEDIUM -> if (speechAvailable) {
                listOf(PracticeMode.REVERSE_CHOICE, PracticeMode.LISTENING)
            } else {
                listOf(PracticeMode.REVERSE_CHOICE)
            }
            RaceLevel.HARD -> {
                val hasCloze = card.example.contains(card.text, ignoreCase = true)
                if (hasCloze) listOf(PracticeMode.CLOZE, PracticeMode.TYPED_RECALL)
                else listOf(PracticeMode.TYPED_RECALL)
            }
            RaceLevel.SUPER_HARD -> listOf(PracticeMode.TYPED_RECALL)
        }
        val mode = modes[questionIndex % modes.size]
        return if (mode == PracticeMode.LISTENING && !speechAvailable) {
            PracticeMode.REVERSE_CHOICE
        } else {
            mode
        }
    }

    fun buildQuestion(
        level: RaceLevel,
        target: WordCard,
        pool: List<WordCard>,
        mode: PracticeMode,
        speechAvailable: Boolean,
        rng: Random = Random.Default,
    ): PracticeQuestion {
        val effectiveMode = when {
            mode == PracticeMode.LISTENING && !speechAvailable -> PracticeMode.REVERSE_CHOICE
            else -> mode
        }
        val question = PracticeQuestionFactory.build(target, pool, effectiveMode, rng)
        return if (level == RaceLevel.SUPER_HARD && speechAvailable) {
            question.copy(
                promptText = "",
                audioWord = target.text,
                instruction = "Listen and type the word",
            )
        } else {
            question
        }
    }

    private fun priorityOf(card: WordWithProgress, nowMs: Long): Int {
        val unseen = card.state == UserWordProgressEntity.STATE_NEW &&
            card.repetitions == 0 &&
            card.dueAt == 0L
        if (unseen) return 3
        if (card.state == UserWordProgressEntity.STATE_RELEARNING || card.dueAt <= nowMs) return 0
        if (card.lapses > 0 || card.easeFactor < 2.0) return 1
        return 2
    }
}

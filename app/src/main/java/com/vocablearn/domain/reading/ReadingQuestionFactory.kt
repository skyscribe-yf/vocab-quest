package com.vocablearn.domain.reading

import com.vocablearn.domain.practice.InputKind
import com.vocablearn.domain.practice.PracticeMode
import com.vocablearn.domain.practice.PracticeQuestion
import com.vocablearn.domain.practice.PracticeQuestionFactory
import com.vocablearn.domain.practice.WordCard
import kotlin.random.Random

/**
 * Builds 2–3 practice questions from a passage and resolved target cards.
 * Reuses existing [PracticeQuestion] shapes so Learn/Review UI can grade them.
 */
object ReadingQuestionFactory {
    fun build(
        passage: Passage,
        targets: List<WordCard>,
        pool: List<WordCard>,
        rng: Random = Random,
    ): List<PracticeQuestion> {
        if (targets.isEmpty()) return emptyList()
        val questions = mutableListOf<PracticeQuestion>()

        val first = targets.first()
        questions += PracticeQuestionFactory.build(first, pool, PracticeMode.MULTIPLE_CHOICE, rng).copy(
            instruction = "In the passage, what does this word mean?",
            promptText = first.text,
        )

        val clozeTarget = targets.getOrElse(1) { first }
        val blanked = blankInPassage(passage.body, clozeTarget.text)
        if (blanked != null) {
            questions += PracticeQuestion(
                mode = PracticeMode.CLOZE,
                wordId = clozeTarget.id,
                inputKind = InputKind.TEXT,
                instruction = "Fill the blank from the passage",
                promptText = blanked,
                answer = clozeTarget.text,
            )
        } else {
            questions += PracticeQuestionFactory.build(clozeTarget, pool, PracticeMode.TYPED_RECALL, rng)
        }

        targets.getOrNull(2)?.let { third ->
            questions += PracticeQuestionFactory.build(third, pool, PracticeMode.REVERSE_CHOICE, rng).copy(
                instruction = "Which word from the passage means this?",
            )
        }

        return questions.take(3)
    }

    internal fun blankInPassage(body: String, word: String): String? {
        if (body.isBlank() || word.isBlank()) return null
        val pattern = Regex("\\b${Regex.escape(word)}\\b", RegexOption.IGNORE_CASE)
        if (!pattern.containsMatchIn(body)) return null
        return pattern.replaceFirst(body, PracticeQuestionFactory.BLANK)
    }
}

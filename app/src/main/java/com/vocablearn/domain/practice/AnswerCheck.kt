package com.vocablearn.domain.practice

import com.vocablearn.domain.ReviewGrade
import kotlin.math.min

object AnswerCheck {
    enum class Match { EXACT, CLOSE, WRONG }

    fun normalize(value: String): String = value
        .trim()
        .lowercase()
        .filter { it.isLetterOrDigit() }

    fun match(input: String, expected: String): Match {
        val normalizedInput = normalize(input)
        val normalizedExpected = normalize(expected)
        if (normalizedInput.isEmpty()) return Match.WRONG
        if (normalizedInput == normalizedExpected) return Match.EXACT
        return if (normalizedExpected.length >= 4 && levenshtein(normalizedInput, normalizedExpected) <= 1) {
            Match.CLOSE
        } else {
            Match.WRONG
        }
    }

    fun levenshtein(left: String, right: String): Int {
        if (left == right) return 0
        if (left.isEmpty()) return right.length
        if (right.isEmpty()) return left.length

        var previous = IntArray(right.length + 1) { it }
        var current = IntArray(right.length + 1)

        for (i in 1..left.length) {
            current[0] = i
            for (j in 1..right.length) {
                val cost = if (left[i - 1] == right[j - 1]) 0 else 1
                current[j] = min(
                    min(current[j - 1] + 1, previous[j] + 1),
                    previous[j - 1] + cost,
                )
            }
            val swap = previous
            previous = current
            current = swap
        }
        return previous[right.length]
    }
}

object PracticeGrading {
    fun gradeFor(match: AnswerCheck.Match): ReviewGrade = when (match) {
        AnswerCheck.Match.EXACT -> ReviewGrade.GOOD
        AnswerCheck.Match.CLOSE -> ReviewGrade.HARD
        AnswerCheck.Match.WRONG -> ReviewGrade.AGAIN
    }

    fun gradeForChoice(correct: Boolean): ReviewGrade = if (correct) ReviewGrade.GOOD else ReviewGrade.AGAIN
}

package com.vocablearn.domain.practice

/** Validates the persisted question shapes that [PracticeQuestionView] can answer. */
object PracticeQuestionValidator {
    fun isValid(question: PracticeQuestion): Boolean {
        if (question.answer.isBlank()) return false
        if (question.instruction.isBlank()) return false
        if (question.mode != PracticeMode.LISTENING && question.promptText.isBlank()) return false
        if (question.inputKind != expectedInputKind(question.mode)) return false
        if (!hasValidOptions(question)) return false
        return when (question.mode) {
            PracticeMode.LISTENING,
            PracticeMode.TYPED_RECALL,
            -> !question.audioWord.isNullOrBlank()

            else -> question.audioWord == null
        }
    }

    private fun expectedInputKind(mode: PracticeMode): InputKind =
        when (mode) {
            PracticeMode.MULTIPLE_CHOICE,
            PracticeMode.REVERSE_CHOICE,
            PracticeMode.LISTENING,
            -> InputKind.CHOICE

            PracticeMode.TYPED_RECALL,
            PracticeMode.CLOZE,
            -> InputKind.TEXT
        }

    private fun hasValidOptions(question: PracticeQuestion): Boolean =
        when (question.inputKind) {
            InputKind.CHOICE -> {
                val normalizedOptions = question.options.map(String::trim)
                normalizedOptions.isNotEmpty() &&
                    normalizedOptions.none(String::isBlank) &&
                    normalizedOptions.distinct().size == normalizedOptions.size &&
                    question.answer in question.options
            }

            InputKind.TEXT -> question.options.isEmpty()
        }
}

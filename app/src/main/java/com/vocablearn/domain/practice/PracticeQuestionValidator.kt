package com.vocablearn.domain.practice

/** Validates the persisted question shapes that [PracticeQuestionView] can answer. */
object PracticeQuestionValidator {
    fun isValid(question: PracticeQuestion): Boolean {
        if (question.answer.isBlank()) return false
        if (question.instruction.isBlank()) return false
        if (!allowsBlankPrompt(question.mode) && question.promptText.isBlank()) return false
        if (question.inputKind != expectedInputKind(question.mode)) return false
        if (!hasValidOptions(question)) return false
        return when (question.mode) {
            PracticeMode.LISTENING,
            PracticeMode.LISTENING_CLOZE,
            PracticeMode.LISTENING_MEANING,
            PracticeMode.TYPED_RECALL,
            PracticeMode.SPEAK,
            -> !question.audioWord.isNullOrBlank()

            else -> question.audioWord == null
        }
    }

    private fun allowsBlankPrompt(mode: PracticeMode): Boolean =
        mode == PracticeMode.LISTENING || mode == PracticeMode.LISTENING_MEANING

    private fun expectedInputKind(mode: PracticeMode): InputKind =
        when (mode) {
            PracticeMode.MULTIPLE_CHOICE,
            PracticeMode.REVERSE_CHOICE,
            PracticeMode.CHINESE_MEANING_CHOICE,
            PracticeMode.CHINESE_REVERSE_CHOICE,
            PracticeMode.LISTENING,
            PracticeMode.LISTENING_MEANING,
            -> InputKind.CHOICE

            PracticeMode.TYPED_RECALL,
            PracticeMode.CLOZE,
            PracticeMode.LISTENING_CLOZE,
            -> InputKind.TEXT

            PracticeMode.SPEAK -> InputKind.SPEECH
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

            InputKind.TEXT,
            InputKind.SPEECH,
            -> question.options.isEmpty()
        }
}

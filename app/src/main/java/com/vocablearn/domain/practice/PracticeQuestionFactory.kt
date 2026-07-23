package com.vocablearn.domain.practice

import kotlin.random.Random

object PracticeQuestionFactory {
    const val CHOICE_OPTIONS = 4
    const val BLANK = "_____"

    fun build(
        target: WordCard,
        pool: List<WordCard>,
        mode: PracticeMode,
        rng: Random = Random,
    ): PracticeQuestion {
        val effectiveMode = when {
            mode == PracticeMode.CLOZE && clozeSentence(target) == null ->
                PracticeMode.TYPED_RECALL
            mode == PracticeMode.LISTENING_CLOZE && clozeSentence(target) == null ->
                PracticeMode.LISTENING
            mode == PracticeMode.LISTENING_MEANING && target.example.isBlank() ->
                PracticeMode.LISTENING
            else -> mode
        }
        return when (effectiveMode) {
            PracticeMode.MULTIPLE_CHOICE -> choiceByDefinition(target, pool, rng, audio = false)
            PracticeMode.REVERSE_CHOICE -> choiceByWord(target, pool, rng)
            PracticeMode.TYPED_RECALL -> typedRecall(target)
            PracticeMode.CLOZE -> cloze(target)
            PracticeMode.LISTENING -> choiceByDefinition(target, pool, rng, audio = true)
            PracticeMode.LISTENING_CLOZE -> listeningCloze(target)
            PracticeMode.LISTENING_MEANING -> listeningMeaning(target, pool, rng)
            PracticeMode.SPEAK -> speak(target)
        }
    }

    private fun choiceByDefinition(
        target: WordCard,
        pool: List<WordCard>,
        rng: Random,
        audio: Boolean,
    ): PracticeQuestion {
        val distractors = pool
            .map { it.definition }
            .filter { it.isNotBlank() && it != target.definition }
            .distinct()
            .shuffled(rng)
            .take(CHOICE_OPTIONS - 1)
        val options = (distractors + target.definition).shuffled(rng)
        return PracticeQuestion(
            mode = if (audio) PracticeMode.LISTENING else PracticeMode.MULTIPLE_CHOICE,
            wordId = target.id,
            inputKind = InputKind.CHOICE,
            instruction = if (audio) "Listen and choose the meaning" else "What does this word mean?",
            promptText = if (audio) "" else target.text,
            answer = target.definition,
            options = options,
            // ponytail: sentence listening uses TTS only; no human audio packs yet.
            audioWord = if (audio) target.text else null,
        )
    }

    private fun choiceByWord(
        target: WordCard,
        pool: List<WordCard>,
        rng: Random,
    ): PracticeQuestion {
        val distractors = pool
            .map { it.text }
            .filter { it.isNotBlank() && !it.equals(target.text, ignoreCase = true) }
            .distinct()
            .shuffled(rng)
            .take(CHOICE_OPTIONS - 1)
        val options = (distractors + target.text).shuffled(rng)
        return PracticeQuestion(
            mode = PracticeMode.REVERSE_CHOICE,
            wordId = target.id,
            inputKind = InputKind.CHOICE,
            instruction = "Which word means this?",
            promptText = target.definition,
            answer = target.text,
            options = options,
        )
    }

    private fun typedRecall(target: WordCard): PracticeQuestion {
        // ponytail: hear-then-spell hides phonetic (leaks spelling); re-add behind a setting if needed.
        return PracticeQuestion(
            mode = PracticeMode.TYPED_RECALL,
            wordId = target.id,
            inputKind = InputKind.TEXT,
            instruction = "Listen and type the word",
            promptText = target.definition,
            answer = target.text,
            audioWord = target.text,
            subPrompt = target.partOfSpeech,
        )
    }

    private fun cloze(target: WordCard): PracticeQuestion = PracticeQuestion(
        mode = PracticeMode.CLOZE,
        wordId = target.id,
        inputKind = InputKind.TEXT,
        instruction = "Fill in the missing word",
        promptText = clozeSentence(target) ?: target.definition,
        answer = target.text,
    )

    private fun listeningCloze(target: WordCard): PracticeQuestion = PracticeQuestion(
        mode = PracticeMode.LISTENING_CLOZE,
        wordId = target.id,
        inputKind = InputKind.TEXT,
        instruction = "Listen and fill the blank",
        promptText = clozeSentence(target) ?: target.definition,
        answer = target.text,
        audioWord = target.example,
    )

    private fun listeningMeaning(
        target: WordCard,
        pool: List<WordCard>,
        rng: Random,
    ): PracticeQuestion {
        val distractors = pool
            .map { it.definition }
            .filter { it.isNotBlank() && it != target.definition }
            .distinct()
            .shuffled(rng)
            .take(CHOICE_OPTIONS - 1)
        val options = (distractors + target.definition).shuffled(rng)
        return PracticeQuestion(
            mode = PracticeMode.LISTENING_MEANING,
            wordId = target.id,
            inputKind = InputKind.CHOICE,
            instruction = "Listen to the sentence and choose the meaning",
            promptText = "",
            answer = target.definition,
            options = options,
            audioWord = target.example,
        )
    }

    private fun speak(target: WordCard): PracticeQuestion = PracticeQuestion(
        mode = PracticeMode.SPEAK,
        wordId = target.id,
        inputKind = InputKind.SPEECH,
        instruction = "Say the word",
        promptText = target.definition,
        answer = target.text,
        audioWord = target.text,
        subPrompt = target.partOfSpeech,
    )

    internal fun clozeSentence(target: WordCard): String? {
        if (target.example.isBlank()) return null
        val pattern = Regex("\\b${Regex.escape(target.text)}\\b", RegexOption.IGNORE_CASE)
        if (!pattern.containsMatchIn(target.example)) return null
        return pattern.replace(target.example, BLANK)
    }
}

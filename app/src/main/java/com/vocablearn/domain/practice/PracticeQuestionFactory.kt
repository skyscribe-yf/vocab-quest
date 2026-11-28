package com.vocablearn.domain.practice

import java.util.Locale
import kotlin.random.Random

object PracticeQuestionFactory {
    const val CHOICE_OPTIONS = 4
    const val BLANK = "_____"

    fun build(
        target: WordCard,
        pool: List<WordCard>,
        mode: PracticeMode,
        rng: Random = Random,
        showPhonetic: Boolean = false,
    ): PracticeQuestion {
        val effectiveMode = when {
            mode == PracticeMode.CHINESE_MEANING_CHOICE && !canBuildChineseChoice(target, pool) ->
                PracticeMode.MULTIPLE_CHOICE
            mode == PracticeMode.CHINESE_REVERSE_CHOICE && !canBuildChineseChoice(target, pool) ->
                PracticeMode.REVERSE_CHOICE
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
            PracticeMode.CHINESE_MEANING_CHOICE -> choiceByChineseExplanation(target, pool, rng)
            PracticeMode.CHINESE_REVERSE_CHOICE -> choiceByChineseWord(target, pool, rng)
            PracticeMode.TYPED_RECALL -> typedRecall(target, showPhonetic)
            PracticeMode.CLOZE -> cloze(target)
            PracticeMode.LISTENING -> choiceByDefinition(target, pool, rng, audio = true)
            PracticeMode.LISTENING_CLOZE -> listeningCloze(target)
            PracticeMode.LISTENING_MEANING -> listeningMeaning(target, pool, rng)
            PracticeMode.SPEAK -> speak(target)
        }
    }

    /**
     * Chinese-guided Learn modes are only used when a full choice set is possible. This keeps
     * the contextual explanations distinct instead of silently falling back to ambiguous cards.
     */
    fun canBuildChineseChoice(target: WordCard, pool: List<WordCard>): Boolean =
        target.exampleTranslation.isNotBlank() &&
            chineseDistractors(target, pool).size >= CHOICE_OPTIONS - 1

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
            instruction = instructionKey(if (audio) PracticeMode.LISTENING else PracticeMode.MULTIPLE_CHOICE),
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
            instruction = instructionKey(PracticeMode.REVERSE_CHOICE),
            promptText = target.definition,
            answer = target.text,
            options = options,
        )
    }

    private fun choiceByChineseExplanation(
        target: WordCard,
        pool: List<WordCard>,
        rng: Random,
    ): PracticeQuestion {
        val answer = target.exampleTranslation.trim()
        val options = (chineseDistractors(target, pool)
            .take(CHOICE_OPTIONS - 1)
            .map { it.exampleTranslation.trim() } + answer)
            .shuffled(rng)
        return PracticeQuestion(
            mode = PracticeMode.CHINESE_MEANING_CHOICE,
            wordId = target.id,
            inputKind = InputKind.CHOICE,
            instruction = instructionKey(PracticeMode.CHINESE_MEANING_CHOICE),
            promptText = target.text,
            answer = answer,
            options = options,
        )
    }

    private fun choiceByChineseWord(
        target: WordCard,
        pool: List<WordCard>,
        rng: Random,
    ): PracticeQuestion {
        val options = (chineseDistractors(target, pool)
            .take(CHOICE_OPTIONS - 1)
            .map { it.text } + target.text)
            .shuffled(rng)
        return PracticeQuestion(
            mode = PracticeMode.CHINESE_REVERSE_CHOICE,
            wordId = target.id,
            inputKind = InputKind.CHOICE,
            instruction = instructionKey(PracticeMode.CHINESE_REVERSE_CHOICE),
            promptText = target.exampleTranslation.trim(),
            answer = target.text,
            options = options,
        )
    }

    private fun typedRecall(target: WordCard, showPhonetic: Boolean): PracticeQuestion {
        // Phonetic can leak the spelling, so it stays opt-in via the per-user settings toggle.
        return PracticeQuestion(
            mode = PracticeMode.TYPED_RECALL,
            wordId = target.id,
            inputKind = InputKind.TEXT,
            instruction = instructionKey(PracticeMode.TYPED_RECALL),
            promptText = target.definition,
            answer = target.text,
            audioWord = target.text,
            subPrompt = target.partOfSpeech,
            phonetic = if (showPhonetic) target.phonetic else "",
        )
    }

    private fun cloze(target: WordCard): PracticeQuestion = PracticeQuestion(
        mode = PracticeMode.CLOZE,
        wordId = target.id,
        inputKind = InputKind.TEXT,
        instruction = instructionKey(PracticeMode.CLOZE),
        promptText = clozeSentence(target) ?: target.definition,
        answer = target.text,
    )

    private fun listeningCloze(target: WordCard): PracticeQuestion = PracticeQuestion(
        mode = PracticeMode.LISTENING_CLOZE,
        wordId = target.id,
        inputKind = InputKind.TEXT,
        instruction = instructionKey(PracticeMode.LISTENING_CLOZE),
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
            instruction = instructionKey(PracticeMode.LISTENING_MEANING),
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
        instruction = instructionKey(PracticeMode.SPEAK),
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

    private fun chineseDistractors(target: WordCard, pool: List<WordCard>): List<WordCard> {
        val targetExplanation = target.exampleTranslation.trim()
        return pool.asSequence()
            .filter { it.text.isNotBlank() && it.exampleTranslation.isNotBlank() }
            .filter { !it.text.trim().equals(target.text.trim(), ignoreCase = true) }
            .filter { !it.exampleTranslation.trim().equals(targetExplanation, ignoreCase = true) }
            .distinctBy { it.exampleTranslation.trim().lowercase(Locale.ROOT) }
            .distinctBy { it.text.trim().lowercase(Locale.ROOT) }
            .toList()
    }

    // PracticeQuestionView resolves this stable key through PracticeMode.instructionRes().
    private fun instructionKey(mode: PracticeMode): String = mode.name
}

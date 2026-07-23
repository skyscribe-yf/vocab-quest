package com.vocablearn.domain.practice

import kotlinx.serialization.Serializable
import kotlin.random.Random

@Serializable
enum class PracticeMode {
    MULTIPLE_CHOICE,
    REVERSE_CHOICE,
    TYPED_RECALL,
    CLOZE,
    LISTENING,
    LISTENING_CLOZE,
    LISTENING_MEANING,
    SPEAK,
}

@Serializable
enum class PracticeStyle {
    MIXED,
    MULTIPLE_CHOICE,
    TYPED,
    CLOZE,
    LISTENING,
    SPEAK,
}

object PracticeModeSelector {
    // ponytail: simple repetition threshold for production mode; move to a richer
    // difficulty/confidence signal later if needed.
    const val PRODUCTION_REPS = 2

    fun select(
        style: PracticeStyle,
        repetitions: Int,
        hasCloze: Boolean,
        rng: Random = Random,
    ): PracticeMode {
        val firstExposure = repetitions <= 0
        return when (style) {
            PracticeStyle.MULTIPLE_CHOICE -> PracticeMode.MULTIPLE_CHOICE
            PracticeStyle.LISTENING -> listeningMode(firstExposure, repetitions, hasCloze, rng)
            PracticeStyle.SPEAK ->
                if (firstExposure) PracticeMode.MULTIPLE_CHOICE else PracticeMode.SPEAK
            PracticeStyle.TYPED ->
                if (firstExposure) PracticeMode.MULTIPLE_CHOICE else PracticeMode.TYPED_RECALL
            PracticeStyle.CLOZE ->
                if (firstExposure) PracticeMode.MULTIPLE_CHOICE
                else if (hasCloze) PracticeMode.CLOZE else PracticeMode.TYPED_RECALL
            PracticeStyle.MIXED ->
                if (firstExposure || repetitions < PRODUCTION_REPS) {
                    if (rng.nextBoolean()) PracticeMode.MULTIPLE_CHOICE else PracticeMode.REVERSE_CHOICE
                } else {
                    // Phase 1–2: MIXED stays typed/cloze; Phase 4 folds listening + speak in.
                    if (hasCloze && rng.nextBoolean()) PracticeMode.CLOZE else PracticeMode.TYPED_RECALL
                }
        }
    }

    private fun listeningMode(
        firstExposure: Boolean,
        repetitions: Int,
        hasCloze: Boolean,
        rng: Random,
    ): PracticeMode {
        if (firstExposure || repetitions < PRODUCTION_REPS || !hasCloze) {
            return PracticeMode.LISTENING
        }
        return if (rng.nextBoolean()) {
            PracticeMode.LISTENING_CLOZE
        } else {
            PracticeMode.LISTENING_MEANING
        }
    }
}

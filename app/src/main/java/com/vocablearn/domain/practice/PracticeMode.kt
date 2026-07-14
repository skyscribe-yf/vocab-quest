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
}

@Serializable
enum class PracticeStyle {
    MIXED,
    MULTIPLE_CHOICE,
    TYPED,
    CLOZE,
    LISTENING,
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
            PracticeStyle.LISTENING -> PracticeMode.LISTENING
            PracticeStyle.TYPED ->
                if (firstExposure) PracticeMode.MULTIPLE_CHOICE else PracticeMode.TYPED_RECALL
            PracticeStyle.CLOZE ->
                if (firstExposure) PracticeMode.MULTIPLE_CHOICE
                else if (hasCloze) PracticeMode.CLOZE else PracticeMode.TYPED_RECALL
            PracticeStyle.MIXED ->
                if (firstExposure || repetitions < PRODUCTION_REPS) {
                    if (rng.nextBoolean()) PracticeMode.MULTIPLE_CHOICE else PracticeMode.REVERSE_CHOICE
                } else {
                    if (hasCloze && rng.nextBoolean()) PracticeMode.CLOZE else PracticeMode.TYPED_RECALL
                }
        }
    }
}

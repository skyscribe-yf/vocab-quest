package com.vocablearn.domain.practice

import kotlinx.serialization.Serializable
import kotlin.random.Random

@Serializable
enum class PracticeMode {
    MULTIPLE_CHOICE,
    REVERSE_CHOICE,
    CHINESE_MEANING_CHOICE,
    CHINESE_REVERSE_CHOICE,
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

    /**
     * MIXED probability bands (seeded rng; Phase 4 pedagogy):
     *
     * Below [PRODUCTION_REPS] (recognition):
     * - 0–39 MC, 40–79 reverse, 80–99 word listening
     *
     * At/above [PRODUCTION_REPS]:
     * - 0–34 cloze (else typed), 35–54 typed, 55–69 speak,
     * - 70–84 listening cloze (else word listening),
     * - 85–99 listening meaning (else word listening)
     */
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
                    mixedRecognition(rng)
                } else {
                    mixedProduction(hasCloze, rng)
                }
        }
    }

    private fun mixedRecognition(rng: Random): PracticeMode =
        when (rng.nextInt(100)) {
            in 0 until 40 -> PracticeMode.MULTIPLE_CHOICE
            in 40 until 80 -> PracticeMode.REVERSE_CHOICE
            else -> PracticeMode.LISTENING
        }

    private fun mixedProduction(hasCloze: Boolean, rng: Random): PracticeMode =
        when (rng.nextInt(100)) {
            in 0 until 35 -> if (hasCloze) PracticeMode.CLOZE else PracticeMode.TYPED_RECALL
            in 35 until 55 -> PracticeMode.TYPED_RECALL
            in 55 until 70 -> PracticeMode.SPEAK
            in 70 until 85 ->
                if (hasCloze) PracticeMode.LISTENING_CLOZE else PracticeMode.LISTENING
            else ->
                if (hasCloze) PracticeMode.LISTENING_MEANING else PracticeMode.LISTENING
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

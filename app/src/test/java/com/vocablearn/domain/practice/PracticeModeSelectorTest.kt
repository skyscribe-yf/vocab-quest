package com.vocablearn.domain.practice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PracticeModeSelectorTest {

    private val recognition = setOf(
        PracticeMode.MULTIPLE_CHOICE,
        PracticeMode.REVERSE_CHOICE,
        PracticeMode.LISTENING,
    )
    private val production = setOf(
        PracticeMode.TYPED_RECALL,
        PracticeMode.CLOZE,
        PracticeMode.SPEAK,
        PracticeMode.LISTENING_CLOZE,
        PracticeMode.LISTENING_MEANING,
        PracticeMode.LISTENING,
    )

    @Test
    fun explicitMultipleChoiceAlwaysReturnsMultipleChoice() {
        assertEquals(
            PracticeMode.MULTIPLE_CHOICE,
            PracticeModeSelector.select(
                style = PracticeStyle.MULTIPLE_CHOICE,
                repetitions = 9,
                hasCloze = true,
            ),
        )
    }

    @Test
    fun firstExposureIsAlwaysRecognitionEvenForTypedStyle() {
        assertEquals(
            PracticeMode.MULTIPLE_CHOICE,
            PracticeModeSelector.select(
                style = PracticeStyle.TYPED,
                repetitions = 0,
                hasCloze = true,
            ),
        )
        assertEquals(
            PracticeMode.MULTIPLE_CHOICE,
            PracticeModeSelector.select(
                style = PracticeStyle.CLOZE,
                repetitions = 0,
                hasCloze = true,
            ),
        )
    }

    @Test
    fun explicitTypedAfterFirstExposureIsTypedRecall() {
        assertEquals(
            PracticeMode.TYPED_RECALL,
            PracticeModeSelector.select(
                style = PracticeStyle.TYPED,
                repetitions = 3,
                hasCloze = false,
            ),
        )
    }

    @Test
    fun explicitClozeFallsBackToTypedWhenNoClozeAvailable() {
        assertEquals(
            PracticeMode.TYPED_RECALL,
            PracticeModeSelector.select(
                style = PracticeStyle.CLOZE,
                repetitions = 3,
                hasCloze = false,
            ),
        )
        assertEquals(
            PracticeMode.CLOZE,
            PracticeModeSelector.select(
                style = PracticeStyle.CLOZE,
                repetitions = 3,
                hasCloze = true,
            ),
        )
    }

    @Test
    fun mixedStaysRecognitionBelowProductionThreshold() {
        repeat(40) { seed ->
            val mode = PracticeModeSelector.select(
                style = PracticeStyle.MIXED,
                repetitions = 1,
                hasCloze = true,
                rng = Random(seed.toLong()),
            )
            assertTrue("$mode should be recognition", mode in recognition)
        }
    }

    @Test
    fun mixedEscalatesToAdvancedModesAtOrAboveThreshold() {
        repeat(40) { seed ->
            val mode = PracticeModeSelector.select(
                style = PracticeStyle.MIXED,
                repetitions = PracticeModeSelector.PRODUCTION_REPS,
                hasCloze = true,
                rng = Random(seed.toLong()),
            )
            assertTrue("$mode should be production/listening/speak", mode in production)
        }
    }

    @Test
    fun mixedProductionNeverReturnsClozeWhenUnavailable() {
        repeat(40) { seed ->
            val mode = PracticeModeSelector.select(
                style = PracticeStyle.MIXED,
                repetitions = 5,
                hasCloze = false,
                rng = Random(seed.toLong()),
            )
            assertTrue(
                "$mode must not require cloze",
                mode != PracticeMode.CLOZE &&
                    mode != PracticeMode.LISTENING_CLOZE &&
                    mode != PracticeMode.LISTENING_MEANING,
            )
        }
    }

    @Test
    fun mixedProductionIncludesSpeakAndListeningAcrossSeeds() {
        val seen = mutableSetOf<PracticeMode>()
        repeat(200) { seed ->
            seen += PracticeModeSelector.select(
                style = PracticeStyle.MIXED,
                repetitions = 5,
                hasCloze = true,
                rng = Random(seed.toLong()),
            )
        }
        assertTrue(PracticeMode.SPEAK in seen)
        assertTrue(PracticeMode.LISTENING_CLOZE in seen || PracticeMode.LISTENING_MEANING in seen)
        assertTrue(PracticeMode.TYPED_RECALL in seen || PracticeMode.CLOZE in seen)
    }

    @Test
    fun explicitListeningStaysWordLevelBeforeProductionThreshold() {
        assertEquals(
            PracticeMode.LISTENING,
            PracticeModeSelector.select(
                style = PracticeStyle.LISTENING,
                repetitions = 0,
                hasCloze = true,
            ),
        )
        assertEquals(
            PracticeMode.LISTENING,
            PracticeModeSelector.select(
                style = PracticeStyle.LISTENING,
                repetitions = 1,
                hasCloze = true,
            ),
        )
    }

    @Test
    fun explicitListeningEscalatesToSentenceModesWhenExampleSupportsCloze() {
        val sentenceListening = setOf(PracticeMode.LISTENING_CLOZE, PracticeMode.LISTENING_MEANING)
        repeat(20) { seed ->
            val mode = PracticeModeSelector.select(
                style = PracticeStyle.LISTENING,
                repetitions = PracticeModeSelector.PRODUCTION_REPS,
                hasCloze = true,
                rng = Random(seed.toLong()),
            )
            assertTrue("$mode should be sentence listening", mode in sentenceListening)
        }
    }

    @Test
    fun explicitListeningFallsBackToWordListeningWithoutClozeExample() {
        repeat(10) { seed ->
            assertEquals(
                PracticeMode.LISTENING,
                PracticeModeSelector.select(
                    style = PracticeStyle.LISTENING,
                    repetitions = 5,
                    hasCloze = false,
                    rng = Random(seed.toLong()),
                ),
            )
        }
    }

    @Test
    fun explicitSpeakIsRecognitionOnFirstExposureThenSpeak() {
        assertEquals(
            PracticeMode.MULTIPLE_CHOICE,
            PracticeModeSelector.select(
                style = PracticeStyle.SPEAK,
                repetitions = 0,
                hasCloze = true,
            ),
        )
        assertEquals(
            PracticeMode.SPEAK,
            PracticeModeSelector.select(
                style = PracticeStyle.SPEAK,
                repetitions = 3,
                hasCloze = false,
            ),
        )
    }
}

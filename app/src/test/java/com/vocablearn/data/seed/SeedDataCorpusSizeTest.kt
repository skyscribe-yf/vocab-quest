package com.vocablearn.data.seed

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Locks the P1 content-pack target (design doc "Corpus"): built-in seed words across the five
 * decks should land in the ~250-300 range, not silently regress back toward the old ~100-word
 * corpus or balloon past the agreed scope.
 */
class SeedDataCorpusSizeTest {

    @Test
    fun totalSeedWordCountIsWithinLaunchPackRange() {
        val total = SeedData.totalSeedWordCount()

        assertTrue("expected total seed word count >= 250, was $total", total >= 250)
        assertTrue("expected total seed word count <= 300, was $total", total <= 300)
    }
}

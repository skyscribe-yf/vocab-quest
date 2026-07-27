package com.vocablearn.data.seed

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Locks the built-in Zhejiang grade-pack corpus size so it does not silently shrink
 * or explode without review.
 */
class SeedDataCorpusSizeTest {

    @Test
    fun totalSeedWordCountIsWithinGradePackRange() {
        val total = SeedData.totalSeedWordCount()
        val grade7Sem1 = ZhejiangGradeSeedWords.grade7Sem1.size
        val grade7Sem2 = ZhejiangGradeSeedWords.grade7Sem2.size
        val grade8Sem1 = ZhejiangGradeSeedWords.grade8Sem1.size

        assertTrue("expected grade7Sem1 >= 250, was $grade7Sem1", grade7Sem1 >= 250)
        assertTrue("expected grade7Sem2 >= 400, was $grade7Sem2", grade7Sem2 >= 400)
        assertTrue("expected grade8Sem1 >= 500, was $grade8Sem1", grade8Sem1 >= 500)
        assertTrue(
            "expected total == sum of packs, was $total",
            total == grade7Sem1 + grade7Sem2 + grade8Sem1,
        )
        assertTrue("expected total seed word count >= 1100, was $total", total >= 1100)
        assertTrue("expected total seed word count <= 1600, was $total", total <= 1600)
    }
}

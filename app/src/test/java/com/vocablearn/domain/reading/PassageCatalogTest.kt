package com.vocablearn.domain.reading

import com.vocablearn.data.seed.SeedData
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Locks the P1 "Passages" target (design doc): the launch pack should ship 10-15 short
 * passages, and every targetWord referenced by a passage must exist in the shared seed
 * corpus — otherwise reading practice would quiz on words the learner never sees.
 */
class PassageCatalogTest {

    @Test
    fun catalogSizeIsWithinLaunchPackRange() {
        val size = PassageCatalog.all.size

        assertTrue("expected 10..15 passages, was $size", size in 10..15)
    }

    @Test
    fun everyPassageHasAtLeastOneTargetWord() {
        PassageCatalog.all.forEach { passage ->
            assertTrue("passage ${passage.id} has no targetWords", passage.targetWords.isNotEmpty())
        }
    }

    @Test
    fun everyPassageIdIsUnique() {
        val ids = PassageCatalog.all.map { it.id }

        assertTrue("passage ids must be unique, found $ids", ids.size == ids.toSet().size)
    }

    @Test
    fun everyTargetWordExistsInTheSeedCorpus() {
        val seedWords = SeedData.allWordTexts()

        PassageCatalog.all.forEach { passage ->
            passage.targetWords.forEach { target ->
                assertTrue(
                    "passage '${passage.id}' targets '$target', which is not in the seed corpus",
                    target in seedWords,
                )
            }
        }
    }

    @Test
    fun everyTargetWordAppearsInThePassageBody() {
        PassageCatalog.all.forEach { passage ->
            passage.targetWords.forEach { target ->
                val containsWholeWord = Regex("\\b${Regex.escape(target)}\\b", RegexOption.IGNORE_CASE)
                    .containsMatchIn(passage.body)
                assertTrue(
                    "passage '${passage.id}' body does not contain target word '$target'",
                    containsWholeWord,
                )
            }
        }
    }
}

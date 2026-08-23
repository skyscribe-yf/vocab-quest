package com.vocablearn.domain.reading

import com.vocablearn.data.seed.SeedData
import com.vocablearn.domain.curriculum.CurriculumPack
import com.vocablearn.domain.curriculum.UnitCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Locks the P1 "Passages" target (design doc): ship 10-15 short passages, and every
 * targetWord referenced by a passage must exist in the shared seed corpus — otherwise
 * reading practice would quiz on words the learner never sees.
 */
class PassageCatalogTest {

    @Test
    fun catalogHasOnePassagePerTextbookUnit() {
        assertEquals(26, PassageCatalog.all.size)
    }

    @Test
    fun everyPassageMapsToATextbookUnitAndTargetsStayInThatUnit() {
        val byTags = SeedData.seedWordsByTags()
        PassageCatalog.all.forEach { passage ->
            val unit = UnitCatalog.byId(passage.unitId)
            assertTrue(unit != null && unit.pack != CurriculumPack.MY_WORDS)
            val allowed = byTags[unit!!.seedTags].orEmpty()
            passage.targetWords.forEach { target ->
                assertTrue("$target not in ${unit.id}", target in allowed)
            }
        }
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

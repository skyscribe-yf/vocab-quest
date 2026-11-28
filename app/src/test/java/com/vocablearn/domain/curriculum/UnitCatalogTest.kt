package com.vocablearn.domain.curriculum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnitCatalogTest {
    @Test
    fun catalogHasTwentySixTextbookUnitsAndMyWords() {
        assertEquals(27, UnitCatalog.all.size)
        assertEquals(26, UnitCatalog.all.count { it.pack != CurriculumPack.MY_WORDS })
        assertEquals(UnitCatalog.MY_WORDS_ID, UnitCatalog.all.last().id)
    }

    @Test
    fun idsAreUniqueAndResolveUnknownToDefault() {
        assertEquals(UnitCatalog.all.size, UnitCatalog.all.map { it.id }.toSet().size)
        assertEquals(UnitCatalog.DEFAULT_ID, UnitCatalog.resolve(null).id)
        assertEquals(UnitCatalog.DEFAULT_ID, UnitCatalog.resolve("").id)
        assertEquals(UnitCatalog.DEFAULT_ID, UnitCatalog.resolve("not-a-unit").id)
        assertEquals("g7s2_u3", UnitCatalog.resolve("g7s2_u3").id)
        assertNull(UnitCatalog.byId("not-a-unit"))
    }

    @Test
    fun scopeUsesExactSeedTagsOrMyWords() {
        val unit = UnitCatalog.byId("g8s1_u1")!!
        assertEquals(LearnScope.Textbook("grade8,unit1"), UnitCatalog.scopeFor(unit))
        assertEquals(LearnScope.MyWords, UnitCatalog.scopeFor(UnitCatalog.byId(UnitCatalog.MY_WORDS_ID)!!))
        assertNull(UnitCatalog.byId(UnitCatalog.MY_WORDS_ID)!!.seedTags)
    }

    @Test
    fun textbookTagsMatchExistingSeedTokenPairs() {
        val tags = UnitCatalog.all.mapNotNull { it.seedTags }
        assertEquals(26, tags.size)
        assertTrue(tags.all { it.count { ch -> ch == ',' } == 1 })
        assertEquals("grade7,starter1", UnitCatalog.byId(UnitCatalog.DEFAULT_ID)!!.seedTags)
    }
}

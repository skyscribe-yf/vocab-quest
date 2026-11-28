package com.vocablearn.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AvatarCatalogTest {
    @Test
    fun `known avatar keys resolve to their selected emoji`() {
        assertEquals("🦊", AvatarCatalog.forSeed("fox").emoji)
        assertEquals("🦄", AvatarCatalog.forSeed("unicorn").emoji)
        assertTrue(AvatarCatalog.contains("owl"))
        assertFalse(AvatarCatalog.contains("not-an-avatar"))
    }

    @Test
    fun `legacy seeds resolve to one stable catalog avatar`() {
        assertEquals(AvatarCatalog.forSeed("Ada"), AvatarCatalog.forSeed("Ada"))
    }
}

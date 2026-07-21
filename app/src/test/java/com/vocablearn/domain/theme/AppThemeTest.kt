package com.vocablearn.domain.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppThemeTest {

    @Test
    fun `sunrise always unlocked`() {
        assertTrue(AppThemeCatalog.isUnlocked(AppThemeId.SUNRISE, 0))
        assertTrue(AppThemeCatalog.isUnlocked(AppThemeId.SUNRISE, 100))
    }

    @Test
    fun `lagoon unlocks at three total stars`() {
        assertFalse(AppThemeCatalog.isUnlocked(AppThemeId.LAGOON, 2))
        assertTrue(AppThemeCatalog.isUnlocked(AppThemeId.LAGOON, 3))
    }

    @Test
    fun `ember unlocks at six total stars`() {
        assertFalse(AppThemeCatalog.isUnlocked(AppThemeId.EMBER, 5))
        assertTrue(AppThemeCatalog.isUnlocked(AppThemeId.EMBER, 6))
    }

    @Test
    fun `available list grows with stars`() {
        assertEquals(listOf(AppThemeId.SUNRISE), AppThemeCatalog.available(0))
        assertEquals(
            listOf(AppThemeId.SUNRISE, AppThemeId.LAGOON),
            AppThemeCatalog.available(3),
        )
        assertEquals(AppThemeId.entries.toList(), AppThemeCatalog.available(6))
    }

    @Test
    fun `fromKey falls back to sunrise`() {
        assertEquals(AppThemeId.SUNRISE, AppThemeCatalog.fromKey(null))
        assertEquals(AppThemeId.SUNRISE, AppThemeCatalog.fromKey("nope"))
        assertEquals(AppThemeId.LAGOON, AppThemeCatalog.fromKey("lagoon"))
    }

    @Test
    fun `resolveEquipped clamps locked theme to sunrise`() {
        assertEquals(
            AppThemeId.SUNRISE,
            AppThemeCatalog.resolveEquipped("ember", totalWordIslesStars = 0),
        )
        assertEquals(
            AppThemeId.EMBER,
            AppThemeCatalog.resolveEquipped("ember", totalWordIslesStars = 6),
        )
    }
}

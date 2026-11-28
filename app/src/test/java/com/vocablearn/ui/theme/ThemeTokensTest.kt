package com.vocablearn.ui.theme

import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.vocablearn.domain.theme.AppThemeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/**
 * Pins the design foundation. These are the two things that silently rot: a role falling back
 * to Material's purple baseline, and a text/background pair dropping below readable contrast.
 *
 * Unit test (no device): colours and shapes are plain values.
 */
class ThemeTokensTest {

    // ---- Roles are owned, not inherited from Material's baseline -------------------------

    @Test
    fun `light scheme overrides every role the app relies on`() {
        val baseline = lightColorScheme()
        val owned = listOf<Pair<String, Pair<Color, Color>>>(
            "primary" to (baseline.primary to LightColors.primary),
            "primaryContainer" to (baseline.primaryContainer to LightColors.primaryContainer),
            "secondaryContainer" to (baseline.secondaryContainer to LightColors.secondaryContainer),
            "tertiaryContainer" to (baseline.tertiaryContainer to LightColors.tertiaryContainer),
            "surfaceVariant" to (baseline.surfaceVariant to LightColors.surfaceVariant),
            "surfaceContainer" to (baseline.surfaceContainer to LightColors.surfaceContainer),
            "surfaceContainerHigh" to (baseline.surfaceContainerHigh to LightColors.surfaceContainerHigh),
            "surfaceContainerHighest" to (baseline.surfaceContainerHighest to LightColors.surfaceContainerHighest),
            "inverseSurface" to (baseline.inverseSurface to LightColors.inverseSurface),
            "errorContainer" to (baseline.errorContainer to LightColors.errorContainer),
            "outline" to (baseline.outline to LightColors.outline),
            "outlineVariant" to (baseline.outlineVariant to LightColors.outlineVariant),
        )
        owned.forEach { (name, pair) ->
            assertNotEquals("light role $name still falls back to the Material default", pair.first, pair.second)
        }
    }

    @Test
    fun `dark scheme overrides every role the app relies on`() {
        val baseline = darkColorScheme()
        val owned = listOf<Pair<String, Pair<Color, Color>>>(
            "primary" to (baseline.primary to DarkColors.primary),
            "primaryContainer" to (baseline.primaryContainer to DarkColors.primaryContainer),
            "secondaryContainer" to (baseline.secondaryContainer to DarkColors.secondaryContainer),
            "tertiaryContainer" to (baseline.tertiaryContainer to DarkColors.tertiaryContainer),
            "surfaceVariant" to (baseline.surfaceVariant to DarkColors.surfaceVariant),
            "surfaceContainer" to (baseline.surfaceContainer to DarkColors.surfaceContainer),
            "surfaceContainerHigh" to (baseline.surfaceContainerHigh to DarkColors.surfaceContainerHigh),
            "surfaceContainerHighest" to (baseline.surfaceContainerHighest to DarkColors.surfaceContainerHighest),
            "inverseSurface" to (baseline.inverseSurface to DarkColors.inverseSurface),
            "errorContainer" to (baseline.errorContainer to DarkColors.errorContainer),
            "outline" to (baseline.outline to DarkColors.outline),
            "outlineVariant" to (baseline.outlineVariant to DarkColors.outlineVariant),
        )
        owned.forEach { (name, pair) ->
            assertNotEquals("dark role $name still falls back to the Material default", pair.first, pair.second)
        }
    }

    @Test
    fun `shape scale is the app's own corner language`() {
        val baseline = Shapes()
        assertNotEquals(baseline.extraSmall, VocabShapes.extraSmall)
        assertNotEquals(baseline.small, VocabShapes.small)
        assertNotEquals(baseline.medium, VocabShapes.medium)
        assertNotEquals(baseline.large, VocabShapes.large)
    }

    // ---- Text is readable on the surface it is drawn on ----------------------------------

    @Test
    fun `light scheme text pairs meet WCAG AA`() {
        val pairs = listOf(
            "onSurface on surface" to (LightColors.onSurface to LightColors.surface),
            "onSurface on background" to (LightColors.onSurface to LightColors.background),
            "onSurfaceVariant on surfaceContainerLow" to (LightColors.onSurfaceVariant to LightColors.surfaceContainerLow),
            "onSurfaceVariant on surfaceContainerHighest" to (LightColors.onSurfaceVariant to LightColors.surfaceContainerHighest),
            "onPrimaryContainer on primaryContainer" to (LightColors.onPrimaryContainer to LightColors.primaryContainer),
            "onSecondaryContainer on secondaryContainer" to (LightColors.onSecondaryContainer to LightColors.secondaryContainer),
            "onTertiaryContainer on tertiaryContainer" to (LightColors.onTertiaryContainer to LightColors.tertiaryContainer),
            "onErrorContainer on errorContainer" to (LightColors.onErrorContainer to LightColors.errorContainer),
            "onError on error" to (LightColors.onError to LightColors.error),
        )
        assertContrast(pairs, min = 4.5)
    }

    @Test
    fun `dark scheme text pairs meet WCAG AA`() {
        val pairs = listOf(
            "onSurface on surface" to (DarkColors.onSurface to DarkColors.surface),
            "onSurface on background" to (DarkColors.onSurface to DarkColors.background),
            "onSurfaceVariant on surfaceContainerLow" to (DarkColors.onSurfaceVariant to DarkColors.surfaceContainerLow),
            "onSurfaceVariant on surfaceContainerHighest" to (DarkColors.onSurfaceVariant to DarkColors.surfaceContainerHighest),
            "onPrimaryContainer on primaryContainer" to (DarkColors.onPrimaryContainer to DarkColors.primaryContainer),
            "onSecondaryContainer on secondaryContainer" to (DarkColors.onSecondaryContainer to DarkColors.secondaryContainer),
            "onTertiaryContainer on tertiaryContainer" to (DarkColors.onTertiaryContainer to DarkColors.tertiaryContainer),
            "onErrorContainer on errorContainer" to (DarkColors.onErrorContainer to DarkColors.errorContainer),
            "onError on error" to (DarkColors.onError to DarkColors.error),
        )
        assertContrast(pairs, min = 4.5)
    }

    @Test
    fun `reward inks stay readable on both themes' surfaces`() {
        assertContrast(
            listOf(
                "gold ink on light surface" to (RewardInk.Light.gold to LightColors.surface),
                "grass ink on light surface" to (RewardInk.Light.grass to LightColors.surface),
                "coral ink on light surface" to (RewardInk.Light.coral to LightColors.surface),
                "grape ink on light surface" to (RewardInk.Light.grape to LightColors.surface),
                "sky ink on light surface" to (RewardInk.Light.sky to LightColors.surface),
                "gold ink on dark surface" to (RewardInk.Dark.gold to DarkColors.surface),
                "grass ink on dark surface" to (RewardInk.Dark.grass to DarkColors.surface),
                "coral ink on dark surface" to (RewardInk.Dark.coral to DarkColors.surface),
                "grape ink on dark surface" to (RewardInk.Dark.grape to DarkColors.surface),
                "sky ink on dark surface" to (RewardInk.Dark.sky to DarkColors.surface),
            ),
            min = 4.5,
        )
    }

    @Test
    fun `forFill maps every reward fill to its readable ink`() {
        val ink = RewardInk.Light
        assertEquals(ink.gold, ink.forFill(RewardPalette.gold))
        assertEquals(ink.grass, ink.forFill(RewardPalette.grass))
        assertEquals(ink.coral, ink.forFill(RewardPalette.coral))
        assertEquals(ink.grape, ink.forFill(RewardPalette.grape))
        assertEquals(ink.sky, ink.forFill(RewardPalette.sky))
        // Non-reward colours pass through untouched.
        assertEquals(Color(0xFF123456), ink.forFill(Color(0xFF123456)))
    }

    @Test
    fun `every equipped theme palette exposes an accent`() {
        AppThemeId.entries.forEach { id ->
            val palette = AppThemePalette.forId(id)
            assertEquals(id, palette.id)
            assertTrue("accent for $id must be opaque", palette.accent.alpha == 1f)
        }
    }

    // ---- helpers ------------------------------------------------------------------------ 

    private fun assertContrast(pairs: List<Pair<String, Pair<Color, Color>>>, min: Double) {
        pairs.forEach { (label, colors) ->
            val ratio = contrastRatio(colors.first, colors.second)
            assertTrue(
                "$label is only ${"%.2f".format(ratio)}:1 (needs >= $min:1)",
                ratio >= min,
            )
        }
    }

    private fun contrastRatio(a: Color, b: Color): Double {
        val la = relativeLuminance(a)
        val lb = relativeLuminance(b)
        val lighter = maxOf(la, lb)
        val darker = minOf(la, lb)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun relativeLuminance(color: Color): Double {
        fun channel(value: Float): Double {
            val v = value.toDouble()
            return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
    }
}

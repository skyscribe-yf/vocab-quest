package com.vocablearn.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Every role is set explicitly: M3's semantic surfaces (navigation bar, sheets, menus, chips,
// dialogs) read from the *Container roles, and leaving them unset is what makes an app look
// like stock Material instead of itself.
// `internal` (not private) so ThemeTokensTest can pin every role against the Material baseline.
internal val LightColors = lightColorScheme(
    primary = Blue40,
    onPrimary = Color.White,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    inversePrimary = LightInversePrimary,
    secondary = LightSecondary,
    onSecondary = Color.White,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSecondaryContainer,
    tertiary = LightTertiary,
    onTertiary = Color.White,
    tertiaryContainer = LightTertiaryContainer,
    onTertiaryContainer = LightOnTertiaryContainer,
    background = SurfaceLight,
    onBackground = OnSurfaceLight,
    surface = Color.White,
    onSurface = OnSurfaceLight,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceTint = Blue40,
    surfaceDim = LightSurfaceDim,
    surfaceBright = LightSurfaceBright,
    surfaceContainerLowest = LightSurfaceContainerLowest,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = LightSurfaceContainerHighest,
    inverseSurface = LightInverseSurface,
    inverseOnSurface = LightInverseOnSurface,
    error = LightError,
    onError = Color.White,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    scrim = Color.Black,
)

internal val DarkColors = darkColorScheme(
    primary = Blue80,
    onPrimary = Color(0xFF20275A),
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    inversePrimary = DarkInversePrimary,
    secondary = Cyan80,
    onSecondary = Color(0xFF0E353B),
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = DarkTertiary,
    onTertiary = Color(0xFF422C00),
    tertiaryContainer = DarkTertiaryContainer,
    onTertiaryContainer = DarkOnTertiaryContainer,
    background = SurfaceDark,
    onBackground = OnSurfaceDark,
    surface = Color(0xFF1B1A21),
    onSurface = OnSurfaceDark,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceTint = Blue80,
    surfaceDim = DarkSurfaceDim,
    surfaceBright = DarkSurfaceBright,
    surfaceContainerLowest = DarkSurfaceContainerLowest,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    surfaceContainerHighest = DarkSurfaceContainerHighest,
    inverseSurface = DarkInverseSurface,
    inverseOnSurface = DarkInverseOnSurface,
    error = DarkError,
    onError = Color(0xFF690005),
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    scrim = Color.Black,
)

/** Extra "reward" colors exposed through a CompositionLocal so badges/XP share one palette. */
object RewardPalette {
    val gold = Gold
    val grass = Grass
    val coral = Coral
    val grape = Grape
    val sky = Sky
}

/**
 * Readable counterparts of [RewardPalette] for text/icons drawn *on* a surface. Fills stay
 * vivid; these keep contrast legal in both light and dark themes.
 */
data class RewardInk(
    val gold: Color,
    val grass: Color,
    val coral: Color,
    val grape: Color,
    val sky: Color,
) {
    companion object {
        val Light = RewardInk(GoldInkLight, GrassInkLight, CoralInkLight, GrapeInkLight, SkyInkLight)
        val Dark = RewardInk(GoldInkDark, GrassInkDark, CoralInkDark, GrapeInkDark, SkyInkDark)
    }
}

val LocalRewardInk = staticCompositionLocalOf { RewardInk.Light }

/** Maps a vivid reward fill to its readable ink sibling (identity for non-reward colors). */
fun RewardInk.forFill(fill: Color): Color = when (fill) {
    RewardPalette.gold -> gold
    RewardPalette.grass -> grass
    RewardPalette.coral -> coral
    RewardPalette.grape -> grape
    RewardPalette.sky -> sky
    else -> fill
}

/** True when the dark scheme is active — handy for illustration/emoji tint decisions. */
val LocalIsDarkTheme = staticCompositionLocalOf { false }

@Composable
fun VocabQuestTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkColors else LightColors
    CompositionLocalProvider(
        LocalRewardInk provides if (darkTheme) RewardInk.Dark else RewardInk.Light,
        LocalIsDarkTheme provides darkTheme,
    ) {
        MaterialTheme(
            colorScheme = colors,
            typography = VocabTypography,
            shapes = VocabShapes,
            content = content,
        )
    }
}

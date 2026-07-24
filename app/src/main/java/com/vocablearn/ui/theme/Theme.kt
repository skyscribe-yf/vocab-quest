package com.vocablearn.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Blue40,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE2E5FF),
    onPrimaryContainer = Color(0xFF151A4D),
    secondary = Cyan40,
    onSecondary = Color.White,
    tertiary = GoldDark,
    onTertiary = Color.White,
    background = SurfaceLight,
    onBackground = OnSurfaceLight,
    surface = Color.White,
    onSurface = OnSurfaceLight,
    surfaceVariant = Color(0xFFF0EFF6),
    onSurfaceVariant = Color(0xFF4C4A55),
    outline = Color(0xFF79747E),
    outlineVariant = Color(0xFFCAC6D0),
    error = Coral,
    onError = Color.White,
)

private val DarkColors = darkColorScheme(
    primary = Blue80,
    onPrimary = Color(0xFF20275A),
    primaryContainer = Blue40,
    onPrimaryContainer = Color.White,
    secondary = Cyan80,
    onSecondary = Color(0xFF0E353B),
    tertiary = Gold,
    onTertiary = Color(0xFF442C00),
    background = SurfaceDark,
    onBackground = OnSurfaceDark,
    surface = Color(0xFF1C1B21),
    onSurface = OnSurfaceDark,
    surfaceVariant = Color(0xFF47464F),
    error = Coral,
    onError = Color.White,
)

/** Extra "reward" colors exposed through a CompositionLocal so badges/XP share one palette. */
object RewardPalette {
    val gold = Gold
    val grass = Grass
    val coral = Coral
    val grape = Grape
    val sky = Sky
}

@Composable
fun VocabQuestTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    // Enable edge-to-edge styling on the activity window once, at first composition.
    val colors = if (darkTheme) DarkColors else LightColors
    MaterialTheme(
        colorScheme = colors,
        typography = VocabTypography,
        content = content,
    )
}

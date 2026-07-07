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
    primaryContainer = Blue80,
    onPrimaryContainer = Color(0xFF0B1A4A),
    secondary = Cyan40,
    onSecondary = Color.White,
    tertiary = GoldDark,
    onTertiary = Color(0xFF3A2A00),
    background = SurfaceLight,
    onBackground = OnSurfaceLight,
    surface = Color.White,
    onSurface = OnSurfaceLight,
    surfaceVariant = Color(0xFFE3E8F5),
    error = Coral,
    onError = Color.White,
)

private val DarkColors = darkColorScheme(
    primary = Blue80,
    onPrimary = Color(0xFF0B1A4A),
    primaryContainer = Blue40,
    onPrimaryContainer = Color.White,
    secondary = Cyan80,
    onSecondary = Color(0xFF003640),
    tertiary = Gold,
    onTertiary = Color(0xFF3A2A00),
    background = SurfaceDark,
    onBackground = OnSurfaceDark,
    surface = Color(0xFF1B2030),
    onSurface = OnSurfaceDark,
    surfaceVariant = Color(0xFF2A3144),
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
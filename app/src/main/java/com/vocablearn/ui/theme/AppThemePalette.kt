package com.vocablearn.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.vocablearn.domain.theme.AppThemeId

/**
 * Accent + map colors for the equipped light theme. Does not replace MaterialTheme wholesale.
 */
data class AppThemePalette(
    val id: AppThemeId,
    val accent: Color,
    val mapSkyTop: Color,
    val mapSeaBottom: Color,
    val islandFill: Color,
    val islandLocked: Color,
    val path: Color,
    val landmarkLit: Color,
    val landmarkGhost: Color,
) {
    companion object {
        fun forId(id: AppThemeId): AppThemePalette = when (id) {
            AppThemeId.SUNRISE -> AppThemePalette(
                id = id,
                accent = Color(0xFF3457B8),
                mapSkyTop = Color(0xFFFFE0A3),
                mapSeaBottom = Color(0xFF59C3FF),
                islandFill = Color(0xFFFFF6D8),
                islandLocked = Color(0xFFD0D5E2),
                path = Color(0xFFFFC93C),
                landmarkLit = Color(0xFFE0A800),
                landmarkGhost = Color(0x66FFFFFF),
            )
            AppThemeId.LAGOON -> AppThemePalette(
                id = id,
                accent = Color(0xFF2BA6BC),
                mapSkyTop = Color(0xFFB8F0FF),
                mapSeaBottom = Color(0xFF1E7A8C),
                islandFill = Color(0xFFE8FFF6),
                islandLocked = Color(0xFFB0C4C8),
                path = Color(0xFF5BC97A),
                landmarkLit = Color(0xFF2BA6BC),
                landmarkGhost = Color(0x66E8FFF6),
            )
            AppThemeId.EMBER -> AppThemePalette(
                id = id,
                accent = Color(0xFFE85D4C),
                mapSkyTop = Color(0xFFFFB38A),
                mapSeaBottom = Color(0xFF5C2A4A),
                islandFill = Color(0xFFFFE8D6),
                islandLocked = Color(0xFFC4B0B0),
                path = Color(0xFFFF6B6B),
                landmarkLit = Color(0xFFFFC93C),
                landmarkGhost = Color(0x66FFE8D6),
            )
        }

        val Default = forId(AppThemeId.SUNRISE)
    }
}

val LocalAppThemePalette = staticCompositionLocalOf { AppThemePalette.Default }

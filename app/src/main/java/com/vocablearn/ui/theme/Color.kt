package com.vocablearn.ui.theme

import androidx.compose.ui.graphics.Color

// Soft, storybook neutrals keep learning content calm; reward tones are reserved for feedback.
// Hue anchors — these stay stable across light/dark so the app never changes personality.
val Blue40 = Color(0xFF4C5BA8)
val Blue80 = Color(0xFFC7CCFF)
val BlueGrey40 = Color(0xFF555C76)
val BlueGrey80 = Color(0xFFBEC4DB)
val Cyan40 = Color(0xFF356F78)
val Cyan80 = Color(0xFF9EDAE2)

val Gold = Color(0xFFD69A2D)
val GoldDark = Color(0xFFA66B00)
val Grass = Color(0xFF3E8663)
val Coral = Color(0xFFC45863)
val Grape = Color(0xFF7562B5)
val Sky = Color(0xFF3F7F9E)

val SurfaceLight = Color(0xFFFBF9FF)
val SurfaceDark = Color(0xFF14131A)
val OnSurfaceLight = Color(0xFF1D1B20)
val OnSurfaceDark = Color(0xFFE6E1E9)

// ---- Light role values --------------------------------------------------------------
// Every role is spelled out so no Material default (the purple baseline) can leak into
// navigation bars, sheets, dialogs, chips or menus.

val LightPrimaryContainer = Color(0xFFE3E6FF)
val LightOnPrimaryContainer = Color(0xFF1A2050)
val LightSecondary = Cyan40
val LightSecondaryContainer = Color(0xFFCDE9EE)
val LightOnSecondaryContainer = Color(0xFF0C3A42)
val LightTertiary = GoldDark
val LightTertiaryContainer = Color(0xFFFFE5BC)
val LightOnTertiaryContainer = Color(0xFF3D2600)
val LightError = Color(0xFFAF4A56)
val LightErrorContainer = Color(0xFFFFDAD6)
val LightOnErrorContainer = Color(0xFF410E0B)
val LightSurfaceVariant = Color(0xFFEFEDF6)
val LightOnSurfaceVariant = Color(0xFF4A4855)
val LightOutline = Color(0xFF767280)
val LightOutlineVariant = Color(0xFFC9C5D2)
val LightSurfaceContainerLowest = Color(0xFFFFFFFF)
val LightSurfaceContainerLow = Color(0xFFF8F6FD)
val LightSurfaceContainer = Color(0xFFF2F0F9)
val LightSurfaceContainerHigh = Color(0xFFECEAF4)
val LightSurfaceContainerHighest = Color(0xFFE5E3EE)
val LightSurfaceDim = Color(0xFFDEDBE6)
val LightSurfaceBright = Color(0xFFFCFAFF)
val LightInverseSurface = Color(0xFF2F2E36)
val LightInverseOnSurface = Color(0xFFF2EFF7)
val LightInversePrimary = Color(0xFFC7CDFF)

// ---- Dark role values ---------------------------------------------------------------

val DarkPrimaryContainer = Color(0xFF35428C)
val DarkOnPrimaryContainer = Color(0xFFE2E5FF)
val DarkSecondaryContainer = Color(0xFF1C4C55)
val DarkOnSecondaryContainer = Color(0xFFCDE9EE)
val DarkTertiary = Color(0xFFF0C05A)
val DarkTertiaryContainer = Color(0xFF63430A)
val DarkOnTertiaryContainer = Color(0xFFFFE5BC)
val DarkError = Color(0xFFFFB4AB)
val DarkErrorContainer = Color(0xFF93000A)
val DarkOnErrorContainer = Color(0xFFFFDAD6)
val DarkSurfaceVariant = Color(0xFF47464F)
val DarkOnSurfaceVariant = Color(0xFFC9C5D2)
val DarkOutline = Color(0xFF9C97A6)
val DarkOutlineVariant = Color(0xFF47464F)
val DarkSurfaceContainerLowest = Color(0xFF0F0E14)
val DarkSurfaceContainerLow = Color(0xFF19181F)
val DarkSurfaceContainer = Color(0xFF1E1D25)
val DarkSurfaceContainerHigh = Color(0xFF292830)
val DarkSurfaceContainerHighest = Color(0xFF34323B)
val DarkSurfaceDim = Color(0xFF14131A)
val DarkSurfaceBright = Color(0xFF3A3841)
val DarkInverseSurface = Color(0xFFE6E1E9)
val DarkInverseOnSurface = Color(0xFF303036)
val DarkInversePrimary = Color(0xFF4C5BA8)

// ---- Readable reward inks -----------------------------------------------------------
// Reward fills (above) stay vivid for surfaces; these darker/lighter inks are what text
// and icons should use so gold-on-white never falls below readable contrast.

val GoldInkLight = Color(0xFF82560A)
val GrassInkLight = Color(0xFF2C6A4C)
val CoralInkLight = Color(0xFFA8444F)
val GrapeInkLight = Color(0xFF5B4A96)
val SkyInkLight = Color(0xFF2C6480)

val GoldInkDark = Color(0xFFF2C878)
val GrassInkDark = Color(0xFF9BD8B7)
val CoralInkDark = Color(0xFFFFB3B8)
val GrapeInkDark = Color(0xFFCFC0FF)
val SkyInkDark = Color(0xFFA8D6EA)

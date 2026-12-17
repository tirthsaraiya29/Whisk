package com.whisk.ui.theme

import androidx.compose.ui.graphics.Color

val TrueBlack = Color(0xFF000000)
val TrueWhite = Color(0xFFFFFFFF)

// Whisk's ink-and-slate dark workspace palette.
val DarkSurface = Color(0xFF0B0F14)
val DarkSurfaceVariant = Color(0xFF121923)
val DarkSurfaceElevated = Color(0xFF1A2431)
val DarkHairline = Color(0xFF202B39)
val DarkBorder = Color(0xFF314155)
val DarkTextPrimary = Color(0xFFF1F5F9)
val DarkTextSecondary = Color(0xFFA7B4C5)
val DarkTextMuted = Color(0xFF728197)

// A cool paper palette with stronger separation between canvas and content.
val LightSurface = Color(0xFFF5F7FB)
val LightSurfaceVariant = Color(0xFFEEF2F7)
val LightSurfaceElevated = Color(0xFFFFFFFF)
val LightHairline = Color(0xFFE4EAF2)
val LightBorder = Color(0xFFD5DFEA)
val LightTextPrimary = Color(0xFF172033)
val LightTextSecondary = Color(0xFF536176)
val LightTextMuted = Color(0xFF7C899B)

// Whisk's signature violet with restrained supporting accents.
val WhiskPurple = Color(0xFF7164E8)
val WhiskBlue = Color(0xFF4776E6)
val WhiskIndigo = Color(0xFF665DE8)
val WhiskTeal = Color(0xFF35B9A5)
val NothingRed = Color(0xFFE05262)
val StatusGreen = Color(0xFF20A779)
val StatusAmber = Color(0xFFD99A32)

data class ThemeColorTokens(
    val surface: Color,
    val surfaceVariant: Color,
    val surfaceElevated: Color,
    val border: Color,
    val hairline: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
)

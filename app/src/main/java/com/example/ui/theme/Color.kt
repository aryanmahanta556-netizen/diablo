package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Refined Dark Obsidian Palette (deep near-black, subtly lighter surfaces, one ice-blue accent)
val DarkBackground = Color(0xFF090B0E)
val DarkSurfaceLow = Color(0xFF0E1116)
val DarkSurface = Color(0xFF141820)
val DarkSurfaceHigh = Color(0xFF1B202B)
val DarkSurfaceHighest = Color(0xFF232936)
val DarkOutline = Color(0xFF2A3242)
val DarkOutlineVariant = Color(0xFF1F2531)

val DarkIceAccent = Color(0xFF8CC8F5)
val DarkIceAccentSoft = Color(0xFFB5DCFA)
val DarkIceContainer = Color(0xFF152534)
val DarkIceOnContainer = Color(0xFFDCEFFC)

val DarkTextPrimary = Color(0xFFEDF1F6)
val DarkTextSecondary = Color(0xFF8E9AAB)
val DarkTextMuted = Color(0xFF636F80)

val DarkErrorRed = Color(0xFFE5535B)
val DarkErrorContainer = Color(0xFF2E1418)
val DarkOnErrorContainer = Color(0xFFFFD8DB)
val DarkSuccess = Color(0xFF4BBF8B)
val DarkAmber = Color(0xFFD9A243)

// Matching Calm Light Palette
val LightBackground = Color(0xFFF6F7F9)
val LightSurfaceLow = Color(0xFFFFFFFF)
val LightSurface = Color(0xFFEDF0F5)
val LightSurfaceHigh = Color(0xFFE4E9F0)
val LightSurfaceHighest = Color(0xFFD9E0EA)
val LightOutline = Color(0xFFCAD3DF)
val LightOutlineVariant = Color(0xFFE1E6EE)

val LightIceAccent = Color(0xFF266EA3)
val LightIceContainer = Color(0xFFDDECF8)
val LightIceOnContainer = Color(0xFF0E2B42)

val LightTextPrimary = Color(0xFF12161C)
val LightTextSecondary = Color(0xFF5A6575)

val LightErrorRed = Color(0xFFC93842)
val LightErrorContainer = Color(0xFFFCE8EA)
val LightOnErrorContainer = Color(0xFF6E161C)
val LightSuccess = Color(0xFF207A54)
val LightAmber = Color(0xFFA86F12)

// Refined compatibility aliases (updated to match the calm near-black + ice-blue palette;
// red reserved strictly for errors and STOP).
val DiabloVoid = DarkBackground
val DiabloNavyDark = DarkSurfaceLow
val DiabloNavy = DarkSurface
val DiabloNavyElevated = DarkSurfaceHigh
val DiabloNavyBorder = DarkOutlineVariant

val ElectricBlue = DarkIceAccent
val ElectricBlueSoft = DarkIceAccentSoft
val ElectricBlueDim = Color(0xFF3A6C94)
val ElectricBlueContainer = DarkIceContainer

val CrimsonRed = DarkErrorRed
val CrimsonRedDeep = Color(0xFFC13B43)
val CrimsonContainer = DarkErrorContainer

val IceWhite = DarkTextPrimary
val IceMuted = DarkTextSecondary
val IceDim = DarkTextMuted

val StatusEmerald = DarkSuccess
val StatusAmber = DarkAmber
val ErrorCoral = DarkErrorRed

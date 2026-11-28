package io.github.sacparker09.tapodoro.ui.theme

import androidx.compose.ui.graphics.Color

// Brand palette taken from the launcher icon: navy field, orange-red stopwatch accents,
// steel-grey bezel. These raw values are also used by SessionCover's plain Views.
val BrandNavy = Color(0xFF0E1A2B)
val BrandOrange = Color(0xFFF2552C)
val BrandOrangeLight = Color(0xFFFF7A4D)
val BrandSteel = Color(0xFF3B4658)

// Dark scheme — orange on navy
val DarkPrimary = BrandOrangeLight
val DarkOnPrimary = Color(0xFF2A0C02)
val DarkPrimaryContainer = Color(0xFF7A2410)
val DarkOnPrimaryContainer = Color(0xFFFFDBCF)
val DarkSecondary = Color(0xFFA9B6C9)
val DarkOnSecondary = Color(0xFF15202F)
val DarkSecondaryContainer = Color(0xFF2C3A4E)
val DarkOnSecondaryContainer = Color(0xFFD6E2F3)
val DarkBackground = BrandNavy
val DarkOnBackground = Color(0xFFE3E8F0)
val DarkSurface = BrandNavy
val DarkOnSurface = Color(0xFFE3E8F0)
val DarkSurfaceVariant = Color(0xFF2A3647)
val DarkOnSurfaceVariant = Color(0xFFB9C3D1)
val DarkOutline = Color(0xFF8792A3)
val DarkOutlineVariant = Color(0xFF2A3647)
// Cards and sheets; without these Material falls back to its purple-grey baseline
val DarkSurfaceContainerLowest = Color(0xFF09131F)
val DarkSurfaceContainerLow = Color(0xFF142235)
val DarkSurfaceContainer = Color(0xFF172638)
val DarkSurfaceContainerHigh = Color(0xFF1E2E42)
val DarkSurfaceContainerHighest = Color(0xFF26374C)
val DarkError = Color(0xFFFFB4AB)
val DarkOnError = Color(0xFF690005)
val DarkErrorContainer = Color(0xFF93000A)
val DarkOnErrorContainer = Color(0xFFFFDAD6)

// Light scheme — deep orange on cool white, navy text
// B23A0A rather than the brighter C2410C: 5.4:1 on cards instead of 4.7:1 (WCAG AA 4.5)
val LightPrimary = Color(0xFFB23A0A)
val LightOnPrimary = Color(0xFFFFFFFF)
val LightPrimaryContainer = Color(0xFFFFDBCF)
val LightOnPrimaryContainer = Color(0xFF3A0B00)
val LightSecondary = Color(0xFF4A5A70)
val LightOnSecondary = Color(0xFFFFFFFF)
val LightSecondaryContainer = Color(0xFFD6E2F3)
val LightOnSecondaryContainer = BrandNavy
val LightBackground = Color(0xFFF7F9FC)
val LightOnBackground = BrandNavy
val LightSurface = Color(0xFFF7F9FC)
val LightOnSurface = BrandNavy
val LightSurfaceVariant = Color(0xFFDEE4EC)
val LightOnSurfaceVariant = Color(0xFF424C5A)
val LightOutline = Color(0xFF727D8C)
val LightOutlineVariant = Color(0xFFC2CAD5)
val LightSurfaceContainerLowest = Color(0xFFFFFFFF)
val LightSurfaceContainerLow = Color(0xFFF1F4F8)
val LightSurfaceContainer = Color(0xFFEBEFF4)
val LightSurfaceContainerHigh = Color(0xFFE5E9EF)
val LightSurfaceContainerHighest = Color(0xFFDFE4EB)
val LightError = Color(0xFFBA1A1A)
val LightOnError = Color(0xFFFFFFFF)
val LightErrorContainer = Color(0xFFFFDAD6)
val LightOnErrorContainer = Color(0xFF410002)

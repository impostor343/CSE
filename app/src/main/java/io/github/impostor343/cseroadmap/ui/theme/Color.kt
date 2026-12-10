package io.github.impostor343.cseroadmap.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// Light Mode: Architectural Porcelain
val PorcelainBackground = Color(0xFFF6F6F4)
val PorcelainSurface = Color(0xFFFFFFFF)
val PorcelainSurfaceVariant = Color(0xFFEDEDEA)
val PorcelainContainerLowest = Color(0xFFFFFFFF)
val PorcelainContainerLow = Color(0xFFFBFBF9)
val PorcelainContainerDefault = Color(0xFFF6F6F4)
val PorcelainContainerHigh = Color(0xFFEDEDEA)
val PorcelainContainerHighest = Color(0xFFE7E7E3)
val PorcelainOutline = Color(0xFFE3E3DF)
val PorcelainInk = Color(0xFF101216)
val PorcelainMuted = Color(0xFF666B73)
val PorcelainError = Color(0xFFEF4444)

// Dark Mode: True Sleek Obsidian (OLED-friendly)
val ObsidianBackground = Color(0xFF090B0E)
val ObsidianSurface = Color(0xFF12151B)
val ObsidianSurfaceVariant = Color(0xFF1B1F28)
val ObsidianContainerLowest = Color(0xFF090B0E)
val ObsidianContainerLow = Color(0xFF0E1015)
val ObsidianContainerDefault = Color(0xFF12151B)
val ObsidianContainerHigh = Color(0xFF1B1F28)
val ObsidianContainerHighest = Color(0xFF222733)
val ObsidianOutline = Color(0xFF262B36)
val ObsidianIvory = Color(0xFFF5F6FA)
val ObsidianMuted = Color(0xFF939AA8)
val ObsidianError = Color(0xFFF87171)
val ObsidianOnError = Color(0xFF1F0909)

// Semantic Precision Accents (Charts, Dots, Badges, Status)
object PrecisionAccents {
    val Emerald = Color(0xFF10B981)
    val RoyalBlue = Color(0xFF3B82F6)
    val SkyBlue = Color(0xFF0EA5E9)
    val Teal = Color(0xFF14B8A6)
    val Violet = Color(0xFF8B5CF6)
    val Lavender = Color(0xFFA78BFA)
    val Coral = Color(0xFFF46B55)
    val WarmOrange = Color(0xFFF59E0B)
    val SoftPink = Color(0xFFEC4899)
    val Amber = Color(0xFFEAB308)
    val Danger = Color(0xFFEF4444)
    val NeutralGrey = Color(0xFF64748B)

    val palette: List<Color> = listOf(
        Emerald, RoyalBlue, SkyBlue, Teal, Violet, Coral, WarmOrange, SoftPink, Amber, Lavender
    )

    fun forIndex(index: Int, multiColor: Boolean, fallback: Color): Color {
        if (!multiColor) return fallback
        return palette[Math.floorMod(index, palette.size)]
    }
}

fun buildArchitecturalColorScheme(
    preset: AccentPreset,
    darkTheme: Boolean
): ColorScheme {
    return if (!darkTheme) {
        val p = preset.lightPrimary
        val s = preset.lightSecondary
        val t = preset.lightTertiary
        lightColorScheme(
            primary = p,
            onPrimary = Color.White,
            primaryContainer = p.copy(alpha = 0.09f),
            onPrimaryContainer = p,
            secondary = s,
            onSecondary = Color.White,
            secondaryContainer = s.copy(alpha = 0.10f),
            onSecondaryContainer = s,
            tertiary = t,
            onTertiary = Color.White,
            tertiaryContainer = t.copy(alpha = 0.11f),
            onTertiaryContainer = t,
            background = PorcelainBackground,
            onBackground = PorcelainInk,
            surface = PorcelainSurface,
            onSurface = PorcelainInk,
            surfaceVariant = PorcelainSurfaceVariant,
            onSurfaceVariant = PorcelainMuted,
            surfaceContainerLowest = PorcelainContainerLowest,
            surfaceContainerLow = PorcelainContainerLow,
            surfaceContainer = PorcelainContainerDefault,
            surfaceContainerHigh = PorcelainContainerHigh,
            surfaceContainerHighest = PorcelainContainerHighest,
            outline = PorcelainOutline,
            outlineVariant = PorcelainOutline.copy(alpha = 0.70f),
            error = PorcelainError,
            onError = Color.White,
            errorContainer = PorcelainError.copy(alpha = 0.10f),
            onErrorContainer = PorcelainError,
            scrim = Color.Black.copy(alpha = 0.38f)
        )
    } else {
        val p = preset.darkPrimary
        val s = preset.darkSecondary
        val t = preset.darkTertiary
        darkColorScheme(
            primary = p,
            onPrimary = ObsidianBackground,
            primaryContainer = p.copy(alpha = 0.16f),
            onPrimaryContainer = p,
            secondary = s,
            onSecondary = ObsidianBackground,
            secondaryContainer = s.copy(alpha = 0.16f),
            onSecondaryContainer = s,
            tertiary = t,
            onTertiary = ObsidianBackground,
            tertiaryContainer = t.copy(alpha = 0.16f),
            onTertiaryContainer = t,
            background = ObsidianBackground,
            onBackground = ObsidianIvory,
            surface = ObsidianSurface,
            onSurface = ObsidianIvory,
            surfaceVariant = ObsidianSurfaceVariant,
            onSurfaceVariant = ObsidianMuted,
            surfaceContainerLowest = ObsidianContainerLowest,
            surfaceContainerLow = ObsidianContainerLow,
            surfaceContainer = ObsidianContainerDefault,
            surfaceContainerHigh = ObsidianContainerHigh,
            surfaceContainerHighest = ObsidianContainerHighest,
            outline = ObsidianOutline,
            outlineVariant = ObsidianOutline.copy(alpha = 0.65f),
            error = ObsidianError,
            onError = ObsidianOnError,
            errorContainer = ObsidianError.copy(alpha = 0.16f),
            onErrorContainer = ObsidianError,
            scrim = Color.Black.copy(alpha = 0.65f)
        )
    }
}

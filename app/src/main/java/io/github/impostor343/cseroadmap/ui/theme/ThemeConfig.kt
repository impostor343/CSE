package io.github.impostor343.cseroadmap.ui.theme

import androidx.compose.ui.graphics.Color

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class AccentPreset(
    val id: String,
    val label: String,
    val subtitle: String,
    val lightPrimary: Color,
    val lightSecondary: Color,
    val lightTertiary: Color,
    val darkPrimary: Color,
    val darkSecondary: Color,
    val darkTertiary: Color
) {
    EUCALYPTUS(
        id = "eucalyptus",
        label = "Eucalyptus",
        subtitle = "Obsidian & Mint",
        lightPrimary = Color(0xFF111815),
        lightSecondary = Color(0xFF0F766E),
        lightTertiary = Color(0xFFE07A5F),
        darkPrimary = Color(0xFF4ADE80),
        darkSecondary = Color(0xFF38BDF8),
        darkTertiary = Color(0xFFFB923C)
    ),
    ROYAL_BLUE(
        id = "royal_blue",
        label = "Royal Blue",
        subtitle = "Cobalt & Teal",
        lightPrimary = Color(0xFF2563EB),
        lightSecondary = Color(0xFF0D9488),
        lightTertiary = Color(0xFF7C3AED),
        darkPrimary = Color(0xFF60A5FA),
        darkSecondary = Color(0xFF2DD4BF),
        darkTertiary = Color(0xFFA78BFA)
    ),
    SKY_TEAL(
        id = "sky_teal",
        label = "Sky Teal",
        subtitle = "Azure & Rose",
        lightPrimary = Color(0xFF0284C7),
        lightSecondary = Color(0xFF0D9488),
        lightTertiary = Color(0xFFF43F5E),
        darkPrimary = Color(0xFF38BDF8),
        darkSecondary = Color(0xFF2DD4BF),
        darkTertiary = Color(0xFFFB7185)
    ),
    SOFT_LAVENDER(
        id = "soft_lavender",
        label = "Soft Lavender",
        subtitle = "Violet & Sky",
        lightPrimary = Color(0xFF6D28D9),
        lightSecondary = Color(0xFF0EA5E9),
        lightTertiary = Color(0xFFEC4899),
        darkPrimary = Color(0xFFA78BFA),
        darkSecondary = Color(0xFF38BDF8),
        darkTertiary = Color(0xFFF472B6)
    ),
    WARM_TERRACOTTA(
        id = "warm_terracotta",
        label = "Warm Terracotta",
        subtitle = "Clay & Sage",
        lightPrimary = Color(0xFFC2410C),
        lightSecondary = Color(0xFF0F766E),
        lightTertiary = Color(0xFFD97706),
        darkPrimary = Color(0xFFFB923C),
        darkSecondary = Color(0xFF34D399),
        darkTertiary = Color(0xFFFBBF24)
    ),
    CORAL_ROSE(
        id = "coral_rose",
        label = "Coral Rose",
        subtitle = "Crimson & Blue",
        lightPrimary = Color(0xFFE11D48),
        lightSecondary = Color(0xFF2563EB),
        lightTertiary = Color(0xFFD97706),
        darkPrimary = Color(0xFFFB7185),
        darkSecondary = Color(0xFF60A5FA),
        darkTertiary = Color(0xFFFBBF24)
    ),
    COBALT_AMBER(
        id = "cobalt_amber",
        label = "Cobalt Amber",
        subtitle = "Indigo & Gold",
        lightPrimary = Color(0xFF1D4ED8),
        lightSecondary = Color(0xFFD97706),
        lightTertiary = Color(0xFF0D9488),
        darkPrimary = Color(0xFF60A5FA),
        darkSecondary = Color(0xFFFBBF24),
        darkTertiary = Color(0xFF2DD4BF)
    ),
    PLUM_GOLD(
        id = "plum_gold",
        label = "Plum Gold",
        subtitle = "Orchid & Ochre",
        lightPrimary = Color(0xFF7E22CE),
        lightSecondary = Color(0xFFCA8A04),
        lightTertiary = Color(0xFF0D9488),
        darkPrimary = Color(0xFFC084FC),
        darkSecondary = Color(0xFFFACC15),
        darkTertiary = Color(0xFF2DD4BF)
    );

    companion object {
        fun fromId(id: String?): AccentPreset = entries.firstOrNull { it.id == id } ?: EUCALYPTUS
    }
}

enum class FontPreset(
    val id: String,
    val label: String,
    val note: String
) {
    ARCHITECTURAL("architectural", "Architectural", "Space Grotesk + Plus Jakarta Sans"),
    EDITORIAL_SERIF("editorial_serif", "Editorial Serif", "Playfair Display + Plus Jakarta Sans"),
    CASUAL_ROUNDED("casual_rounded", "Casual Rounded", "Nunito soft geometric"),
    MONOSPACE("monospace", "Monospace", "JetBrains Mono developer"),
    HANDWRITTEN("handwritten", "Handwritten", "Caveat + Plus Jakarta Sans"),
    CONDENSED("condensed", "Condensed", "Oswald + Plus Jakarta Sans");

    companion object {
        fun fromId(id: String?): FontPreset = entries.firstOrNull { it.id == id } ?: ARCHITECTURAL
    }
}

enum class FontScalePreset(val id: String, val label: String, val multiplier: Float) {
    COMPACT("compact", "Small", 0.92f),
    STANDARD("standard", "Standard", 1.0f),
    COMFORTABLE("comfortable", "Large", 1.08f),
    EXTRA_LARGE("xl", "XL", 1.16f);

    companion object {
        fun fromId(id: String?): FontScalePreset = entries.firstOrNull { it.id == id } ?: STANDARD
    }
}

data class AppearanceSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accentPreset: AccentPreset = AccentPreset.EUCALYPTUS,
    val fontPreset: FontPreset = FontPreset.ARCHITECTURAL,
    val fontScale: FontScalePreset = FontScalePreset.STANDARD,
    val multiColorAccents: Boolean = true,
    val compactDensity: Boolean = false,
    val reducedMotion: Boolean = false
)

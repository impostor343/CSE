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
    val darkTertiary: Color,
    val isBlended: Boolean = false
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
    ),
    FOREST_SAGE(
        id = "forest_sage",
        label = "Forest Sage",
        subtitle = "Pine & Olive",
        lightPrimary = Color(0xFF15803D),
        lightSecondary = Color(0xFF0D9488),
        lightTertiary = Color(0xFFB45309),
        darkPrimary = Color(0xFF4ADE80),
        darkSecondary = Color(0xFF2DD4BF),
        darkTertiary = Color(0xFFFBBF24)
    ),
    NORDIC_SLATE(
        id = "nordic_slate",
        label = "Nordic Slate",
        subtitle = "Steel & Cyan",
        lightPrimary = Color(0xFF334155),
        lightSecondary = Color(0xFF0284C7),
        lightTertiary = Color(0xFF0F766E),
        darkPrimary = Color(0xFF94A3B8),
        darkSecondary = Color(0xFF38BDF8),
        darkTertiary = Color(0xFF2DD4BF)
    ),
    MIDNIGHT_INDIGO(
        id = "midnight_indigo",
        label = "Midnight Indigo",
        subtitle = "Indigo & Mint Blend",
        lightPrimary = Color(0xFF4338CA),
        lightSecondary = Color(0xFF059669),
        lightTertiary = Color(0xFF0284C7),
        darkPrimary = Color(0xFF818CF8),
        darkSecondary = Color(0xFF34D399),
        darkTertiary = Color(0xFF38BDF8),
        isBlended = true
    ),
    OCEAN_AURORA(
        id = "ocean_aurora",
        label = "Ocean Aurora",
        subtitle = "Teal & Violet Blend",
        lightPrimary = Color(0xFF0F766E),
        lightSecondary = Color(0xFF7C3AED),
        lightTertiary = Color(0xFF0284C7),
        darkPrimary = Color(0xFF2DD4BF),
        darkSecondary = Color(0xFFA78BFA),
        darkTertiary = Color(0xFF38BDF8),
        isBlended = true
    ),
    SUNSET_COPPER(
        id = "sunset_copper",
        label = "Sunset Copper",
        subtitle = "Amber & Berry Blend",
        lightPrimary = Color(0xFFB45309),
        lightSecondary = Color(0xFFBE185D),
        lightTertiary = Color(0xFF0F766E),
        darkPrimary = Color(0xFFFBBF24),
        darkSecondary = Color(0xFFF472B6),
        darkTertiary = Color(0xFF2DD4BF),
        isBlended = true
    ),
    DUSK_BERRY(
        id = "dusk_berry",
        label = "Dusk Berry",
        subtitle = "Magenta & Indigo Blend",
        lightPrimary = Color(0xFF9D174D),
        lightSecondary = Color(0xFF4F46E5),
        lightTertiary = Color(0xFF0D9488),
        darkPrimary = Color(0xFFF472B6),
        darkSecondary = Color(0xFF818CF8),
        darkTertiary = Color(0xFF2DD4BF),
        isBlended = true
    );

    companion object {
        fun fromId(id: String?): AccentPreset = entries.firstOrNull { it.id == id } ?: EUCALYPTUS
    }
}

/**
 * Curated per-module colour swatches with readable light and dark mode ink pairs.
 */
enum class ModuleColorSwatch(
    val id: String,
    val label: String,
    val lightColor: Color,
    val darkColor: Color
) {
    ROYAL_BLUE("royal_blue", "Cobalt", Color(0xFF2563EB), Color(0xFF60A5FA)),
    EMERALD("emerald", "Emerald", Color(0xFF059669), Color(0xFF34D399)),
    TEAL("teal", "Teal", Color(0xFF0F766E), Color(0xFF2DD4BF)),
    SKY("sky", "Sky", Color(0xFF0284C7), Color(0xFF38BDF8)),
    INDIGO("indigo", "Indigo", Color(0xFF4338CA), Color(0xFF818CF8)),
    VIOLET("violet", "Violet", Color(0xFF7C3AED), Color(0xFFA78BFA)),
    PLUM("plum", "Plum", Color(0xFF9333EA), Color(0xFFC084FC)),
    ROSE("rose", "Rose", Color(0xFFE11D48), Color(0xFFFB7185)),
    BERRY("berry", "Berry", Color(0xFFBE185D), Color(0xFFF472B6)),
    CORAL("coral", "Coral", Color(0xFFDC4C3E), Color(0xFFF87171)),
    TERRACOTTA("terracotta", "Terracotta", Color(0xFFC2410C), Color(0xFFFB923C)),
    AMBER("amber", "Amber", Color(0xFFB45309), Color(0xFFFBBF24)),
    OLIVE("olive", "Olive", Color(0xFF4D7C0F), Color(0xFFA3E635)),
    FOREST("forest", "Forest", Color(0xFF15803D), Color(0xFF4ADE80)),
    CYAN("cyan", "Cyan", Color(0xFF0E7490), Color(0xFF22D3EE)),
    SLATE("slate", "Slate", Color(0xFF475569), Color(0xFF94A3B8));

    fun resolve(darkTheme: Boolean): Color = if (darkTheme) darkColor else lightColor

    companion object {
        fun fromId(id: String?): ModuleColorSwatch? =
            if (id.isNullOrBlank()) null else entries.firstOrNull { it.id == id }
    }
}

enum class FontPreset(
    val id: String,
    val label: String,
    val note: String
) {
    ARCHITECTURAL("architectural", "Architectural", "Space Grotesk + Plus Jakarta Sans"),
    INTER_CLEAN("inter_clean", "Inter Clean", "Inter crisp Swiss neutral UI"),
    IBM_PLEX("ibm_plex", "IBM Plex", "IBM Plex Sans technical clarity"),
    DM_GEOMETRIC("dm_geometric", "DM Geometric", "DM Sans modern balanced sans"),
    LORA_READER("lora_reader", "Lora Reader", "Lora warm book serif + Inter"),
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
    val blendedAccents: Boolean = true,
    val compactDensity: Boolean = false,
    val reducedMotion: Boolean = false
)

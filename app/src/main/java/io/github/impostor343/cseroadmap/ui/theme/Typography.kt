package io.github.impostor343.cseroadmap.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.impostor343.cseroadmap.R

object BytewiseFontFamilies {
    val SpaceGrotesk = FontFamily(
        Font(R.font.space_grotesk, FontWeight.Normal),
        Font(R.font.space_grotesk, FontWeight.Medium),
        Font(R.font.space_grotesk, FontWeight.SemiBold),
        Font(R.font.space_grotesk, FontWeight.Bold)
    )
    val PlusJakartaSans = FontFamily(
        Font(R.font.plus_jakarta_sans, FontWeight.Normal),
        Font(R.font.plus_jakarta_sans, FontWeight.Medium),
        Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
        Font(R.font.plus_jakarta_sans, FontWeight.Bold)
    )
    val Inter = FontFamily(
        Font(R.font.inter, FontWeight.Normal),
        Font(R.font.inter, FontWeight.Medium),
        Font(R.font.inter, FontWeight.SemiBold),
        Font(R.font.inter, FontWeight.Bold)
    )
    val IbmPlexSans = FontFamily(
        Font(R.font.ibm_plex_sans, FontWeight.Normal),
        Font(R.font.ibm_plex_sans, FontWeight.Medium),
        Font(R.font.ibm_plex_sans, FontWeight.SemiBold),
        Font(R.font.ibm_plex_sans, FontWeight.Bold)
    )
    val DmSans = FontFamily(
        Font(R.font.dm_sans, FontWeight.Normal),
        Font(R.font.dm_sans, FontWeight.Medium),
        Font(R.font.dm_sans, FontWeight.SemiBold),
        Font(R.font.dm_sans, FontWeight.Bold)
    )
    val Lora = FontFamily(
        Font(R.font.lora, FontWeight.Normal),
        Font(R.font.lora, FontWeight.Medium),
        Font(R.font.lora, FontWeight.SemiBold),
        Font(R.font.lora, FontWeight.Bold)
    )
    val JetBrainsMono = FontFamily(
        Font(R.font.jetbrains_mono, FontWeight.Normal),
        Font(R.font.jetbrains_mono, FontWeight.Medium),
        Font(R.font.jetbrains_mono, FontWeight.SemiBold),
        Font(R.font.jetbrains_mono, FontWeight.Bold)
    )
    val PlayfairDisplay = FontFamily(
        Font(R.font.playfair_display, FontWeight.Normal),
        Font(R.font.playfair_display, FontWeight.Medium),
        Font(R.font.playfair_display, FontWeight.SemiBold),
        Font(R.font.playfair_display, FontWeight.Bold)
    )
    val Nunito = FontFamily(
        Font(R.font.nunito, FontWeight.Normal),
        Font(R.font.nunito, FontWeight.Medium),
        Font(R.font.nunito, FontWeight.SemiBold),
        Font(R.font.nunito, FontWeight.Bold)
    )
    val Caveat = FontFamily(
        Font(R.font.caveat, FontWeight.Normal),
        Font(R.font.caveat, FontWeight.Medium),
        Font(R.font.caveat, FontWeight.SemiBold),
        Font(R.font.caveat, FontWeight.Bold)
    )
    val Oswald = FontFamily(
        Font(R.font.oswald, FontWeight.Normal),
        Font(R.font.oswald, FontWeight.Medium),
        Font(R.font.oswald, FontWeight.SemiBold),
        Font(R.font.oswald, FontWeight.Bold)
    )

    fun displayFor(preset: FontPreset): FontFamily = when (preset) {
        FontPreset.ARCHITECTURAL -> SpaceGrotesk
        FontPreset.INTER_CLEAN -> Inter
        FontPreset.IBM_PLEX -> IbmPlexSans
        FontPreset.DM_GEOMETRIC -> DmSans
        FontPreset.LORA_READER -> Lora
        FontPreset.EDITORIAL_SERIF -> PlayfairDisplay
        FontPreset.CASUAL_ROUNDED -> Nunito
        FontPreset.MONOSPACE -> JetBrainsMono
        FontPreset.HANDWRITTEN -> Caveat
        FontPreset.CONDENSED -> Oswald
    }

    fun bodyFor(preset: FontPreset): FontFamily = when (preset) {
        FontPreset.ARCHITECTURAL -> PlusJakartaSans
        FontPreset.INTER_CLEAN -> Inter
        FontPreset.IBM_PLEX -> IbmPlexSans
        FontPreset.DM_GEOMETRIC -> DmSans
        FontPreset.LORA_READER -> Inter
        FontPreset.EDITORIAL_SERIF -> PlusJakartaSans
        FontPreset.CASUAL_ROUNDED -> Nunito
        FontPreset.MONOSPACE -> JetBrainsMono
        FontPreset.HANDWRITTEN -> PlusJakartaSans
        FontPreset.CONDENSED -> PlusJakartaSans
    }
}

fun buildArchitecturalTypography(
    preset: FontPreset,
    scale: Float = 1f
): Typography {
    val display = BytewiseFontFamilies.displayFor(preset)
    val body = BytewiseFontFamilies.bodyFor(preset)
    val isHandwritten = preset == FontPreset.HANDWRITTEN
    val displayBoost = if (isHandwritten) 1.12f else 1.0f

    fun ds(value: Float) = (value * scale * displayBoost).sp
    fun bs(value: Float) = (value * scale).sp

    return Typography(
        displaySmall = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.Bold,
            fontSize = ds(32f),
            lineHeight = ds(36f),
            letterSpacing = (-0.9f).sp
        ),
        headlineMedium = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.Bold,
            fontSize = ds(24f),
            lineHeight = ds(29f),
            letterSpacing = (-0.5f).sp
        ),
        headlineSmall = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.SemiBold,
            fontSize = ds(20f),
            lineHeight = ds(25f),
            letterSpacing = (-0.3f).sp
        ),
        titleLarge = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.SemiBold,
            fontSize = ds(18f),
            lineHeight = ds(23f),
            letterSpacing = (-0.2f).sp
        ),
        titleMedium = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.SemiBold,
            fontSize = ds(15f),
            lineHeight = ds(20f),
            letterSpacing = (-0.1f).sp
        ),
        titleSmall = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.SemiBold,
            fontSize = bs(13.5f),
            lineHeight = bs(18.5f)
        ),
        bodyLarge = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Normal,
            fontSize = bs(15f),
            lineHeight = bs(22f)
        ),
        bodyMedium = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Normal,
            fontSize = bs(13.5f),
            lineHeight = bs(19.5f)
        ),
        bodySmall = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Normal,
            fontSize = bs(12f),
            lineHeight = bs(17f)
        ),
        labelLarge = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.SemiBold,
            fontSize = bs(13f),
            lineHeight = bs(17f),
            letterSpacing = 0.1f.sp
        ),
        labelMedium = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Medium,
            fontSize = bs(11.5f),
            lineHeight = bs(15f),
            letterSpacing = 0.2f.sp
        ),
        labelSmall = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Medium,
            fontSize = bs(10.5f),
            lineHeight = bs(14f),
            letterSpacing = 0.25f.sp
        )
    )
}

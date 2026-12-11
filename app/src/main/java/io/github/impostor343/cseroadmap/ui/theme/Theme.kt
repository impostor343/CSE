package io.github.impostor343.cseroadmap.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

val LocalReducedMotion = compositionLocalOf { false }
val LocalMultiColorAccents = compositionLocalOf { true }
val LocalBlendedAccents = compositionLocalOf { true }
val LocalAccentPreset = compositionLocalOf { AccentPreset.EUCALYPTUS }
val LocalModuleCustomColors = compositionLocalOf<Map<String, String>> { emptyMap() }
val LocalMonoFontFamily = compositionLocalOf<FontFamily> { BytewiseFontFamilies.JetBrainsMono }
val LocalCardGap = compositionLocalOf<Dp> { 14.dp }

val ArchitecturalShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

object Spacing {
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 16.dp
    val lg: Dp = 24.dp
    val xl: Dp = 32.dp
    val screenH: Dp = 16.dp
    val listV: Dp = 12.dp
}

@Composable
fun BytewiseTheme(
    settings: AppearanceSettings,
    moduleColors: Map<String, String> = emptyMap(),
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (settings.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = remember(settings.accentPreset, darkTheme) {
        buildArchitecturalColorScheme(settings.accentPreset, darkTheme)
    }

    val typography = remember(settings.fontPreset, settings.fontScale) {
        buildArchitecturalTypography(settings.fontPreset, settings.fontScale.multiplier)
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    val cardGap = if (settings.compactDensity) 10.dp else 14.dp

    CompositionLocalProvider(
        LocalReducedMotion provides settings.reducedMotion,
        LocalMultiColorAccents provides settings.multiColorAccents,
        LocalBlendedAccents provides settings.blendedAccents,
        LocalAccentPreset provides settings.accentPreset,
        LocalModuleCustomColors provides moduleColors,
        LocalMonoFontFamily provides BytewiseFontFamilies.JetBrainsMono,
        LocalCardGap provides cardGap
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = ArchitecturalShapes,
            content = content
        )
    }
}

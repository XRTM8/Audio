package com.otium.audio.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFFFFFFF),
    onPrimary = Color(0xFF000000),
    secondary = Color(0xFFFFFFFF),
    onSecondary = Color(0xFF000000),
    primaryContainer = StudioSurface,
    onPrimaryContainer = PureWhite,
    surface = StudioBackground,
    onSurface = PureWhite,
    surfaceVariant = StudioSurface,
    onSurfaceVariant = MutedWhite,
    background = AmoledBlack,
    onBackground = PureWhite,
    outline = StudioBorder,
    outlineVariant = StudioBorderSubtle,
    surfaceTint = Color.Transparent,
    error = Color(0xFFFF453A),
    onError = Color.White
)

private val LightColorScheme = lightColorScheme(
    primary = BurgundyDeep,
    onPrimary = AmoledWhite,
    secondary = BurgundyWarm,
    onSecondary = AmoledWhite,
    primaryContainer = WhiteSurface,
    onPrimaryContainer = DarkText,
    surface = AmoledWhite,
    onSurface = DarkText,
    surfaceVariant = WhiteSurfaceElevated,
    onSurfaceVariant = DarkTextMuted,
    background = AmoledWhite,
    onBackground = DarkText,
    outline = WhiteBorder,
    outlineVariant = WhiteBorderSubtle,
    surfaceTint = Color.Transparent,
    error = ErrorRed,
    onError = Color.White
)

@Composable
fun OtiumAudioTheme(
    darkTheme: Boolean = true,
    themePreset: OtiumThemePreset = OtiumThemePreset.OLED_STUDIO,
    adaptiveAccent: Color? = null,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val effectiveDark = themePreset.forcesDark ?: darkTheme

    val dynamicScheme: ColorScheme? = if (
        themePreset == OtiumThemePreset.MATERIAL_YOU &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    ) {
        if (effectiveDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else null

    val presetColors = when (themePreset) {
        OtiumThemePreset.OLED_STUDIO -> if (effectiveDark) DarkOtiumColors else LightOtiumColors
        OtiumThemePreset.MIDNIGHT_SAPPHIRE -> MidnightSapphireColors
        OtiumThemePreset.CRIMSON_VELVET -> CrimsonVelvetColors
        OtiumThemePreset.EMERALD_FOREST -> EmeraldForestColors
        OtiumThemePreset.AMBER_CAMPFIRE -> AmberCampfireColors
        OtiumThemePreset.ROSE_QUARTZ -> RoseQuartzColors
        OtiumThemePreset.MATERIAL_YOU -> {
            if (dynamicScheme != null) {
                val base = if (effectiveDark) DarkOtiumColors else LightOtiumColors
                base.copy(
                    surface = dynamicScheme.background,
                    surfaceVariant = dynamicScheme.surfaceVariant,
                    surfaceContainer = dynamicScheme.surfaceContainer,
                    surfaceElevated = dynamicScheme.surfaceContainerHigh,
                    sheetBackground = dynamicScheme.surface,
                    sheetCard = dynamicScheme.surfaceContainerLow,
                    sheetCardBorder = dynamicScheme.outlineVariant,
                    cardBorder = dynamicScheme.outlineVariant,
                    textPrimary = dynamicScheme.onBackground,
                    textSecondary = dynamicScheme.onSurfaceVariant,
                    accentTitaniumWhite = dynamicScheme.primary,
                    accentCyan = dynamicScheme.secondary,
                    accentGold = dynamicScheme.primary,
                    glassSheen = dynamicScheme.primary.copy(alpha = 0.14f)
                )
            } else {
                if (effectiveDark) MidnightSapphireColors else RoseQuartzColors
            }
        }
    }

    val effectiveAccent = if (adaptiveAccent != null && adaptiveAccent != Color.White && adaptiveAccent != Color.Black) {
        adaptiveAccent
    } else null

    val colors = if (effectiveAccent != null) {
        presetColors.copy(
            accentGold = effectiveAccent,
            accentCyan = effectiveAccent
        )
    } else {
        presetColors
    }

    val baseScheme = dynamicScheme ?: if (effectiveDark) {
        DarkColorScheme.copy(
            primary = presetColors.accentTitaniumWhite,
            onPrimary = if (presetColors.accentTitaniumWhite.luminance() > 0.45f) Color.Black else Color.White,
            secondary = presetColors.accentGold,
            background = presetColors.surface,
            onBackground = presetColors.textPrimary,
            surface = presetColors.surfaceContainer,
            onSurface = presetColors.textPrimary,
            surfaceVariant = presetColors.surfaceVariant,
            onSurfaceVariant = presetColors.textSecondary,
            outline = presetColors.cardBorder
        )
    } else {
        LightColorScheme.copy(
            primary = presetColors.accentTitaniumWhite,
            onPrimary = if (presetColors.accentTitaniumWhite.luminance() > 0.45f) Color.Black else Color.White,
            secondary = presetColors.accentGold,
            background = presetColors.surface,
            onBackground = presetColors.textPrimary,
            surface = presetColors.surfaceContainer,
            onSurface = presetColors.textPrimary,
            surfaceVariant = presetColors.surfaceVariant,
            onSurfaceVariant = presetColors.textSecondary,
            outline = presetColors.cardBorder
        )
    }

    val colorScheme = if (effectiveAccent != null) {
        baseScheme.copy(
            primary = effectiveAccent,
            onPrimary = if (effectiveAccent.luminance() > 0.45f) Color.Black else Color.White,
            secondary = effectiveAccent
        )
    } else {
        baseScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !effectiveDark
                isAppearanceLightNavigationBars = !effectiveDark
            }
        }
    }

    CompositionLocalProvider(
        LocalOtiumColors provides colors
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}

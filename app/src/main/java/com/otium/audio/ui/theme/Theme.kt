package com.otium.audio.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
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
    adaptiveAccent: Color? = null,
    content: @Composable () -> Unit
) {
    val baseColors = if (darkTheme) DarkOtiumColors else LightOtiumColors
    val colors = if (adaptiveAccent != null && adaptiveAccent != Color.White && adaptiveAccent != Color.Black) {
        baseColors.copy(
            accentGold = adaptiveAccent,
            accentCyan = adaptiveAccent
        )
    } else {
        baseColors
    }
    val baseScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val colorScheme = if (adaptiveAccent != null && adaptiveAccent != Color.White && adaptiveAccent != Color.Black) {
        baseScheme.copy(primary = adaptiveAccent, secondary = adaptiveAccent)
    } else {
        baseScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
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

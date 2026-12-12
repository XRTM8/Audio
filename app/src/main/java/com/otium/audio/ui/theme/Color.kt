package com.otium.audio.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Otium Audio — ZOETX-Inspired Pure OLED Monochrome Visual Identity
// 1. Dark Theme: Pure OLED Black (#000000) with crisp surfaces (#0A0A0A / #161616) and #222222 hairline borders.
// 2. Light Theme: Pure AMOLED White (#FFFFFF) with crisp obsidian ink (#0F1014).

// ==========================================
// DESIGN TOKENS
// ==========================================
val AmoledBlack = Color(0xFF000000)
val StudioBackground = Color(0xFF0A0A0A)
val StudioSurface = Color(0xFF161616)
val StudioSurfaceElevated = Color(0xFF1C1C1E)
val StudioSurfaceActive = Color(0xFF242426)

val AmoledWhite = Color(0xFFFFFFFF)
val WhiteSurface = Color(0xFFF6F7F9)
val WhiteSurfaceElevated = Color(0xFFECEEF2)
val WhiteSurfaceActive = Color(0xFFDFE2E8)

val PureWhite = Color(0xFFF5F5F5)
val MutedWhite = Color(0xFF8E8E93)
val SubtleGray = Color(0xFF636366)

val DarkText = Color(0xFF0F1014)
val DarkTextMuted = Color(0xFF5A606E)
val DarkTextSubtle = Color(0xFF8B92A0)

val BurgundyAccent = Color(0xFFFFFFFF)
val BurgundyDeep = Color(0xFF0F1014)
val BurgundyWarm = Color(0xFFE0E0E0)
val BurgundyCrimson = Color(0xFFFFFFFF)
val BurgundyMuted = Color(0x1FFFFFFF)
val BurgundyBorderActive = Color(0x4DFFFFFF)

val StudioBorder = Color(0xFF222222)
val StudioBorderSubtle = Color(0xFF2C2C2E)
val WhiteBorder = Color(0x1F000000)
val WhiteBorderSubtle = Color(0x14000000)

@Immutable
data class OtiumThemeColors(
    val surface: Color,
    val surfaceVariant: Color,
    val surfaceContainer: Color,
    val surfaceElevated: Color,
    val sheetBackground: Color,
    val sheetCard: Color,
    val sheetCardBorder: Color,
    val sheetScrim: Color,
    val cardBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accentTitaniumWhite: Color,
    val accentTitaniumLight: Color,
    val accentTitaniumMuted: Color,
    val accentTitaniumDim: Color,
    val accentCyan: Color,
    val accentGold: Color,
    val searchHighlightAmber: Color,
    val glassSheen: Color,
    val glassScrim: Color,
    val isDark: Boolean
)

// ── Dark Mode: Pure AMOLED Black & Velvet Burgundy Luxury ───────────────────
val DarkOtiumColors = OtiumThemeColors(
    surface = AmoledBlack,                    // Pure OLED Black (#000000)
    surfaceVariant = StudioSurface,           // Card & panel surface (#161616)
    surfaceContainer = StudioBackground,      // Container surface (#0A0A0A)
    surfaceElevated = StudioSurfaceElevated,  // Elevated interactive fill (#1C1C1E)
    sheetBackground = StudioBackground,       // Deep OLED sheet background (#0A0A0A)
    sheetCard = StudioSurface,                // Elevated grouped cards inside sheets (#161616)
    sheetCardBorder = StudioBorder,           // Crisp 1dp border (#222222)
    sheetScrim = Color(0xD9000000),           // 85% pure black scrim
    cardBorder = StudioBorder,                // Crisp 1dp border (#222222)
    textPrimary = PureWhite,                  // Primary text (#F5F5F5)
    textSecondary = MutedWhite,               // Secondary labels (#8E8E93)
    textTertiary = SubtleGray,                // Tertiary & hints (#636366)
    accentTitaniumWhite = Color(0xFFFFFFFF),  // Pure white primary accent
    accentTitaniumLight = Color(0xFFE0E0E0),
    accentTitaniumMuted = Color(0x26FFFFFF),
    accentTitaniumDim = SubtleGray,
    accentCyan = Color(0xFFE0E0E0),
    accentGold = Color(0xFFFFFFFF),
    searchHighlightAmber = Color(0xFFFFB800),
    glassSheen = Color(0x0DFFFFFF),
    glassScrim = Color(0xD9000000),
    isDark = true
)

// ── Light Mode: Pure AMOLED White & Deep Royal Burgundy ─────────────────────
val LightOtiumColors = OtiumThemeColors(
    surface = AmoledWhite,                    // Pure AMOLED White (#FFFFFF)
    surfaceVariant = WhiteSurfaceElevated,    // Elevated slate surface (#ECEEF2)
    surfaceContainer = WhiteSurface,          // Crisp porcelain container (#F6F7F9)
    surfaceElevated = AmoledWhite,            // Pure white elevated cards & sheets
    sheetBackground = WhiteSurface,           // Clean studio white sheet backdrop
    sheetCard = AmoledWhite,                  // Solid luminous white cards in sheets
    sheetCardBorder = WhiteBorderSubtle,      // Hairline dark border (8%)
    sheetScrim = Color(0x45000000),           // Gentle studio background scrim
    cardBorder = WhiteBorder,                 // Hairline dark border (12%)
    textPrimary = DarkText,                   // Deep obsidian ink (#0F1014)
    textSecondary = DarkTextMuted,            // Secondary dark labels (#5A606E)
    textTertiary = DarkTextSubtle,            // Tertiary hints (#8B92A0)
    accentTitaniumWhite = DarkText,           // High-contrast ink on white
    accentTitaniumLight = Color(0xFF22252E),
    accentTitaniumMuted = Color(0x18000000),
    accentTitaniumDim = DarkTextMuted,
    accentCyan = BurgundyWarm,                // Warm Burgundy (#8B1538)
    accentGold = BurgundyDeep,                // Deep Royal Burgundy (#72142B)
    searchHighlightAmber = Color(0xFFB45309), // Rich high-contrast amber for light background
    glassSheen = Color(0x08000000),
    glassScrim = Color(0x45000000),
    isDark = false
)

val LocalOtiumColors = staticCompositionLocalOf { DarkOtiumColors }

// Dynamic Theme Color Accessors for Composable Tree
val DarkSurface: Color
    @Composable
    get() = LocalOtiumColors.current.surface

val DarkSurfaceVariant: Color
    @Composable
    get() = LocalOtiumColors.current.surfaceVariant

val DarkSurfaceContainer: Color
    @Composable
    get() = LocalOtiumColors.current.surfaceContainer

val DarkSurfaceElevated: Color
    @Composable
    get() = LocalOtiumColors.current.surfaceElevated

val DarkSheetBackground: Color
    @Composable
    get() = LocalOtiumColors.current.sheetBackground

val DarkSheetCard: Color
    @Composable
    get() = LocalOtiumColors.current.sheetCard

val DarkSheetCardBorder: Color
    @Composable
    get() = LocalOtiumColors.current.sheetCardBorder

val DarkSheetScrim: Color
    @Composable
    get() = LocalOtiumColors.current.sheetScrim

val DarkCardBorder: Color
    @Composable
    get() = LocalOtiumColors.current.cardBorder

val GlassSheen: Color
    @Composable
    get() = LocalOtiumColors.current.glassSheen

val GlassScrim: Color
    @Composable
    get() = LocalOtiumColors.current.glassScrim

val AccentTitaniumWhite: Color
    @Composable
    get() = LocalOtiumColors.current.accentTitaniumWhite

val AccentTitaniumLight: Color
    @Composable
    get() = LocalOtiumColors.current.accentTitaniumLight

val AccentTitaniumMuted: Color
    @Composable
    get() = LocalOtiumColors.current.accentTitaniumMuted

val AccentTitaniumDim: Color
    @Composable
    get() = LocalOtiumColors.current.accentTitaniumDim

val AccentGold: Color
    @Composable
    get() = LocalOtiumColors.current.accentGold

val AccentGoldLight: Color
    @Composable
    get() = LocalOtiumColors.current.accentTitaniumLight

val AccentGoldMuted: Color
    @Composable
    get() = LocalOtiumColors.current.accentTitaniumMuted

val AccentGoldDim: Color
    @Composable
    get() = LocalOtiumColors.current.accentTitaniumDim

val AccentPowerRed: Color
    @Composable
    get() = LocalOtiumColors.current.accentTitaniumWhite

val AccentCrimson: Color
    @Composable
    get() = LocalOtiumColors.current.accentTitaniumWhite

val AccentCyan: Color
    @Composable
    get() = LocalOtiumColors.current.accentCyan

val AccentCyanGlow: Color
    @Composable
    get() = if (LocalOtiumColors.current.isDark) Color(0x26FFFFFF) else Color(0x180F62FE)

val TextPrimary: Color
    @Composable
    get() = LocalOtiumColors.current.textPrimary

val TextSecondary: Color
    @Composable
    get() = LocalOtiumColors.current.textSecondary

val TextTertiary: Color
    @Composable
    get() = LocalOtiumColors.current.textTertiary

val SearchHighlightAmber: Color
    @Composable
    get() = LocalOtiumColors.current.searchHighlightAmber

val ErrorRed: Color = Color(0xFFFF453A)
val SuccessGreen: Color = Color(0xFF30D158)

val AmbientBackdrop: Brush
    @Composable
    get() = Brush.verticalGradient(
        0.0f to LocalOtiumColors.current.surface,
        1.0f to LocalOtiumColors.current.surface
    )

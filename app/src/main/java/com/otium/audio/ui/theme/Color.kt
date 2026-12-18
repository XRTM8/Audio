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

enum class OtiumThemePreset(
    val previewSurface: Color,
    val previewAccent: Color,
    val forcesDark: Boolean? = true
) {
    OLED_STUDIO(Color(0xFF000000), Color(0xFFFFFFFF), forcesDark = null),
    MIDNIGHT_SAPPHIRE(Color(0xFF080E1E), Color(0xFF5EA2FF), forcesDark = true),
    CRIMSON_VELVET(Color(0xFF11070C), Color(0xFFFF5C8A), forcesDark = true),
    EMERALD_FOREST(Color(0xFF06100B), Color(0xFF34D399), forcesDark = true),
    AMBER_CAMPFIRE(Color(0xFF120C06), Color(0xFFF59E0B), forcesDark = true),
    ROSE_QUARTZ(Color(0xFFFAF6F5), Color(0xFF9E1B42), forcesDark = false),
    MATERIAL_YOU(Color(0xFF141824), Color(0xFFA8C7FA), forcesDark = null)
}

val MidnightSapphireColors = DarkOtiumColors.copy(
    surface = Color(0xFF070B14),
    surfaceVariant = Color(0xFF11192C),
    surfaceContainer = Color(0xFF0C1222),
    surfaceElevated = Color(0xFF18223A),
    sheetBackground = Color(0xFF0B101E),
    sheetCard = Color(0xFF121A2E),
    sheetCardBorder = Color(0xFF213052),
    cardBorder = Color(0xFF1E2B4A),
    textPrimary = Color(0xFFF1F5FF),
    textSecondary = Color(0xFF9BA8C7),
    textTertiary = Color(0xFF667599),
    accentTitaniumWhite = Color(0xFF5EA2FF),
    accentTitaniumLight = Color(0xFF8EC0FF),
    accentTitaniumMuted = Color(0x285EA2FF),
    accentCyan = Color(0xFF5EA2FF),
    accentGold = Color(0xFF7AB8FF),
    glassSheen = Color(0x185EA2FF)
)

val CrimsonVelvetColors = DarkOtiumColors.copy(
    surface = Color(0xFF0D0609),
    surfaceVariant = Color(0xFF1D1016),
    surfaceContainer = Color(0xFF140A0F),
    surfaceElevated = Color(0xFF26151D),
    sheetBackground = Color(0xFF12080D),
    sheetCard = Color(0xFF1C0F15),
    sheetCardBorder = Color(0xFF3A1E2B),
    cardBorder = Color(0xFF331925),
    textPrimary = Color(0xFFFFF4F6),
    textSecondary = Color(0xFFC4A1AE),
    textTertiary = Color(0xFF876471),
    accentTitaniumWhite = Color(0xFFFF5C8A),
    accentTitaniumLight = Color(0xFFFF85A8),
    accentTitaniumMuted = Color(0x28FF5C8A),
    accentCyan = Color(0xFFFF5C8A),
    accentGold = Color(0xFFFF7A9E),
    glassSheen = Color(0x18FF5C8A)
)

val EmeraldForestColors = DarkOtiumColors.copy(
    surface = Color(0xFF050C09),
    surfaceVariant = Color(0xFF0E1D16),
    surfaceContainer = Color(0xFF09140F),
    surfaceElevated = Color(0xFF152820),
    sheetBackground = Color(0xFF08120E),
    sheetCard = Color(0xFF102019),
    sheetCardBorder = Color(0xFF1E3B2E),
    cardBorder = Color(0xFF1A3529),
    textPrimary = Color(0xFFF0FDF6),
    textSecondary = Color(0xFF93B8A6),
    textTertiary = Color(0xFF5C806F),
    accentTitaniumWhite = Color(0xFF34D399),
    accentTitaniumLight = Color(0xFF6EE7B7),
    accentTitaniumMuted = Color(0x2834D399),
    accentCyan = Color(0xFF34D399),
    accentGold = Color(0xFF4ADE80),
    glassSheen = Color(0x1834D399)
)

val AmberCampfireColors = DarkOtiumColors.copy(
    surface = Color(0xFF0F0A05),
    surfaceVariant = Color(0xFF1F160C),
    surfaceContainer = Color(0xFF160F08),
    surfaceElevated = Color(0xFF291D10),
    sheetBackground = Color(0xFF140D07),
    sheetCard = Color(0xFF1E150B),
    sheetCardBorder = Color(0xFF3D2B16),
    cardBorder = Color(0xFF362613),
    textPrimary = Color(0xFFFFF8EE),
    textSecondary = Color(0xFFC7B299),
    textTertiary = Color(0xFF8A745B),
    accentTitaniumWhite = Color(0xFFF59E0B),
    accentTitaniumLight = Color(0xFFFBBF24),
    accentTitaniumMuted = Color(0x28F59E0B),
    accentCyan = Color(0xFFF59E0B),
    accentGold = Color(0xFFFBBF24),
    glassSheen = Color(0x18F59E0B)
)

val RoseQuartzColors = LightOtiumColors.copy(
    surface = Color(0xFFFAF6F5),
    surfaceVariant = Color(0xFFF0E5E7),
    surfaceContainer = Color(0xFFF5ECEE),
    surfaceElevated = Color(0xFFFFFFFF),
    sheetBackground = Color(0xFFF7F0F2),
    sheetCard = Color(0xFFFFFFFF),
    sheetCardBorder = Color(0x1A9E1B42),
    cardBorder = Color(0x1F9E1B42),
    textPrimary = Color(0xFF1A0F13),
    textSecondary = Color(0xFF695058),
    textTertiary = Color(0xFF967C84),
    accentTitaniumWhite = Color(0xFF9E1B42),
    accentTitaniumLight = Color(0xFFC22D59),
    accentTitaniumMuted = Color(0x1C9E1B42),
    accentCyan = Color(0xFF9E1B42),
    accentGold = Color(0xFF8B1538),
    glassSheen = Color(0x149E1B42)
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

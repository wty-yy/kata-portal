package io.katastack.portal.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// Light palette (WeChat skeleton + modern restrained tones)
val LightBg = Color(0xFFEDEDED)
val LightBar = Color(0xFFF7F7F7)
val LightSurface = Color(0xFFFFFFFF)
val LightPinnedSurface = Color(0xFFF7F7F7)
val LightDivider = Color(0xFFE5E5E5)
val LightTextPrimary = Color(0xFF191919)
val LightTextSecondary = Color(0xFF7F7F7F)
val LightTextTertiary = Color(0xFFA3A3A3)
val LightAccent = Color(0xFF2563EB)
val LightAccentSoft = Color(0xFFEFF6FF)
val LightOnlineGreen = Color(0xFF07C160)
val LightOnlineGreenSoft = Color(0xFFE7F8EE)
val LightOfflineRed = Color(0xFFFA5151)
val LightOfflineRedSoft = Color(0xFFFFEDED)
val LightWarningAmber = Color(0xFFD97706)
val LightWarningAmberSoft = Color(0xFFFEF3C7)
val LightPillBg = Color(0xFFF0F2F5)
val LightSheetScrim = Color(0x66000000)

// Dark palette (WeChat dark skeleton + restrained contrast)
val DarkBg = Color(0xFF111111)
val DarkBar = Color(0xFF191919)
val DarkSurface = Color(0xFF191919)
val DarkPinnedSurface = Color(0xFF202020)
val DarkDivider = Color(0xFF2A2A2A)
val DarkTextPrimary = Color(0xFFECECEC)
val DarkTextSecondary = Color(0xFF8A8A8A)
val DarkTextTertiary = Color(0xFF666666)
val DarkAccent = Color(0xFF3B82F6)
val DarkAccentSoft = Color(0xFF172554)
val DarkOnlineGreen = Color(0xFF07C160)
val DarkOnlineGreenSoft = Color(0xFF0B2E1C)
val DarkOfflineRed = Color(0xFFF87171)
val DarkOfflineRedSoft = Color(0xFF3B1515)
val DarkWarningAmber = Color(0xFFF59E0B)
val DarkWarningAmberSoft = Color(0xFF332308)
val DarkPillBg = Color(0xFF262626)
val DarkSheetScrim = Color(0x88000000)

@Immutable
data class PortalColors(
    val isDark: Boolean,
    val bg: Color,
    val bar: Color,
    val surface: Color,
    val pinnedSurface: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val accentSoft: Color,
    val onlineGreen: Color,
    val onlineGreenSoft: Color,
    val offlineRed: Color,
    val offlineRedSoft: Color,
    val warningAmber: Color,
    val warningAmberSoft: Color,
    val pillBg: Color,
    val scrim: Color,
)

val LightPortalColors = PortalColors(
    isDark = false,
    bg = LightBg,
    bar = LightBar,
    surface = LightSurface,
    pinnedSurface = LightPinnedSurface,
    divider = LightDivider,
    textPrimary = LightTextPrimary,
    textSecondary = LightTextSecondary,
    textTertiary = LightTextTertiary,
    accent = LightAccent,
    accentSoft = LightAccentSoft,
    onlineGreen = LightOnlineGreen,
    onlineGreenSoft = LightOnlineGreenSoft,
    offlineRed = LightOfflineRed,
    offlineRedSoft = LightOfflineRedSoft,
    warningAmber = LightWarningAmber,
    warningAmberSoft = LightWarningAmberSoft,
    pillBg = LightPillBg,
    scrim = LightSheetScrim,
)

val DarkPortalColors = PortalColors(
    isDark = true,
    bg = DarkBg,
    bar = DarkBar,
    surface = DarkSurface,
    pinnedSurface = DarkPinnedSurface,
    divider = DarkDivider,
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    textTertiary = DarkTextTertiary,
    accent = DarkAccent,
    accentSoft = DarkAccentSoft,
    onlineGreen = DarkOnlineGreen,
    onlineGreenSoft = DarkOnlineGreenSoft,
    offlineRed = DarkOfflineRed,
    offlineRedSoft = DarkOfflineRedSoft,
    warningAmber = DarkWarningAmber,
    warningAmberSoft = DarkWarningAmberSoft,
    pillBg = DarkPillBg,
    scrim = DarkSheetScrim,
)

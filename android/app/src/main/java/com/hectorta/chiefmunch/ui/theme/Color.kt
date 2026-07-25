package com.hectorta.chiefmunch.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// ──────────────────────────────────────────────────────────────
// ChiefMunch Design System — Obsidian Cyan
// Source: ChiefMunch_FudAI_stitch.zip · DESIGN.md
// ──────────────────────────────────────────────────────────────

// Accent — Cyan neon
// Accent — dynamic driven by AppColors
val CyanAccent: Color
    get() = AppColors.Accent
val CyanGlow: Color
    get() = AppColors.AccentGlow
val CyanDim: Color
    get() = AppColors.Accent.copy(alpha = 0.6f)
val CyanAccentBg: Color
    get() = AppColors.Accent.copy(alpha = 0.1f)

// Backgrounds (zinc near-blacks or light bases depending on mode)
val BgBase: Color
    get() = if (AppColors.IsDark) Color(0xFF09090B) else Color(0xFFF4F4F5)
val BgSurface: Color
    get() = if (AppColors.IsDark) Color(0xFF0C0C0F) else Color(0xFFFFFFFF)
val BgSurface2: Color
    get() = if (AppColors.IsDark) Color(0xFF141418) else Color(0xFFE4E4E7)
val BgSurface3: Color
    get() = if (AppColors.IsDark) Color(0xFF1A1A1F) else Color(0xFFD4D4D8)
val BgOverlay: Color
    get() = if (AppColors.IsDark) Color(0xFF27272A) else Color(0xFFD4D4D8)

// Typography
val TextPrimary: Color
    get() = if (AppColors.IsDark) Color(0xFFFAFAFA) else Color(0xFF09090B)
val TextSecondary: Color
    get() = if (AppColors.IsDark) Color(0xFFA1A1AA) else Color(0xFF71717A)
val TextMuted: Color
    get() = if (AppColors.IsDark) Color(0xFF52525B) else Color(0xFFA1A1AA)

// Semantic
val ColorSuccess    = Color(0xFF34D399)
val ColorError      = Color(0xFFEF4444)
val ColorWarning    = Color(0xFFF59E0B)

// ──────────────────────────────────────────────────────────────
// AppThemeColor — keeps full fud-ai theme switcher intact
// Default is now CYAN matching the Obsidian design
// ──────────────────────────────────────────────────────────────
enum class AppThemeColor(
    val key: String,
    val start: Color,
    val end: Color,
    val displayName: String
) {
    CYAN  ("cyan",   Color(0xFF00D4D4), Color(0xFF00FFFF), "Cyan"),
    TEAL  ("teal",   Color(0xFF30B0C7), Color(0xFF64D2FF), "Teal"),
    GREEN ("green",  Color(0xFF34C759), Color(0xFF62D46F), "Green"),
    BLUE  ("blue",   Color(0xFF0A84FF), Color(0xFF5EAEFF), "Blue"),
    PURPLE("purple", Color(0xFFAF52DE), Color(0xFFBF5AF2), "Purple"),
    AMBER ("amber",  Color(0xFFFFB300), Color(0xFFFFD54F), "Amber"),
    RED   ("red",    Color(0xFFFF3B30), Color(0xFFFF6961), "Red"),
    ORANGE("orange", Color(0xFFFF6B00), Color(0xFFFF9A3C), "Orange");

    companion object {
        const val DEFAULT_KEY = "cyan"
        fun fromKey(key: String?): AppThemeColor =
            entries.firstOrNull { it.key == key } ?: CYAN
    }
}

object AppColors {
    private var _themeColor: AppThemeColor = AppThemeColor.CYAN
    private var _isDark: Boolean = true

    fun setThemeColor(t: AppThemeColor) { _themeColor = t }
    fun setIsDark(d: Boolean)           { _isDark = d }

    val ThemeColor get() = _themeColor
    val IsDark get() = _isDark

    // Accent shortcuts
    val Accent      get() = _themeColor.start
    val AccentGlow  get() = _themeColor.end
    val Calorie     get() = Accent
    val Protein     get() = Accent
    val Carbs       get() = Accent
    val Fat         get() = Accent

    val AccentGradient: Brush
        get() = Brush.linearGradient(listOf(_themeColor.start, _themeColor.end))

    // Fixed Obsidian dark surfaces (don't change with theme)
    val AppBg       = BgBase
    val AppSurface  = BgSurface
    val AppSurface2 = BgSurface2
    val Track       = BgSurface3
    val Divider     = BgOverlay

    // Text
    val OnBg        = TextPrimary
    val OnSurface   = TextPrimary
    val Muted       = TextSecondary

    // Semantic
    val Success     = ColorSuccess
    val Error       = ColorError
    val Warning     = ColorWarning
}

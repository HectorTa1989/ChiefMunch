package com.hectorta.chiefmunch.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// ──────────────────────────────────────────────────────────────
// ChiefMunch Design System — Obsidian Cyan
// Source: ChiefMunch_FudAI_stitch.zip · DESIGN.md
// ──────────────────────────────────────────────────────────────

// Accent — Cyan neon
val CyanAccent      = Color(0xFF00D4D4)
val CyanGlow        = Color(0xFF00FFFF)
val CyanDim         = Color(0xFF007A7A)
val CyanAccentBg    = Color(0x1A00D4D4)   // 10% opacity

// Backgrounds (zinc near-blacks)
val BgBase          = Color(0xFF09090B)   // true app background
val BgSurface       = Color(0xFF0C0C0F)  // cards / sheets
val BgSurface2      = Color(0xFF141418)  // elevated / selected
val BgSurface3      = Color(0xFF1A1A1F)  // pressed / progress track
val BgOverlay       = Color(0xFF27272A)  // dividers, borders

// Typography
val TextPrimary     = Color(0xFFFAFAFA)
val TextSecondary   = Color(0xFFA1A1AA)
val TextMuted       = Color(0xFF52525B)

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

    fun setThemeColor(t: AppThemeColor) { _themeColor = t }

    val ThemeColor get() = _themeColor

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

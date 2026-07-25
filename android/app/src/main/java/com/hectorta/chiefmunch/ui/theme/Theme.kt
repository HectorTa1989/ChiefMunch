package com.hectorta.chiefmunch.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

// ChiefMunch is permanently dark (Obsidian design).
// The theme color accent can change, but backgrounds never go light.
private fun buildColorScheme(themeColor: AppThemeColor) = darkColorScheme(
    primary           = themeColor.start,
    onPrimary         = BgBase,               // dark text on cyan button
    primaryContainer  = BgSurface2,
    secondary         = themeColor.start,
    onSecondary       = BgBase,
    tertiary          = ColorSuccess,
    onTertiary        = BgBase,
    background        = BgBase,
    onBackground      = TextPrimary,
    surface           = BgSurface,
    onSurface         = TextPrimary,
    surfaceVariant    = BgSurface2,
    onSurfaceVariant  = TextSecondary,
    outline           = BgOverlay,
    outlineVariant    = BgSurface3,
    error             = ColorError,
    onError           = TextPrimary,
    scrim             = BgBase.copy(alpha = 0.8f)
)

@Composable
fun ChiefMunchTheme(
    themeColor: AppThemeColor = AppThemeColor.CYAN,
    // darkTheme param kept for API compatibility but Obsidian is always dark
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    AppColors.setThemeColor(themeColor)
    AppColors.setIsDark(darkTheme)
    MaterialTheme(
        colorScheme = buildColorScheme(themeColor),
        typography  = Typography,
        content     = content
    )
}

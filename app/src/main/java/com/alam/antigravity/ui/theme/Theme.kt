package com.alam.antigravity.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Material3 Color Schemes for Liquid Glass Themes
 * Default: OBSIDIAN_DARK (pure AMOLED #070708)
 */

// Obsidian Dark (Default - pure AMOLED)
private val ObsidianDarkColorScheme = darkColorScheme(
    primary = Color(0xFF2F71E3),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF1E3A5F),
    onPrimaryContainer = Color.White,
    secondary = Color(0xFF06B6D4),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF0E4D5C),
    onSecondaryContainer = Color.White,
    tertiary = Color(0xFF8B5CF6),
    onTertiary = Color.White,
    background = Color(0xFF070708),
    onBackground = Color.White,
    surface = Color(0xFF0F1013),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF1A1A2E),
    onSurfaceVariant = Color(0xFF9CA3AF),
    outline = Color(0xFF1AFFFFFF),
    outlineVariant = Color(0xFF0AFFFFFF),
    error = Color(0xFFEF4444),
    onError = Color.White,
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color.White
)

// Crystal Light
private val CrystalLightColorScheme = lightColorScheme(
    primary = Color(0xFF2F71E3),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A5F),
    secondary = Color(0xFF06B6D4),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCFFAFE),
    onSecondaryContainer = Color(0xFF0E4D5C),
    tertiary = Color(0xFF8B5CF6),
    onTertiary = Color.White,
    background = Color(0xFFFAFAFA),
    onBackground = Color(0xFF070708),
    surface = Color.White,
    onSurface = Color(0xFF070708),
    surfaceVariant = Color(0xFFF3F4F6),
    onSurfaceVariant = Color(0xFF4B5563),
    outline = Color(0xFFCCCCCC),
    outlineVariant = Color(0xFFB0B0B0),
    error = Color(0xFFEF4444),
    onError = Color.White,
    errorContainer = Color(0xFFFEF2F2),
    onErrorContainer = Color(0xFF7F1D1D)
)

// Frost Dark (API 31+ blur)
private val FrostDarkColorScheme = darkColorScheme(
    primary = Color(0xFF00D4FF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF004D66),
    onPrimaryContainer = Color.White,
    secondary = Color(0xFF8B5CF6),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF2D1B4E),
    onSecondaryContainer = Color.White,
    tertiary = Color(0xFF10B981),
    onTertiary = Color.White,
    background = Color(0xFF0A0A0F),
    onBackground = Color.White,
    surface = Color(0xFF12121A),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF1E1E2E),
    onSurfaceVariant = Color(0xFFA0A0B0),
    outline = Color(0xFF25FFFFFF),
    outlineVariant = Color(0xFF15FFFFFF),
    error = Color(0xFFEF4444),
    onError = Color.White,
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color.White
)

@Composable
fun AntigravityTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    themeName: String = "OBSIDIAN_DARK",
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeName) {
        "CRYSTAL_LIGHT" -> CrystalLightColorScheme
        "FROST_DARK" -> FrostDarkColorScheme
        else -> ObsidianDarkColorScheme
    }

    MaterialTheme(
        colorScheme = if (darkTheme) colorScheme else CrystalLightColorScheme,
        content = content
    )
}
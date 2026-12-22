package com.alam.antigravity.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class GlassPalette(
    val id: String,
    val label: String,
    val isLight: Boolean,
    val canvas: Color,
    val surface: Color,
    val glassTop: Color,
    val glassBottom: Color,
    val glassBorder: Color,
    val glassBorderStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val accentSoft: Color,
    val success: Color = Color(0xFF10B981),
    val warning: Color = Color(0xFFF59E0B),
    val danger: Color = Color(0xFFEF4444),
    val codeBg: Color = Color(0xFF0A0C10)
)

object GlassThemes {
    val OBSIDIAN_DARK = GlassPalette(
        id = "OBSIDIAN_DARK",
        label = "Obsidian Dark",
        isLight = false,
        canvas = Color(0xFF070708),
        surface = Color(0xFF0F1013),
        glassTop = Color(0x18FFFFFF),
        glassBottom = Color(0x09FFFFFF),
        glassBorder = Color(0x1CFFFFFF),
        glassBorderStrong = Color(0x38FFFFFF),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFF9CA3AF),
        accent = Color(0xFF2F71E3),
        accentSoft = Color(0x2B2F71E3),
        codeBg = Color(0xFF0C0E14)
    )

    val FROST_DARK = GlassPalette(
        id = "FROST_DARK",
        label = "Frost Dark",
        isLight = false,
        canvas = Color(0xFF090D16),
        surface = Color(0xFF111827),
        glassTop = Color(0x24FFFFFF),
        glassBottom = Color(0x0DFFFFFF),
        glassBorder = Color(0x2AFFFFFF),
        glassBorderStrong = Color(0x45FFFFFF),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFFA8B3C5),
        accent = Color(0xFF38BDF8),
        accentSoft = Color(0x2E38BDF8),
        codeBg = Color(0xFF0B1120)
    )

    val MIDNIGHT_BLUE = GlassPalette(
        id = "MIDNIGHT_BLUE",
        label = "Midnight Blue",
        isLight = false,
        canvas = Color(0xFF050A18),
        surface = Color(0xFF0C152B),
        glassTop = Color(0x2260A5FA),
        glassBottom = Color(0x0A1E3A8A),
        glassBorder = Color(0x3360A5FA),
        glassBorderStrong = Color(0x5593C5FD),
        textPrimary = Color(0xFFF8FAFC),
        textSecondary = Color(0xFF93A8C8),
        accent = Color(0xFF3B82F6),
        accentSoft = Color(0x333B82F6),
        codeBg = Color(0xFF071022)
    )

    val SLATE_DARK = GlassPalette(
        id = "SLATE_DARK",
        label = "Slate Dark",
        isLight = false,
        canvas = Color(0xFF0F1115),
        surface = Color(0xFF181B22),
        glassTop = Color(0x16FFFFFF),
        glassBottom = Color(0x0AFFFFFF),
        glassBorder = Color(0x20FFFFFF),
        glassBorderStrong = Color(0x3CFFFFFF),
        textPrimary = Color(0xFFF3F4F6),
        textSecondary = Color(0xFF9CA3AF),
        accent = Color(0xFF6366F1),
        accentSoft = Color(0x2B6366F1),
        codeBg = Color(0xFF12141A)
    )

    val CRYSTAL_LIGHT = GlassPalette(
        id = "CRYSTAL_LIGHT",
        label = "Crystal Light",
        isLight = true,
        canvas = Color(0xFFF4F6FA),
        surface = Color(0xFFFFFFFF),
        glassTop = Color(0xF0FFFFFF),
        glassBottom = Color(0xD8F8FAFC),
        glassBorder = Color(0x1F0F172A),
        glassBorderStrong = Color(0x380F172A),
        textPrimary = Color(0xFF070708),
        textSecondary = Color(0xFF4B5563),
        accent = Color(0xFF2F71E3),
        accentSoft = Color(0x1F2F71E3),
        codeBg = Color(0xFFEDF1F7)
    )

    val all: List<GlassPalette> = listOf(
        OBSIDIAN_DARK,
        FROST_DARK,
        MIDNIGHT_BLUE,
        SLATE_DARK,
        CRYSTAL_LIGHT
    )

    fun byId(id: String): GlassPalette = all.firstOrNull { it.id == id } ?: OBSIDIAN_DARK
}

val LocalGlassPalette = staticCompositionLocalOf { GlassThemes.OBSIDIAN_DARK }
val LocalStrongContrast = staticCompositionLocalOf { false }

@Composable
fun AntigravityTheme(
    themeId: String = "OBSIDIAN_DARK",
    strongContrast: Boolean = false,
    content: @Composable () -> Unit
) {
    val palette = GlassThemes.byId(themeId)
    val scheme = if (palette.isLight) {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = Color.White,
            background = palette.canvas,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.glassTop,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.glassBorder,
            error = palette.danger,
            onError = Color.White
        )
    } else {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = Color.White,
            background = palette.canvas,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surface,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.glassBorder,
            error = palette.danger,
            onError = Color.White
        )
    }

    CompositionLocalProvider(
        LocalGlassPalette provides palette,
        LocalStrongContrast provides strongContrast
    ) {
        MaterialTheme(
            colorScheme = scheme,
            content = content
        )
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    highlighted: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val p = LocalGlassPalette.current
    val strong = LocalStrongContrast.current
    val shape = RoundedCornerShape(cornerRadius)
    val borderColor = when {
        highlighted -> p.accent.copy(alpha = 0.72f)
        strong -> p.glassBorderStrong
        else -> p.glassBorder
    }
    val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.verticalGradient(listOf(p.glassTop, p.glassBottom)), shape)
            .border(BorderStroke(1.dp, borderColor), shape)
            .then(clickMod)
            .padding(contentPadding),
        content = content
    )
}

@Composable
fun GlassPill(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
    content: @Composable BoxScope.() -> Unit
) {
    val p = LocalGlassPalette.current
    val strong = LocalStrongContrast.current
    val shape = RoundedCornerShape(999.dp)
    val bgBrush = if (selected) {
        Brush.horizontalGradient(listOf(p.accentSoft, p.accentSoft))
    } else {
        Brush.verticalGradient(listOf(p.glassTop, p.glassBottom))
    }
    val borderColor = when {
        selected -> p.accent.copy(alpha = 0.85f)
        strong -> p.glassBorderStrong
        else -> p.glassBorder
    }
    val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier

    Box(
        modifier = modifier
            .clip(shape)
            .background(bgBrush, shape)
            .border(1.dp, borderColor, shape)
            .then(clickMod)
            .padding(contentPadding),
        content = content
    )
}

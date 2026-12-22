package com.alam.antigravity.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.blendMode
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Dp

/**
 * Liquid Glass Design System Components
 * 8 themes, default OBSIDIAN_DARK (#070708 pure AMOLED)
 * Glass surfaces: translucent top (#1FFFFFFF) → bottom (#0AFFFFFF) with 1dp border
 */

@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    themeName: String = "OBSIDIAN_DARK",
    elevation: Dp = 0.dp,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val isApi31Plus = android.os.Build.VERSION.SDK_INT >= 31
    
    val (glassTop, glassBottom, glassBorder) = when (themeName) {
        "CRYSTAL_LIGHT" -> Color(0xE0E0E0E0) to Color(0xB0B0B0B0) to Color(0xCCCCCCCC)
        "FROST_DARK" -> Color(0x2AFFFFFF) to Color(0x15FFFFFF) to Color(0x25FFFFFF)
        else -> Color(0x1FFFFFFF) to Color(0x0AFFFFFF) to Color(0x1AFFFFFF) // OBSIDIAN_DARK
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                brush = androidx.compose.ui.graphics.brush.Brush.verticalGradient(
                    colors = listOf(glassTop, glassBottom)
                )
            )
            .border(1.dp, glassBorder, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .then(
                if (isApi31Plus && themeName == "FROST_DARK") {
                    modifier.graphicsLayer {
                        renderEffect = RenderEffect.createBlurEffect(20f, 20f, android.graphics.BlurMaskFilter.Blur.NORMAL)
                    }
                } else modifier
            )
    ) {
        content()
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    themeName: String = "OBSIDIAN_DARK",
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val isApi31Plus = android.os.Build.VERSION.SDK_INT >= 31
    
    val (glassTop, glassBottom, glassBorder) = when (themeName) {
        "CRYSTAL_LIGHT" -> Color(0xE0E0E0E0) to Color(0xB0B0B0B0) to Color(0xCCCCCCCC)
        "FROST_DARK" -> Color(0x2AFFFFFF) to Color(0x15FFFFFF) to Color(0x25FFFFFF)
        else -> Color(0x1FFFFFFF) to Color(0x0AFFFFFF) to Color(0x1AFFFFFF)
    }

    val interactionSource = androidx.compose.foundation.interaction.MutableInteractionSource()
    
    androidx.compose.material3.Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .then(
                if (isApi31Plus && themeName == "FROST_DARK") {
                    modifier.graphicsLayer {
                        renderEffect = RenderEffect.createBlurEffect(15f, 15f, android.graphics.BlurMaskFilter.Blur.NORMAL)
                    }
                } else modifier
            ),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = androidx.compose.ui.graphics.brush.Brush.verticalGradient(
                colors = listOf(glassTop, glassBottom)
            ),
            contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurface
        ),
        border = androidx.compose.foundation.border.BorderStroke(1.dp, glassBorder),
        onClick = onClick
    ) {
        content()
    }
}

@Composable
fun GlassDialog(
    onDismiss: () -> Unit,
    themeName: String = "OBSIDIAN_DARK",
    content: @Composable () -> Unit
) {
    val (glassTop, glassBottom, glassBorder) = when (themeName) {
        "CRYSTAL_LIGHT" -> Color(0xE0E0E0E0) to Color(0xB0B0B0B0) to Color(0xCCCCCCCC)
        "FROST_DARK" -> Color(0x2AFFFFFF) to Color(0x15FFFFFF) to Color(0x25FFFFFF)
        else -> Color(0x1FFFFFFF) to Color(0x0AFFFFFF) to Color(0x1AFFFFFF)
    }

    androidx.compose.material3.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.material3.DialogProperties(
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
                .background(
                    brush = androidx.compose.ui.graphics.brush.Brush.verticalGradient(
                        colors = listOf(glassTop, glassBottom)
                    )
                )
                .border(1.dp, glassBorder, RoundedCornerShape(16.dp))
                .clip(RoundedCornerShape(16.dp))
        ) {
            content()
        }
    }
}

@Composable
fun GlassBanner(
    modifier: Modifier = Modifier,
    themeName: String = "OBSIDIAN_DARK",
    content: @Composable () -> Unit
) {
    val (glassTop, glassBottom, glassBorder) = when (themeName) {
        "CRYSTAL_LIGHT" -> Color(0xE0E0E0E0) to Color(0xB0B0B0B0) to Color(0xCCCCCCCC)
        "FROST_DARK" -> Color(0x2AFFFFFF) to Color(0x15FFFFFF) to Color(0x25FFFFFF)
        else -> Color(0x1FFFFFFF) to Color(0x0AFFFFFF) to Color(0x1AFFFFFF)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .background(
                brush = androidx.compose.ui.graphics.brush.Brush.verticalGradient(
                    colors = listOf(glassTop, glassBottom)
                )
            )
            .border(1.dp, glassBorder, RoundedCornerShape(22.dp))
            .clip(RoundedCornerShape(22.dp))
            .padding(horizontal = 16.dp)
            .align(Alignment.CenterVertically)
    ) {
        content()
    }
}

@Composable
fun GlassPill(
    modifier: Modifier = Modifier,
    themeName: String = "OBSIDIAN_DARK",
    selected: Boolean = false,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    val (glassTop, glassBottom, glassBorder) = when (themeName) {
        "CRYSTAL_LIGHT" -> Color(0xE0E0E0E0) to Color(0xB0B0B0B0) to Color(0xCCCCCCCC)
        "FROST_DARK" -> Color(0x2AFFFFFF) to Color(0x15FFFFFF) to Color(0x25FFFFFF)
        else -> Color(0x1FFFFFFF) to Color(0x0AFFFFFF) to Color(0x1AFFFFFF)
    }

    val bgColors = if (selected) {
        listOf(Color(0xFF2F71E3), Color(0xFF1E3A5F))
    } else {
        listOf(glassTop, glassBottom)
    }

    Box(
        modifier = modifier
            .height(32.dp)
            .padding(horizontal = 12.dp)
            .background(
                brush = androidx.compose.ui.graphics.brush.Brush.horizontalGradient(colors = bgColors)
            )
            .border(if (selected) 1.dp else 0.dp, Color(0xFF2F71E3), RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .fillMaxHeight()
            .align(Alignment.CenterVertically)
            .combinedClickable(onClick = onClick)
    ) {
        content()
    }
}

@Composable
fun SlimFloatingComposer(
    modifier: Modifier = Modifier,
    themeName: String = "OBSIDIAN_DARK",
    content: @Composable () -> Unit
) {
    val (glassTop, glassBottom, glassBorder) = when (themeName) {
        "CRYSTAL_LIGHT" -> Color(0xE0E0E0E0) to Color(0xB0B0B0B0) to Color(0xCCCCCCCC)
        "FROST_DARK" -> Color(0x2AFFFFFF) to Color(0x15FFFFFF) to Color(0x25FFFFFF)
        else -> Color(0x1FFFFFFF) to Color(0x0AFFFFFF) to Color(0x1AFFFFFF)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp)
            .background(
                brush = androidx.compose.ui.graphics.brush.Brush.verticalGradient(
                    colors = listOf(glassTop, glassBottom)
                )
            )
            .border(1.dp, glassBorder, RoundedCornerShape(24.dp))
            .clip(RoundedCornerShape(24.dp))
            .padding(12.dp)
    ) {
        content()
    }
}
package com.alam.antigravity.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alam.antigravity.ui.theme.GlassPill
import com.alam.antigravity.ui.theme.LocalGlassPalette

@Composable
fun ComposerBar(
    text: String,
    onTextChange: (String) -> Unit,
    activeModelLabel: String,
    permissionPreset: String,
    hidePermissionsSelector: Boolean,
    isStreaming: Boolean,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onOpenModelPicker: () -> Unit,
    onCyclePermission: () -> Unit,
    onNewChatClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val p = LocalGlassPalette.current
    val shape = RoundedCornerShape(24.dp)
    val borderColor = if (isStreaming) p.accent.copy(alpha = 0.85f) else p.glassBorderStrong

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.verticalGradient(listOf(p.surface, p.canvas)), shape)
            .border(1.dp, borderColor, shape)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 2.dp)
        ) {
            if (text.isEmpty()) {
                Text(
                    text = "Ask anything, @ to mention, / for actions",
                    color = p.textSecondary,
                    fontSize = 14.sp
                )
            }
            BasicTextField(
                value = text,
                onValueChange = onTextChange,
                textStyle = TextStyle(
                    color = p.textPrimary,
                    fontSize = 14.5.sp,
                    lineHeight = 20.sp
                ),
                cursorBrush = SolidColor(p.accent),
                maxLines = 5,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (onNewChatClick != null) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(p.glassTop)
                            .border(1.dp, p.glassBorder, CircleShape)
                            .clickable(onClick = onNewChatClick),
                        contentAlignment = Alignment.Center
                    ) {
                        VectorIcon(IconKind.PLUS, p.textPrimary, size = 15.dp)
                    }
                }

                GlassPill(
                    onClick = onOpenModelPicker,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        VectorIcon(IconKind.SPARK, p.accent, size = 13.dp)
                        Text(
                            text = activeModelLabel.ifBlank { "Add model" },
                            color = p.textPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (!hidePermissionsSelector) {
                    GlassPill(
                        onClick = onCyclePermission,
                        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            VectorIcon(
                                IconKind.SHIELD,
                                tint = when (permissionPreset) {
                                    "TURBO" -> p.warning
                                    "AUTO" -> p.success
                                    else -> p.textSecondary
                                },
                                size = 12.dp
                            )
                            Text(
                                text = permissionPreset.lowercase().replaceFirstChar { it.uppercase() },
                                color = p.textSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.width(8.dp))

            val canSend = text.isNotBlank()
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            isStreaming -> p.danger
                            canSend -> p.accent
                            else -> p.glassTop
                        }
                    )
                    .clickable(enabled = isStreaming || canSend) {
                        if (isStreaming) onStop() else onSend()
                    },
                contentAlignment = Alignment.Center
            ) {
                VectorIcon(
                    kind = if (isStreaming) IconKind.STOP else IconKind.SEND,
                    tint = if (isStreaming || canSend) Color.White else p.textSecondary,
                    size = 16.dp
                )
            }
        }
    }
}

package com.alam.antigravity.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alam.antigravity.ui.theme.GlassCard
import com.alam.antigravity.ui.theme.GlassPill
import com.alam.antigravity.ui.theme.LocalGlassPalette
import com.alam.antigravity.voice.VoiceState
import com.alam.antigravity.voice.VoiceTurn

data class VoiceTranscriptRecord(
    val id: String,
    val conversationId: String,
    val durationSec: Int,
    val turns: List<VoiceTurn>,
    val summaryBullets: List<String>,
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * Exact Antigravity Live Voice Chat floating card docked right above the glowing composer.
 */
@Composable
fun LiveVoiceFloatingCard(
    voice: VoiceState,
    hasFastStt: Boolean,
    onToggleMicMute: () -> Unit,
    onToggleSpeakerMute: () -> Unit,
    onCycleRate: () -> Unit,
    onToggleCollapse: () -> Unit,
    onEndSession: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalGlassPalette.current
    val pulse by rememberInfiniteTransition(label = "voicePulse").animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "pulseVal"
    )
    val shape = RoundedCornerShape(22.dp)
    val activeLevel = (voice.audioLevel * 1.4f + if (voice.isSpeaking) 0.5f else 0.15f * pulse).coerceIn(0.15f, 1f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.verticalGradient(listOf(Color(0xFF10192B), p.surface)),
                shape
            )
            .border(1.2.dp, p.accent.copy(alpha = 0.72f), shape)
            .padding(horizontal = 14.dp, vertical = if (voice.collapsed) 8.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left: Pulsing voice bars + Antigravity header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    val factors = listOf(0.55f, 1.0f, 0.75f, 0.45f)
                    factors.forEachIndexed { idx, f ->
                        val h = (6f + 16f * activeLevel * f * (if (idx % 2 == 0) pulse else 1f)).dp
                        Box(
                            modifier = Modifier
                                .width(3.5.dp)
                                .height(h)
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    when {
                                        voice.micMuted -> p.textSecondary
                                        voice.isSpeaking -> p.success
                                        else -> p.accent
                                    }
                                )
                        )
                    }
                }
                Column {
                    Text(
                        text = "Antigravity Live",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (voice.collapsed) {
                        Text(
                            text = voice.statusText,
                            color = p.textSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Right Controls: Mic Mute, Speaker Mute, Speed, Collapse, End (red X)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CircleAction(
                    icon = if (voice.micMuted) IconKind.MIC_OFF else IconKind.MIC,
                    bg = if (voice.micMuted) p.danger.copy(alpha = 0.25f) else p.glassTop,
                    tint = if (voice.micMuted) p.danger else Color.White,
                    onClick = onToggleMicMute
                )
                CircleAction(
                    icon = if (voice.speakerMuted) IconKind.SPEAKER_OFF else IconKind.SPEAKER,
                    bg = if (voice.speakerMuted) p.warning.copy(alpha = 0.25f) else p.glassTop,
                    tint = if (voice.speakerMuted) p.warning else Color.White,
                    onClick = onToggleSpeakerMute
                )
                GlassPill(
                    onClick = onCycleRate,
                    contentPadding = PaddingValues(horizontal = 7.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = String.format("%.1fx", voice.speechRate),
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                CircleAction(
                    icon = if (voice.collapsed) IconKind.UP else IconKind.CHEVRON_DOWN,
                    bg = p.glassTop,
                    tint = Color.White,
                    onClick = onToggleCollapse
                )
                CircleAction(
                    icon = IconKind.CLOSE,
                    bg = p.danger,
                    tint = Color.White,
                    onClick = onEndSession
                )
            }
        }

        if (!voice.collapsed) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = voice.statusText,
                    color = if (voice.isHearingSpeech) p.accent else Color(0xFFD1D5DB),
                    fontSize = 12.5.sp
                )
                Text(
                    text = if (hasFastStt) "Cloud STT · Zero-beep" else "On-device STT",
                    color = p.textSecondary,
                    fontSize = 10.sp
                )
            }
            if (voice.lastHeard.isNotBlank()) {
                Text(
                    text = "You: \"${voice.lastHeard}\"",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 11.5.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (voice.errorText.isNotBlank()) {
                Text(
                    text = voice.errorText,
                    color = p.danger,
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CircleAction(
    icon: IconKind,
    bg: Color,
    tint: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        VectorIcon(icon, tint, size = 14.dp)
    }
}

@Composable
fun VoiceTranscriptSummaryCard(
    record: VoiceTranscriptRecord,
    onOpen: () -> Unit
) {
    val p = LocalGlassPalette.current
    GlassCard(cornerRadius = 16.dp, contentPadding = PaddingValues(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VectorIcon(IconKind.DOC, p.accent, size = 16.dp)
                Column {
                    Text(
                        text = "Voice Transcript",
                        color = p.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${record.turns.size} turns · ${record.durationSec}s",
                        color = p.textSecondary,
                        fontSize = 10.5.sp
                    )
                }
            }
            GlassPill(onClick = onOpen, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)) {
                Text("Open", color = p.accent, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        }
        if (record.summaryBullets.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            record.summaryBullets.take(3).forEach { bullet ->
                Text("• $bullet", color = p.textSecondary, fontSize = 11.5.sp, lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun VoiceTranscriptDialog(
    record: VoiceTranscriptRecord,
    onDismiss: () -> Unit
) {
    val p = LocalGlassPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.surface,
        title = { Text("Voice Call Transcript (${record.durationSec}s)", color = p.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                record.turns.forEach { t ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (t.speaker == "user") p.accentSoft else p.glassTop)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = if (t.speaker == "user") "You" else "Antigravity",
                            color = if (t.speaker == "user") p.accent else p.success,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(t.text, color = p.textPrimary, fontSize = 12.sp, lineHeight = 17.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = p.accent) }
        }
    )
}

package com.alam.antigravity.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Geometric Antigravity "A" logo with electric blue orbital arc. */
@Composable
fun AntigravityLogo(
    size: Dp = 28.dp,
    primaryColor: Color = Color.White,
    accentColor: Color = Color(0xFF2F71E3),
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokeMain = w * 0.11f

        val arcPath = Path().apply {
            moveTo(w * 0.08f, h * 0.62f)
            cubicTo(w * 0.22f, h * 0.28f, w * 0.80f, h * 0.20f, w * 0.94f, h * 0.44f)
        }
        drawPath(
            path = arcPath,
            color = accentColor,
            style = Stroke(width = w * 0.065f, cap = StrokeCap.Round)
        )

        val aPath = Path().apply {
            moveTo(w * 0.22f, h * 0.84f)
            lineTo(w * 0.50f, h * 0.16f)
            lineTo(w * 0.78f, h * 0.84f)
        }
        drawPath(
            path = aPath,
            color = primaryColor,
            style = Stroke(width = strokeMain, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        drawLine(
            color = accentColor,
            start = Offset(w * 0.34f, h * 0.62f),
            end = Offset(w * 0.66f, h * 0.62f),
            strokeWidth = w * 0.085f,
            cap = StrokeCap.Round
        )
    }
}

enum class IconKind {
    SEARCH, SETTINGS, PLUS, BACK, SEND, STOP, SHIELD,
    FOLDER, CHAT, COPY, RETRY, CHEVRON_DOWN, CHEVRON_RIGHT,
    CLOSE, CHECK, TRASH, UP, DOWN, SPARK, KEY, CLOCK, MORE,
    MIC, MIC_OFF, WAVE, SPEAKER, SPEAKER_OFF, GRID, DOC,
    SIDE_PANEL, THUMB_UP, THUMB_DOWN, BRANCH, FILE_DIFF,
    TERMINAL, SERVER
}

@Composable
fun VectorIcon(
    kind: IconKind,
    tint: Color,
    size: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = (w * 0.095f).coerceAtLeast(1.4f)
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)

        when (kind) {
            IconKind.SEARCH -> {
                drawCircle(tint, radius = w * 0.28f, center = Offset(w * 0.44f, h * 0.44f), style = stroke)
                drawLine(tint, Offset(w * 0.65f, h * 0.65f), Offset(w * 0.86f, h * 0.86f), sw, StrokeCap.Round)
            }
            IconKind.SETTINGS -> {
                drawCircle(tint, radius = w * 0.16f, center = Offset(w * 0.5f, h * 0.5f), style = stroke)
                drawCircle(tint, radius = w * 0.32f, center = Offset(w * 0.5f, h * 0.5f), style = stroke)
                for (i in 0 until 8) {
                    val angle = Math.toRadians(i * 45.0)
                    val sx = w * 0.5f + (w * 0.32f * Math.cos(angle)).toFloat()
                    val sy = h * 0.5f + (h * 0.32f * Math.sin(angle)).toFloat()
                    val ex = w * 0.5f + (w * 0.44f * Math.cos(angle)).toFloat()
                    val ey = h * 0.5f + (h * 0.44f * Math.sin(angle)).toFloat()
                    drawLine(tint, Offset(sx, sy), Offset(ex, ey), sw, StrokeCap.Round)
                }
            }
            IconKind.PLUS -> {
                drawLine(tint, Offset(w * 0.5f, h * 0.2f), Offset(w * 0.5f, h * 0.8f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.2f, h * 0.5f), Offset(w * 0.8f, h * 0.5f), sw, StrokeCap.Round)
            }
            IconKind.BACK -> {
                val p = Path().apply {
                    moveTo(w * 0.64f, h * 0.22f)
                    lineTo(w * 0.32f, h * 0.5f)
                    lineTo(w * 0.64f, h * 0.78f)
                }
                drawPath(p, tint, style = stroke)
            }
            IconKind.SEND -> {
                val p = Path().apply {
                    moveTo(w * 0.5f, h * 0.20f)
                    lineTo(w * 0.5f, h * 0.80f)
                    moveTo(w * 0.26f, h * 0.44f)
                    lineTo(w * 0.5f, h * 0.20f)
                    lineTo(w * 0.74f, h * 0.44f)
                }
                drawPath(p, tint, style = stroke)
            }
            IconKind.STOP -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.26f, h * 0.26f),
                    size = Size(w * 0.48f, h * 0.48f),
                    cornerRadius = CornerRadius(w * 0.1f, w * 0.1f)
                )
            }
            IconKind.SHIELD -> {
                val p = Path().apply {
                    moveTo(w * 0.5f, h * 0.14f)
                    lineTo(w * 0.82f, h * 0.28f)
                    lineTo(w * 0.80f, h * 0.54f)
                    cubicTo(w * 0.76f, h * 0.72f, w * 0.63f, h * 0.82f, w * 0.5f, h * 0.88f)
                    cubicTo(w * 0.37f, h * 0.82f, w * 0.24f, h * 0.72f, w * 0.20f, h * 0.54f)
                    lineTo(w * 0.18f, h * 0.28f)
                    close()
                }
                drawPath(p, tint, style = stroke)
            }
            IconKind.FOLDER -> {
                val p = Path().apply {
                    moveTo(w * 0.14f, h * 0.30f)
                    lineTo(w * 0.40f, h * 0.30f)
                    lineTo(w * 0.50f, h * 0.40f)
                    lineTo(w * 0.86f, h * 0.40f)
                    lineTo(w * 0.86f, h * 0.78f)
                    lineTo(w * 0.14f, h * 0.78f)
                    close()
                }
                drawPath(p, tint, style = stroke)
            }
            IconKind.CHAT -> {
                val p = Path().apply {
                    moveTo(w * 0.16f, h * 0.22f)
                    lineTo(w * 0.84f, h * 0.22f)
                    lineTo(w * 0.84f, h * 0.68f)
                    lineTo(w * 0.42f, h * 0.68f)
                    lineTo(w * 0.22f, h * 0.84f)
                    lineTo(w * 0.22f, h * 0.68f)
                    lineTo(w * 0.16f, h * 0.68f)
                    close()
                }
                drawPath(p, tint, style = stroke)
            }
            IconKind.COPY -> {
                drawRoundRect(
                    tint, Offset(w * 0.34f, h * 0.18f), Size(w * 0.48f, h * 0.54f),
                    CornerRadius(w * 0.08f), style = stroke
                )
                drawRoundRect(
                    tint, Offset(w * 0.18f, h * 0.32f), Size(w * 0.48f, h * 0.50f),
                    CornerRadius(w * 0.08f), style = stroke
                )
            }
            IconKind.RETRY -> {
                drawArc(
                    color = tint,
                    startAngle = 35f,
                    sweepAngle = 290f,
                    useCenter = false,
                    topLeft = Offset(w * 0.18f, h * 0.18f),
                    size = Size(w * 0.64f, h * 0.64f),
                    style = stroke
                )
                val p = Path().apply {
                    moveTo(w * 0.72f, h * 0.16f)
                    lineTo(w * 0.84f, h * 0.34f)
                    lineTo(w * 0.64f, h * 0.36f)
                }
                drawPath(p, tint, style = stroke)
            }
            IconKind.CHEVRON_DOWN -> {
                val p = Path().apply {
                    moveTo(w * 0.24f, h * 0.38f)
                    lineTo(w * 0.5f, h * 0.64f)
                    lineTo(w * 0.76f, h * 0.38f)
                }
                drawPath(p, tint, style = stroke)
            }
            IconKind.CHEVRON_RIGHT -> {
                val p = Path().apply {
                    moveTo(w * 0.38f, h * 0.24f)
                    lineTo(w * 0.64f, h * 0.5f)
                    lineTo(w * 0.38f, h * 0.76f)
                }
                drawPath(p, tint, style = stroke)
            }
            IconKind.CLOSE -> {
                drawLine(tint, Offset(w * 0.24f, h * 0.24f), Offset(w * 0.76f, h * 0.76f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.76f, h * 0.24f), Offset(w * 0.24f, h * 0.76f), sw, StrokeCap.Round)
            }
            IconKind.CHECK -> {
                val p = Path().apply {
                    moveTo(w * 0.20f, h * 0.54f)
                    lineTo(w * 0.42f, h * 0.74f)
                    lineTo(w * 0.82f, h * 0.28f)
                }
                drawPath(p, tint, style = stroke)
            }
            IconKind.TRASH -> {
                drawLine(tint, Offset(w * 0.20f, h * 0.28f), Offset(w * 0.80f, h * 0.28f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.38f, h * 0.18f), Offset(w * 0.62f, h * 0.18f), sw, StrokeCap.Round)
                drawRoundRect(
                    tint, Offset(w * 0.28f, h * 0.28f), Size(w * 0.44f, h * 0.54f),
                    CornerRadius(w * 0.06f), style = stroke
                )
            }
            IconKind.UP -> {
                val p = Path().apply {
                    moveTo(w * 0.24f, h * 0.62f)
                    lineTo(w * 0.5f, h * 0.36f)
                    lineTo(w * 0.76f, h * 0.62f)
                }
                drawPath(p, tint, style = stroke)
            }
            IconKind.DOWN -> {
                val p = Path().apply {
                    moveTo(w * 0.24f, h * 0.38f)
                    lineTo(w * 0.5f, h * 0.64f)
                    lineTo(w * 0.76f, h * 0.38f)
                }
                drawPath(p, tint, style = stroke)
            }
            IconKind.SPARK -> {
                val p = Path().apply {
                    moveTo(w * 0.5f, h * 0.14f)
                    lineTo(w * 0.60f, h * 0.40f)
                    lineTo(w * 0.86f, h * 0.5f)
                    lineTo(w * 0.60f, h * 0.60f)
                    lineTo(w * 0.5f, h * 0.86f)
                    lineTo(w * 0.40f, h * 0.60f)
                    lineTo(w * 0.14f, h * 0.5f)
                    lineTo(w * 0.40f, h * 0.40f)
                    close()
                }
                drawPath(p, tint, style = stroke)
            }
            IconKind.KEY -> {
                drawCircle(tint, radius = w * 0.18f, center = Offset(w * 0.34f, h * 0.5f), style = stroke)
                drawLine(tint, Offset(w * 0.52f, h * 0.5f), Offset(w * 0.86f, h * 0.5f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.72f, h * 0.5f), Offset(w * 0.72f, h * 0.66f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.84f, h * 0.5f), Offset(w * 0.84f, h * 0.62f), sw, StrokeCap.Round)
            }
            IconKind.CLOCK -> {
                drawCircle(tint, radius = w * 0.34f, center = Offset(w * 0.5f, h * 0.5f), style = stroke)
                drawLine(tint, Offset(w * 0.5f, h * 0.5f), Offset(w * 0.5f, h * 0.30f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.5f, h * 0.5f), Offset(w * 0.66f, h * 0.56f), sw, StrokeCap.Round)
            }
            IconKind.MORE -> {
                drawCircle(tint, radius = w * 0.08f, center = Offset(w * 0.5f, h * 0.24f))
                drawCircle(tint, radius = w * 0.08f, center = Offset(w * 0.5f, h * 0.50f))
                drawCircle(tint, radius = w * 0.08f, center = Offset(w * 0.5f, h * 0.76f))
            }
            IconKind.MIC -> {
                drawRoundRect(
                    tint, Offset(w * 0.36f, h * 0.14f), Size(w * 0.28f, h * 0.44f),
                    CornerRadius(w * 0.14f), style = stroke
                )
                drawArc(
                    tint, 0f, 180f, false,
                    Offset(w * 0.22f, h * 0.30f), Size(w * 0.56f, h * 0.42f), style = stroke
                )
                drawLine(tint, Offset(w * 0.5f, h * 0.72f), Offset(w * 0.5f, h * 0.88f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.34f, h * 0.88f), Offset(w * 0.66f, h * 0.88f), sw, StrokeCap.Round)
            }
            IconKind.MIC_OFF -> {
                drawRoundRect(
                    tint, Offset(w * 0.36f, h * 0.14f), Size(w * 0.28f, h * 0.44f),
                    CornerRadius(w * 0.14f), style = stroke
                )
                drawLine(tint, Offset(w * 0.5f, h * 0.72f), Offset(w * 0.5f, h * 0.88f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.18f, h * 0.18f), Offset(w * 0.82f, h * 0.82f), sw, StrokeCap.Round)
            }
            IconKind.WAVE -> {
                drawLine(tint, Offset(w * 0.20f, h * 0.42f), Offset(w * 0.20f, h * 0.58f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.35f, h * 0.26f), Offset(w * 0.35f, h * 0.74f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.50f, h * 0.16f), Offset(w * 0.50f, h * 0.84f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.65f, h * 0.30f), Offset(w * 0.65f, h * 0.70f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.80f, h * 0.42f), Offset(w * 0.80f, h * 0.58f), sw, StrokeCap.Round)
            }
            IconKind.SPEAKER -> {
                val p = Path().apply {
                    moveTo(w * 0.16f, h * 0.38f)
                    lineTo(w * 0.34f, h * 0.38f)
                    lineTo(w * 0.56f, h * 0.20f)
                    lineTo(w * 0.56f, h * 0.80f)
                    lineTo(w * 0.34f, h * 0.62f)
                    lineTo(w * 0.16f, h * 0.62f)
                    close()
                }
                drawPath(p, tint, style = stroke)
                drawArc(tint, -45f, 90f, false, Offset(w * 0.58f, h * 0.34f), Size(w * 0.18f, h * 0.32f), style = stroke)
                drawArc(tint, -50f, 100f, false, Offset(w * 0.62f, h * 0.22f), Size(w * 0.26f, h * 0.56f), style = stroke)
            }
            IconKind.SPEAKER_OFF -> {
                val p = Path().apply {
                    moveTo(w * 0.16f, h * 0.38f)
                    lineTo(w * 0.34f, h * 0.38f)
                    lineTo(w * 0.56f, h * 0.20f)
                    lineTo(w * 0.56f, h * 0.80f)
                    lineTo(w * 0.34f, h * 0.62f)
                    lineTo(w * 0.16f, h * 0.62f)
                    close()
                }
                drawPath(p, tint, style = stroke)
                drawLine(tint, Offset(w * 0.66f, h * 0.36f), Offset(w * 0.88f, h * 0.64f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.88f, h * 0.36f), Offset(w * 0.66f, h * 0.64f), sw, StrokeCap.Round)
            }
            IconKind.GRID -> {
                drawRoundRect(tint, Offset(w * 0.16f, h * 0.16f), Size(w * 0.28f, h * 0.28f), CornerRadius(w * 0.06f), style = stroke)
                drawRoundRect(tint, Offset(w * 0.56f, h * 0.16f), Size(w * 0.28f, h * 0.28f), CornerRadius(w * 0.06f), style = stroke)
                drawRoundRect(tint, Offset(w * 0.16f, h * 0.56f), Size(w * 0.28f, h * 0.28f), CornerRadius(w * 0.06f), style = stroke)
                drawRoundRect(tint, Offset(w * 0.56f, h * 0.56f), Size(w * 0.28f, h * 0.28f), CornerRadius(w * 0.06f), style = stroke)
            }
            IconKind.DOC -> {
                drawRoundRect(tint, Offset(w * 0.22f, h * 0.14f), Size(w * 0.56f, h * 0.72f), CornerRadius(w * 0.08f), style = stroke)
                drawLine(tint, Offset(w * 0.34f, h * 0.36f), Offset(w * 0.66f, h * 0.36f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.34f, h * 0.52f), Offset(w * 0.66f, h * 0.52f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.34f, h * 0.68f), Offset(w * 0.54f, h * 0.68f), sw, StrokeCap.Round)
            }
            IconKind.SIDE_PANEL -> {
                drawRoundRect(tint, Offset(w * 0.14f, h * 0.18f), Size(w * 0.72f, h * 0.64f), CornerRadius(w * 0.08f), style = stroke)
                drawLine(tint, Offset(w * 0.60f, h * 0.18f), Offset(w * 0.60f, h * 0.82f), sw, StrokeCap.Round)
            }
            IconKind.THUMB_UP -> {
                val p = Path().apply {
                    moveTo(w * 0.34f, h * 0.44f)
                    lineTo(w * 0.50f, h * 0.16f)
                    lineTo(w * 0.58f, h * 0.20f)
                    lineTo(w * 0.54f, h * 0.40f)
                    lineTo(w * 0.80f, h * 0.40f)
                    lineTo(w * 0.74f, h * 0.80f)
                    lineTo(w * 0.34f, h * 0.80f)
                    close()
                }
                drawPath(p, tint, style = stroke)
                drawRoundRect(tint, Offset(w * 0.16f, h * 0.42f), Size(w * 0.16f, h * 0.38f), CornerRadius(w * 0.04f), style = stroke)
            }
            IconKind.THUMB_DOWN -> {
                val p = Path().apply {
                    moveTo(w * 0.34f, h * 0.56f)
                    lineTo(w * 0.50f, h * 0.84f)
                    lineTo(w * 0.58f, h * 0.80f)
                    lineTo(w * 0.54f, h * 0.60f)
                    lineTo(w * 0.80f, h * 0.60f)
                    lineTo(w * 0.74f, h * 0.20f)
                    lineTo(w * 0.34f, h * 0.20f)
                    close()
                }
                drawPath(p, tint, style = stroke)
                drawRoundRect(tint, Offset(w * 0.16f, h * 0.20f), Size(w * 0.16f, h * 0.38f), CornerRadius(w * 0.04f), style = stroke)
            }
            IconKind.BRANCH -> {
                drawCircle(tint, w * 0.09f, Offset(w * 0.30f, h * 0.24f), style = stroke)
                drawCircle(tint, w * 0.09f, Offset(w * 0.30f, h * 0.76f), style = stroke)
                drawCircle(tint, w * 0.09f, Offset(w * 0.72f, h * 0.34f), style = stroke)
                drawLine(tint, Offset(w * 0.30f, h * 0.33f), Offset(w * 0.30f, h * 0.67f), sw, StrokeCap.Round)
                val p = Path().apply {
                    moveTo(w * 0.30f, h * 0.60f)
                    cubicTo(w * 0.45f, h * 0.56f, w * 0.72f, h * 0.52f, w * 0.72f, h * 0.43f)
                }
                drawPath(p, tint, style = stroke)
            }
            IconKind.FILE_DIFF -> {
                drawRoundRect(tint, Offset(w * 0.20f, h * 0.14f), Size(w * 0.60f, h * 0.72f), CornerRadius(w * 0.08f), style = stroke)
                drawLine(tint, Offset(w * 0.50f, h * 0.30f), Offset(w * 0.50f, h * 0.54f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.38f, h * 0.42f), Offset(w * 0.62f, h * 0.42f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.38f, h * 0.66f), Offset(w * 0.62f, h * 0.66f), sw, StrokeCap.Round)
            }
            IconKind.TERMINAL -> {
                drawRoundRect(tint, Offset(w * 0.14f, h * 0.18f), Size(w * 0.72f, h * 0.64f), CornerRadius(w * 0.10f), style = stroke)
                val p = Path().apply {
                    moveTo(w * 0.28f, h * 0.38f)
                    lineTo(w * 0.44f, h * 0.50f)
                    lineTo(w * 0.28f, h * 0.62f)
                }
                drawPath(p, tint, style = stroke)
                drawLine(tint, Offset(w * 0.50f, h * 0.62f), Offset(w * 0.72f, h * 0.62f), sw, StrokeCap.Round)
            }
            IconKind.SERVER -> {
                drawRoundRect(tint, Offset(w * 0.16f, h * 0.18f), Size(w * 0.68f, h * 0.26f), CornerRadius(w * 0.07f), style = stroke)
                drawRoundRect(tint, Offset(w * 0.16f, h * 0.56f), Size(w * 0.68f, h * 0.26f), CornerRadius(w * 0.07f), style = stroke)
                drawCircle(tint, radius = w * 0.05f, center = Offset(w * 0.32f, h * 0.31f))
                drawCircle(tint, radius = w * 0.05f, center = Offset(w * 0.32f, h * 0.69f))
                drawLine(tint, Offset(w * 0.46f, h * 0.31f), Offset(w * 0.70f, h * 0.31f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.46f, h * 0.69f), Offset(w * 0.70f, h * 0.69f), sw, StrokeCap.Round)
            }
        }
    }
}

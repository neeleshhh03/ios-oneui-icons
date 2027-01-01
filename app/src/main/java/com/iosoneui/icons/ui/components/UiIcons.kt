package com.iosoneui.icons.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.cos
import kotlin.math.sin

enum class UiGlyph {
    SUN,
    CLOCK,
    DROPLET,
    RESET,
    PALETTE
}

@Composable
fun UiIcon(
    glyph: UiGlyph,
    color: Color,
    modifier: Modifier = Modifier,
    detail: Boolean = false,
    accent: Color = color
) {
    Canvas(modifier) {
        val u = size.minDimension
        val cx = size.width / 2f
        val cy = size.height / 2f
        val stroke = Stroke(
            width = u * 0.085f,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
        when (glyph) {
            UiGlyph.SUN -> {
                drawCircle(color = color, radius = u * 0.20f, center = Offset(cx, cy), style = stroke)
                for (i in 0 until 8) {
                    val angle = Math.toRadians(i * 45.0)
                    val dx = cos(angle).toFloat()
                    val dy = sin(angle).toFloat()
                    drawLine(
                        color = color,
                        start = Offset(cx + dx * u * 0.31f, cy + dy * u * 0.31f),
                        end = Offset(cx + dx * u * 0.42f, cy + dy * u * 0.42f),
                        strokeWidth = u * 0.08f,
                        cap = StrokeCap.Round
                    )
                }
            }
            UiGlyph.CLOCK -> {
                drawCircle(color = color, radius = u * 0.36f, center = Offset(cx, cy), style = stroke)
                drawLine(
                    color = color,
                    start = Offset(cx, cy),
                    end = Offset(cx, cy - u * 0.19f),
                    strokeWidth = u * 0.085f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = color,
                    start = Offset(cx, cy),
                    end = Offset(cx + u * 0.17f, cy + u * 0.09f),
                    strokeWidth = u * 0.085f,
                    cap = StrokeCap.Round
                )
                if (detail) {
                    drawLine(
                        color = accent,
                        start = Offset(cx, cy + u * 0.07f),
                        end = Offset(cx - u * 0.10f, cy - u * 0.22f),
                        strokeWidth = u * 0.055f,
                        cap = StrokeCap.Round
                    )
                }
            }
            UiGlyph.DROPLET -> {
                val path = Path().apply {
                    moveTo(cx, cy - u * 0.40f)
                    cubicTo(
                        cx + u * 0.28f, cy - u * 0.06f,
                        cx + u * 0.31f, cy + u * 0.30f,
                        cx, cy + u * 0.38f
                    )
                    cubicTo(
                        cx - u * 0.31f, cy + u * 0.30f,
                        cx - u * 0.28f, cy - u * 0.06f,
                        cx, cy - u * 0.40f
                    )
                    close()
                }
                drawPath(path = path, color = color)
                drawCircle(
                    color = Color.White.copy(alpha = 0.45f),
                    radius = u * 0.055f,
                    center = Offset(cx - u * 0.09f, cy + u * 0.10f)
                )
            }
            UiGlyph.RESET -> {
                val radius = u * 0.33f
                drawArc(
                    color = color,
                    startAngle = -55f,
                    sweepAngle = 285f,
                    useCenter = false,
                    topLeft = Offset(cx - radius, cy - radius),
                    size = Size(radius * 2f, radius * 2f),
                    style = stroke
                )
                val endAngle = Math.toRadians((-55.0 + 285.0))
                val ex = cx + cos(endAngle).toFloat() * radius
                val ey = cy + sin(endAngle).toFloat() * radius
                drawLine(
                    color = color,
                    start = Offset(ex, ey),
                    end = Offset(ex - u * 0.12f, ey - u * 0.02f),
                    strokeWidth = u * 0.085f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = color,
                    start = Offset(ex, ey),
                    end = Offset(ex - u * 0.02f, ey + u * 0.13f),
                    strokeWidth = u * 0.085f,
                    cap = StrokeCap.Round
                )
            }
            UiGlyph.PALETTE -> {
                drawCircle(color = color, radius = u * 0.36f, center = Offset(cx, cy), style = stroke)
                drawCircle(color = color, radius = u * 0.055f, center = Offset(cx - u * 0.15f, cy - u * 0.11f))
                drawCircle(color = color, radius = u * 0.055f, center = Offset(cx + u * 0.02f, cy - u * 0.20f))
                drawCircle(color = color, radius = u * 0.055f, center = Offset(cx + u * 0.16f, cy - u * 0.02f))
                drawCircle(color = color, radius = u * 0.045f, center = Offset(cx - u * 0.03f, cy + u * 0.14f))
            }
        }
    }
}

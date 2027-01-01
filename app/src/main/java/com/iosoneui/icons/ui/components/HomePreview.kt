package com.iosoneui.icons.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iosoneui.icons.config.StyleMode
import com.iosoneui.icons.config.StylePalette
import com.iosoneui.icons.config.ThemeConfig
import com.iosoneui.icons.core.WallpaperTone
import com.iosoneui.icons.live.LiveIconKeys
import java.time.LocalDateTime
import java.time.format.TextStyle as JavaTextStyle
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.delay

enum class SampleKind {
    PHOTOS,
    NOTES,
    FILES,
    MUSIC,
    CAMERA,
    WEATHER
}

@Composable
fun HomePreview(
    config: ThemeConfig,
    palette: StylePalette,
    state: WallpaperTone.State,
    mode: StyleMode,
    previewDark: Boolean,
    modifier: Modifier = Modifier
) {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(config.secondHand) {
        while (true) {
            val millis = System.currentTimeMillis() % 1000L
            delay((1000L - millis + 8L).coerceAtLeast(16L))
            now = LocalDateTime.now()
        }
    }

    val labelColor = if (previewDark) Color.White else Color(0xFF1F1B18)
    val labelStyle = TextStyle(
        shadow = Shadow(
            color = Color.Black.copy(alpha = if (previewDark) 0.45f else 0.14f),
            offset = Offset(0f, 1.5f),
            blurRadius = 4f
        )
    )

    BoxWithConstraints(modifier = modifier) {
        val iconSize = (maxHeight * 0.205f).coerceIn(46.dp, 66.dp)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.Top
                ) {
                    PreviewCell("Clock", labelColor, labelStyle) {
                        LiveClockIcon(now, palette, config, mode, iconSize)
                    }
                    PreviewCell("Calendar", labelColor, labelStyle) {
                        LiveCalendarIcon(now, palette, config, mode, iconSize)
                    }
                    PreviewCell("Photos", labelColor, labelStyle) {
                        SampleIcon(SampleKind.PHOTOS, mode, palette, iconSize)
                    }
                    PreviewCell("Notes", labelColor, labelStyle) {
                        SampleIcon(SampleKind.NOTES, mode, palette, iconSize)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.Top
                ) {
                    PreviewCell("Files", labelColor, labelStyle) {
                        SampleIcon(SampleKind.FILES, mode, palette, iconSize)
                    }
                    PreviewCell("Music", labelColor, labelStyle) {
                        SampleIcon(SampleKind.MUSIC, mode, palette, iconSize)
                    }
                    PreviewCell("Camera", labelColor, labelStyle) {
                        SampleIcon(SampleKind.CAMERA, mode, palette, iconSize)
                    }
                    PreviewCell("Weather", labelColor, labelStyle) {
                        SampleIcon(SampleKind.WEATHER, mode, palette, iconSize)
                    }
                }
            }
            WallpaperBadge(state, previewDark)
        }
    }
}

@Composable
private fun PreviewCell(
    label: String,
    labelColor: Color,
    labelStyle: TextStyle,
    icon: @Composable () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        icon()
        Text(
            text = label,
            color = labelColor,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            style = labelStyle
        )
    }
}

@Composable
fun WallpaperBadge(
    state: WallpaperTone.State,
    dark: Boolean,
    modifier: Modifier = Modifier
) {
    val pill = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .shadow(8.dp, pill, clip = false, ambientColor = Color.Black.copy(alpha = 0.2f), spotColor = Color.Black.copy(alpha = 0.22f))
            .clip(pill)
            .background(Color.White.copy(alpha = if (dark) 0.14f else 0.42f))
            .border(1.dp, rimBrush(), pill)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(Color(state.accentColor))
        )
        Text(
            text = String.format(
                Locale.US,
                "accent %s  ·  %s wallpaper detected",
                colorToHex(state.accentColor),
                if (state.isDark) "Dark" else "Light"
            ),
            color = if (dark) Color.White else Color(0xFF1F1B18),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

// ---------------------------------------------------------------------
// Live Clock / Calendar matching LiveIconRenderer geometry
// ---------------------------------------------------------------------

@Composable
fun LiveClockIcon(
    now: LocalDateTime,
    palette: StylePalette,
    config: ThemeConfig,
    mode: StyleMode,
    iconSize: Dp,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(iconSize * 0.27f)
    val isDefault = mode == StyleMode.DEFAULT
    val glyphColor = if (isDefault) Color(0xFF1C1C1E) else Color(palette.glyphColor)
    val accentColor = if (isDefault) Color(0xFFFF3B30) else Color(LiveIconKeys.accentColor(palette, config))

    Box(
        modifier = modifier
            .size(iconSize)
            .shadow(
                10.dp,
                shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = 0.22f),
                spotColor = Color.Black.copy(alpha = 0.26f)
            )
            .clip(shape)
    ) {
        Canvas(Modifier.fillMaxSize()) {
            if (isDefault) {
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(Color.White, Color(0xFFF0F2F5))
                    )
                )
            } else {
                drawLiquidGlassTile(palette)
            }
            val unit = min(size.width, size.height)
            val cx = size.width / 2f
            val cy = size.height / 2f
            val ringRadius = unit * 0.285f
            drawCircle(
                color = glyphColor,
                radius = ringRadius,
                center = Offset(cx, cy),
                style = Stroke(width = unit * 0.042f, cap = StrokeCap.Round)
            )
            for (i in 0 until 12) {
                val angle = Math.toRadians(i * 30.0 - 90.0)
                val r = ringRadius * 0.79f
                val major = i % 3 == 0
                drawCircle(
                    color = glyphColor,
                    radius = unit * (if (major) 0.0135f else 0.0075f),
                    center = Offset(
                        cx + cos(angle).toFloat() * r,
                        cy + sin(angle).toFloat() * r
                    )
                )
            }
            val second = now.second
            val minuteFloat = now.minute + second / 60f
            val hourFloat = (now.hour % 12) + minuteFloat / 60f

            fun hand(angleDeg: Double, length: Float, stroke: Float, color: Color, tail: Float) {
                val angle = Math.toRadians(angleDeg - 90.0)
                val ux = cos(angle).toFloat()
                val uy = sin(angle).toFloat()
                drawLine(
                    color = color,
                    start = Offset(cx - ux * unit * tail, cy - uy * unit * tail),
                    end = Offset(cx + ux * ringRadius * length, cy + uy * ringRadius * length),
                    strokeWidth = unit * stroke,
                    cap = StrokeCap.Round
                )
            }
            hand(hourFloat * 30.0, 0.52f, 0.038f, glyphColor, 0.018f)
            hand(minuteFloat * 6.0, 0.75f, 0.028f, glyphColor, 0.018f)
            if (config.secondHand) {
                hand(second * 6.0, 0.88f, 0.014f, accentColor, 0.05f)
            }
            drawCircle(glyphColor, radius = unit * 0.027f, center = Offset(cx, cy))
            drawCircle(accentColor, radius = unit * 0.011f, center = Offset(cx, cy))
        }
    }
}

@Composable
fun LiveCalendarIcon(
    now: LocalDateTime,
    palette: StylePalette,
    config: ThemeConfig,
    mode: StyleMode,
    iconSize: Dp,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(iconSize * 0.27f)
    val isDefault = mode == StyleMode.DEFAULT
    val glyphColor = if (isDefault) Color(0xFF1C1C1E) else Color(palette.glyphColor)
    val accentColor = if (isDefault) Color(0xFFFF3B30) else Color(LiveIconKeys.accentColor(palette, config))
    val locale = Locale.getDefault()
    val weekday = remember(now.dayOfWeek) {
        now.dayOfWeek.getDisplayName(JavaTextStyle.SHORT, locale)
            .trimEnd('.', ' ')
            .uppercase(locale)
    }
    val day = now.dayOfMonth.toString()
    val density = LocalDensity.current
    val weekdaySize = with(density) { (iconSize * 0.105f).toSp() }
    val daySize = with(density) { (iconSize * 0.40f).toSp() }

    Box(
        modifier = modifier
            .size(iconSize)
            .shadow(
                10.dp,
                shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = 0.22f),
                spotColor = Color.Black.copy(alpha = 0.26f)
            )
            .clip(shape)
    ) {
        Canvas(Modifier.fillMaxSize()) {
            if (isDefault) {
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(Color.White, Color(0xFFF0F2F5))
                    )
                )
            } else {
                drawLiquidGlassTile(palette)
            }
        }
        Box(Modifier.fillMaxSize()) {
            Text(
                text = weekday,
                color = accentColor,
                fontSize = weekdaySize,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.4.sp,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = iconSize * 0.19f)
            )
            Text(
                text = day,
                color = glyphColor,
                fontSize = daySize,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(y = iconSize * 0.05f)
            )
        }
    }
}

// ---------------------------------------------------------------------
// Sample app icons rendered from the active palette
// ---------------------------------------------------------------------

@Composable
fun SampleIcon(
    kind: SampleKind,
    mode: StyleMode,
    palette: StylePalette,
    iconSize: Dp,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(iconSize * 0.27f)
    Box(
        modifier = modifier
            .size(iconSize)
            .shadow(
                9.dp,
                shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = 0.22f),
                spotColor = Color.Black.copy(alpha = 0.26f)
            )
            .clip(shape)
    ) {
        Canvas(Modifier.fillMaxSize()) {
            when (mode) {
                StyleMode.DEFAULT -> {
                    drawDefaultBackground(kind)
                    drawColoredArtwork(kind)
                }
                StyleMode.DARK -> {
                    drawLiquidGlassTile(palette)
                    drawColoredArtwork(kind)
                }
                else -> {
                    drawLiquidGlassTile(palette)
                    drawMonoArtwork(kind, palette)
                }
            }
        }
    }
}

private fun DrawScope.drawLiquidGlassTile(palette: StylePalette) {
    val w = size.width
    val h = size.height
    val radius = min(w, h) * 0.30f
    val corner = CornerRadius(radius, radius)
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(
                Color(palette.tileColorTop),
                Color(palette.tileColorMid),
                Color(palette.tileColorBottom)
            ),
            start = Offset(0f, 0f),
            end = Offset(w, h)
        )
    )
    val highlight = Color(palette.highlightColor)
    if (highlight.alpha > 0f) {
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    highlight,
                    highlight.copy(alpha = highlight.alpha * 0.35f),
                    Color.Transparent
                ),
                center = Offset(w * 0.16f, h * 0.10f),
                radius = maxOf(w, h) * 0.95f
            )
        )
    }
    val rimTop = Color(palette.rimTopLeft)
    val rimBottom = Color(palette.rimBottomRight)
    if (rimTop.alpha > 0f || rimBottom.alpha > 0f) {
        val rimWidth = maxOf(1.2f, min(w, h) * 0.014f)
        val inset = rimWidth * 0.85f
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(rimTop, Color.Transparent, rimBottom),
                start = Offset(inset, inset),
                end = Offset(w - inset, h - inset)
            ),
            topLeft = Offset(inset, inset),
            size = Size(w - inset * 2f, h - inset * 2f),
            cornerRadius = CornerRadius(maxOf(0f, radius - inset), maxOf(0f, radius - inset)),
            style = Stroke(width = rimWidth)
        )
    }
    // Keep corner parameter referenced for clipping safety.
    val _corner = corner
}

private fun DrawScope.drawDefaultBackground(kind: SampleKind) {
    val w = size.width
    val h = size.height
    when (kind) {
        SampleKind.PHOTOS -> drawRect(
            brush = Brush.verticalGradient(listOf(Color.White, Color(0xFFF0F3F8)))
        )
        SampleKind.NOTES -> drawRect(color = Color(0xFFFFD60A))
        SampleKind.FILES -> {
            drawRect(color = Color(0xFF1E88E5), topLeft = Offset(0f, 0f), size = Size(w / 2f, h))
            drawRect(color = Color(0xFFE53935), topLeft = Offset(w / 2f, 0f), size = Size(w / 2f, h))
        }
        SampleKind.MUSIC -> drawRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF0E7490), Color(0xFF6D28D9), Color(0xFFF59E0B)),
                start = Offset(0f, 0f),
                end = Offset(w, h)
            )
        )
        SampleKind.CAMERA -> drawRect(
            brush = Brush.verticalGradient(listOf(Color(0xFF3B5BFF), Color(0xFF1E34CF)))
        )
        SampleKind.WEATHER -> drawRect(color = Color(0xFFC9D6E3))
    }
}

private fun DrawScope.drawColoredArtwork(kind: SampleKind) {
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val cy = h / 2f
    val u = min(w, h)
    when (kind) {
        SampleKind.PHOTOS -> {
            val colors = intArrayOf(
                0xFFFF3B30.toInt(), 0xFFFF9500.toInt(), 0xFFFFCC00.toInt(),
                0xFF34C759.toInt(), 0xFF007AFF.toInt(), 0xFFAF52DE.toInt()
            )
            for (i in 0 until 6) {
                val angle = Math.toRadians(i * 60.0 - 90.0)
                val dist = u * 0.195f
                drawCircle(
                    color = Color(colors[i]),
                    radius = u * 0.092f,
                    center = Offset(
                        cx + cos(angle).toFloat() * dist,
                        cy + sin(angle).toFloat() * dist
                    )
                )
            }
            drawCircle(Color.White, radius = u * 0.090f, center = Offset(cx, cy))
            drawCircle(Color(0xFFFF9500), radius = u * 0.044f, center = Offset(cx, cy))
        }
        SampleKind.NOTES -> {
            val half = u * 0.31f
            val diamond = Path().apply {
                moveTo(cx, cy - half)
                lineTo(cx + half, cy)
                lineTo(cx, cy + half)
                lineTo(cx - half, cy)
                close()
            }
            drawPath(diamond, color = Color(0xFF10203A))
            drawCircle(Color(0xFFFFD60A), radius = u * 0.10f, center = Offset(cx, cy))
        }
        SampleKind.FILES -> {
            val chevron = Path().apply {
                moveTo(w * 0.33f, h * 0.30f)
                lineTo(w * 0.68f, h * 0.50f)
                lineTo(w * 0.33f, h * 0.70f)
            }
            drawPath(
                chevron,
                color = Color.White,
                style = Stroke(width = u * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
        SampleKind.MUSIC -> {
            drawCircle(
                color = Color(0xFFFDE68A),
                radius = u * 0.115f,
                center = Offset(w * 0.72f, h * 0.28f)
            )
            val hills = Path().apply {
                moveTo(0f, h)
                lineTo(0f, h * 0.76f)
                lineTo(w * 0.28f, h * 0.54f)
                lineTo(w * 0.53f, h * 0.72f)
                lineTo(w * 0.78f, h * 0.50f)
                lineTo(w, h * 0.67f)
                lineTo(w, h)
                close()
            }
            drawPath(hills, color = Color(0xCC0B3B4A))
            drawCircle(Color.White.copy(alpha = 0.6f), radius = u * 0.02f, center = Offset(w * 0.16f, h * 0.18f))
            drawCircle(Color.White.copy(alpha = 0.6f), radius = u * 0.015f, center = Offset(w * 0.34f, h * 0.12f))
        }
        SampleKind.CAMERA -> {
            drawCircle(
                color = Color.White,
                radius = u * 0.21f,
                center = Offset(cx, cy),
                style = Stroke(width = u * 0.085f)
            )
            drawCircle(Color.White, radius = u * 0.065f, center = Offset(cx, cy))
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(cx - u * 0.06f, h * 0.15f),
                size = Size(u * 0.12f, u * 0.07f),
                cornerRadius = CornerRadius(u * 0.03f, u * 0.03f)
            )
        }
        SampleKind.WEATHER -> {
            // Deliberately low-contrast flat artwork.
            drawRoundRect(
                color = Color(0xFFB7C8D8),
                topLeft = Offset(w * 0.24f, h * 0.24f),
                size = Size(w * 0.52f, h * 0.52f),
                cornerRadius = CornerRadius(u * 0.16f, u * 0.16f)
            )
            drawCircle(Color(0xFFD8E3EE), radius = u * 0.115f, center = Offset(cx, cy))
        }
    }
}

private fun DrawScope.drawMonoArtwork(kind: SampleKind, palette: StylePalette) {
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val cy = h / 2f
    val u = min(w, h)
    val glyph = Color(palette.glyphColor)
    val highlight = Color(palette.glyphHighlight)
    val shadow = Color(palette.glyphShadow)
    val strokeWidth = u * 0.085f
    when (kind) {
        SampleKind.PHOTOS -> {
            for (i in 0 until 6) {
                val angle = Math.toRadians(i * 60.0 - 90.0)
                val dist = u * 0.19f
                drawCircle(
                    color = if (i % 2 == 0) glyph else highlight,
                    radius = u * 0.088f,
                    center = Offset(
                        cx + cos(angle).toFloat() * dist,
                        cy + sin(angle).toFloat() * dist
                    )
                )
            }
            drawCircle(shadow, radius = u * 0.075f, center = Offset(cx, cy))
            drawCircle(glyph, radius = u * 0.045f, center = Offset(cx, cy))
        }
        SampleKind.NOTES -> {
            val half = u * 0.31f
            val diamond = Path().apply {
                moveTo(cx, cy - half)
                lineTo(cx + half, cy)
                lineTo(cx, cy + half)
                lineTo(cx - half, cy)
                close()
            }
            drawPath(diamond, color = glyph)
            drawCircle(highlight, radius = u * 0.092f, center = Offset(cx, cy))
        }
        SampleKind.FILES -> {
            val chevron = Path().apply {
                moveTo(w * 0.33f, h * 0.30f)
                lineTo(w * 0.68f, h * 0.50f)
                lineTo(w * 0.33f, h * 0.70f)
            }
            drawPath(
                chevron,
                color = glyph,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
        SampleKind.MUSIC -> {
            drawCircle(
                color = glyph,
                radius = u * 0.13f,
                center = Offset(w * 0.40f, h * 0.66f)
            )
            drawLine(
                color = glyph,
                start = Offset(w * 0.50f, h * 0.64f),
                end = Offset(w * 0.50f, h * 0.26f),
                strokeWidth = u * 0.075f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = glyph,
                start = Offset(w * 0.50f, h * 0.26f),
                end = Offset(w * 0.72f, h * 0.36f),
                strokeWidth = u * 0.075f,
                cap = StrokeCap.Round
            )
        }
        SampleKind.CAMERA -> {
            drawCircle(
                color = glyph,
                radius = u * 0.21f,
                center = Offset(cx, cy),
                style = Stroke(width = strokeWidth)
            )
            drawCircle(highlight, radius = u * 0.065f, center = Offset(cx, cy))
            drawRoundRect(
                color = glyph,
                topLeft = Offset(cx - u * 0.06f, h * 0.15f),
                size = Size(u * 0.12f, u * 0.07f),
                cornerRadius = CornerRadius(u * 0.03f, u * 0.03f)
            )
        }
        SampleKind.WEATHER -> {
            drawCircle(glyph, radius = u * 0.17f, center = Offset(cx, cy))
            for (i in 0 until 8) {
                val angle = Math.toRadians(i * 45.0)
                val dx = cos(angle).toFloat()
                val dy = sin(angle).toFloat()
                drawLine(
                    color = glyph,
                    start = Offset(cx + dx * u * 0.26f, cy + dy * u * 0.26f),
                    end = Offset(cx + dx * u * 0.36f, cy + dy * u * 0.36f),
                    strokeWidth = u * 0.06f,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

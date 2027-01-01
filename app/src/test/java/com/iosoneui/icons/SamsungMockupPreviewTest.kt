package com.iosoneui.icons

import com.iosoneui.icons.config.StyleMode
import com.iosoneui.icons.config.StylePalette
import com.iosoneui.icons.config.StylePalettes
import com.iosoneui.icons.config.ThemeConfig
import com.iosoneui.icons.core.Argb
import com.iosoneui.icons.core.BitmapThemeRenderer
import com.iosoneui.icons.core.LiquidGlass
import com.iosoneui.icons.core.WallpaperTone
import com.iosoneui.icons.live.LiveIconKeys
import com.iosoneui.icons.live.LiveIconRenderer
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.LinearGradientPaint
import java.awt.RadialGradientPaint
import java.awt.RenderingHints
import java.awt.geom.AffineTransform
import java.awt.geom.Ellipse2D
import java.awt.geom.Line2D
import java.awt.geom.Path2D
import java.awt.geom.Point2D
import java.awt.geom.Rectangle2D
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.io.File
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM visual mockup renderer for the v2 styling pipeline.
 *
 * Uses only `java.awt` / `javax.imageio` plus the pure pixel paths of the real
 * production renderers (StylePalettes, ColorMatrices, LiquidGlass,
 * SilhouetteExtractor, BitmapThemeRenderer). No Robolectric, no new
 * dependencies, no launcher database access.
 */
class SamsungMockupPreviewTest {

    companion object {
        private const val ICON_SIZE = 192
        private const val FRAME_W = 540
        private const val FRAME_H = 1170
        private const val HEADER_H = 88
        private const val PANEL_H = HEADER_H + FRAME_H
        private const val GRID_COLS = 4
        private const val GRID_ROWS = 5
        private const val GRID_ICON = 88f
        private const val GRID_PITCH_X = 110f
        private const val GRID_PITCH_Y = 136f
        private const val GRID_LEFT = 61f
        private const val GRID_TOP = 108f
    }

    private data class MockIcon(
        val key: String,
        val label: String,
        val pixels: IntArray
    )

    private data class WallpaperTheme(
        val dark: Boolean,
        val name: String,
        val state: WallpaperTone.State,
        val panelBg: Color,
        val headerColor: Color,
        val subTextColor: Color,
        val labelColor: Color,
        val statusColor: Color
    )

    // ---------------------------------------------------------------------
    // Colour / pixel helpers
    // ---------------------------------------------------------------------

    private fun c(argb: Int): Color = Color(argb, true)

    private fun newImage(w: Int = ICON_SIZE, h: Int = ICON_SIZE): BufferedImage =
        BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)

    private fun init(g: Graphics2D) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(
            RenderingHints.KEY_TEXT_ANTIALIASING,
            RenderingHints.VALUE_TEXT_ANTIALIAS_ON
        )
        g.setRenderingHint(
            RenderingHints.KEY_STROKE_CONTROL,
            RenderingHints.VALUE_STROKE_PURE
        )
        g.setRenderingHint(
            RenderingHints.KEY_RENDERING,
            RenderingHints.VALUE_RENDER_QUALITY
        )
        g.setRenderingHint(
            RenderingHints.KEY_INTERPOLATION,
            RenderingHints.VALUE_INTERPOLATION_BILINEAR
        )
    }

    private fun imageToPixels(img: BufferedImage): IntArray {
        val w = img.width
        val h = img.height
        val out = IntArray(w * h)
        img.getRGB(0, 0, w, h, out, 0, w)
        return out
    }

    private fun pixelsToImage(pixels: IntArray, w: Int, h: Int): BufferedImage {
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
        img.setRGB(0, 0, w, h, pixels, 0, w)
        return img
    }

    /** One UI-style superellipse (squircle) alpha mask, 2x2 supersampled. */
    private fun squircleMask(size: Int = ICON_SIZE, exponent: Float = 4.5f): IntArray {
        val out = IntArray(size * size)
        for (y in 0 until size) {
            for (x in 0 until size) {
                var accum = 0f
                for (sy in 0..1) {
                    for (sx in 0..1) {
                        val px = (x + (sx + 0.5f) / 2f) / size
                        val py = (y + (sy + 0.5f) / 2f) / size
                        val dx = (px - 0.5f) * 2f
                        val dy = (py - 0.5f) * 2f
                        val r = abs(dx).pow(exponent) + abs(dy).pow(exponent)
                        val inside = when {
                            r <= 0.96f -> 1f
                            r >= 1.04f -> 0f
                            else -> (1.04f - r) / 0.08f
                        }
                        accum += inside
                    }
                }
                val a = (accum / 4f * 255f).roundToInt().coerceIn(0, 255)
                out[y * size + x] = a shl 24
            }
        }
        return out
    }

    private fun applyMask(pixels: IntArray, mask: IntArray): IntArray {
        val out = IntArray(pixels.size)
        for (i in pixels.indices) {
            val p = pixels[i]
            val a = Argb.alpha(p) * Argb.alpha(mask[i]) / 255
            out[i] = (a shl 24) or (p and 0x00FFFFFF)
        }
        return out
    }

    private fun squirclePath(size: Float, exponent: Float = 4.5f): Path2D.Float {
        val path = Path2D.Float()
        val steps = 180
        for (i in 0 until steps) {
            val t = 2.0 * Math.PI * i / steps
            val ct = cos(t)
            val st = sin(t)
            val x = (if (ct >= 0) 1.0 else -1.0) * abs(ct).pow(2.0 / exponent)
            val y = (if (st >= 0) 1.0 else -1.0) * abs(st).pow(2.0 / exponent)
            val px = (size / 2f) * (1f + x.toFloat())
            val py = (size / 2f) * (1f + y.toFloat())
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.closePath()
        return path
    }

    // ---------------------------------------------------------------------
    // Dummy icon sources (every edge case from the v2 extractor checklist)
    // ---------------------------------------------------------------------

    private fun buildDummyIcons(): List<MockIcon> {
        val mask = squircleMask()
        val icons = ArrayList<MockIcon>()

        // 1. Multi-color vibrant glyph on white tile (shaped squircle).
        run {
            val img = newImage()
            val g = img.createGraphics()
            init(g)
            g.paint = LinearGradientPaint(
                0f, 0f, 0f, ICON_SIZE.toFloat(),
                floatArrayOf(0f, 1f),
                arrayOf(c(0xFFFFFFFF.toInt()), c(0xFFF0F3F8.toInt()))
            )
            g.fillRect(0, 0, ICON_SIZE, ICON_SIZE)
            val colors = intArrayOf(
                0xFFFF3B30.toInt(), 0xFFFF9500.toInt(), 0xFFFFCC00.toInt(),
                0xFF34C759.toInt(), 0xFF007AFF.toInt(), 0xFFAF52DE.toInt()
            )
            val cx = 96f
            val cy = 96f
            for (i in 0 until 6) {
                val ang = Math.toRadians(i * 60.0 - 90.0)
                val px = cx + cos(ang).toFloat() * 34f
                val py = cy + sin(ang).toFloat() * 34f
                val at = AffineTransform.getTranslateInstance(px.toDouble(), py.toDouble())
                at.rotate(ang + Math.PI / 2.0)
                g.color = c(colors[i])
                g.fill(at.createTransformedShape(Ellipse2D.Float(-17f, -27f, 34f, 54f)))
            }
            g.color = c(0xFFFFFFFF.toInt())
            g.fill(Ellipse2D.Float(cx - 15f, cy - 15f, 30f, 30f))
            g.color = c(0xFFFF9500.toInt())
            g.fill(Ellipse2D.Float(cx - 7f, cy - 7f, 14f, 14f))
            g.dispose()
            icons += MockIcon(
                "multiColorOnWhite",
                "Photos",
                applyMask(imageToPixels(img), mask)
            )
        }

        // 2. Bold dark/colored logo on solid bright background (opaque full-bleed).
        run {
            val img = newImage()
            val g = img.createGraphics()
            init(g)
            g.color = c(0xFFFFD60A.toInt())
            g.fillRect(0, 0, ICON_SIZE, ICON_SIZE)
            val diamond = Path2D.Float()
            diamond.moveTo(96f, 38f)
            diamond.lineTo(154f, 96f)
            diamond.lineTo(96f, 154f)
            diamond.lineTo(38f, 96f)
            diamond.closePath()
            g.color = c(0xFF10203A.toInt())
            g.fill(diamond)
            g.color = c(0xFFFFD60A.toInt())
            g.fill(Ellipse2D.Float(78f, 78f, 36f, 36f))
            g.dispose()
            icons += MockIcon("boldDarkLogoBright", "Notes", imageToPixels(img))
        }

        // 3. Corner-heavy inverted-style icon (Gallery-like case), opaque.
        run {
            val img = newImage()
            val g = img.createGraphics()
            init(g)
            g.color = c(0xFFF8F8FA.toInt())
            g.fillRect(0, 0, ICON_SIZE, ICON_SIZE)
            val corners = intArrayOf(
                0xFF1E88E5.toInt(), 0xFFE53935.toInt(),
                0xFF43A047.toInt(), 0xFFFB8C00.toInt()
            )
            val r = 106f
            g.color = c(corners[0])
            g.fill(Ellipse2D.Float(-r, -r, r * 2f, r * 2f))
            g.color = c(corners[1])
            g.fill(Ellipse2D.Float(ICON_SIZE - r, -r, r * 2f, r * 2f))
            g.color = c(corners[2])
            g.fill(Ellipse2D.Float(-r, ICON_SIZE - r, r * 2f, r * 2f))
            g.color = c(corners[3])
            g.fill(Ellipse2D.Float(ICON_SIZE - r, ICON_SIZE - r, r * 2f, r * 2f))
            g.color = c(0xFFFFFFFF.toInt())
            g.fill(Ellipse2D.Float(96f - 32f, 96f - 32f, 64f, 64f))
            g.color = c(0xFF1E88E5.toInt())
            g.fill(Ellipse2D.Float(96f - 17f, 96f - 17f, 34f, 34f))
            g.dispose()
            icons += MockIcon("cornerHeavyGallery", "Gallery", imageToPixels(img))
        }

        // 4. Half-split two-tone icon (HMA-OSS-like case), opaque.
        run {
            val img = newImage()
            val g = img.createGraphics()
            init(g)
            g.color = c(0xFF1E88E5.toInt())
            g.fillRect(0, 0, ICON_SIZE / 2, ICON_SIZE)
            g.color = c(0xFFE53935.toInt())
            g.fillRect(ICON_SIZE / 2, 0, ICON_SIZE / 2, ICON_SIZE)
            g.color = c(0xFFFFFFFF.toInt())
            g.stroke = BasicStroke(14f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            val chevron = Path2D.Float()
            chevron.moveTo(64f, 58f)
            chevron.lineTo(132f, 96f)
            chevron.lineTo(64f, 134f)
            g.draw(chevron)
            g.dispose()
            icons += MockIcon("halfSplitTwoTone", "Files", imageToPixels(img))
        }

        // 5. Thin-stroke monochrome glyph on transparent background.
        run {
            val img = newImage()
            val g = img.createGraphics()
            init(g)
            g.color = c(0xFF3E4A5A.toInt())
            g.stroke = BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            g.draw(Ellipse2D.Float(46f, 46f, 100f, 100f))
            g.draw(Ellipse2D.Float(78f, 78f, 36f, 36f))
            g.draw(Line2D.Float(96f, 20f, 96f, 46f))
            g.draw(Line2D.Float(157f, 96f, 176f, 96f))
            g.dispose()
            icons += MockIcon("thinStrokeTransparent", "Maps", imageToPixels(img))
        }

        // 6. Low-contrast flat icon, opaque.
        run {
            val img = newImage()
            val g = img.createGraphics()
            init(g)
            g.color = c(0xFFC9D6E3.toInt())
            g.fillRect(0, 0, ICON_SIZE, ICON_SIZE)
            g.color = c(0xFFB7C8D8.toInt())
            g.fill(RoundRectangle2D.Float(46f, 46f, 100f, 100f, 30f, 30f))
            g.color = c(0xFFD8E3EE.toInt())
            g.fill(Ellipse2D.Float(74f, 74f, 44f, 44f))
            g.dispose()
            icons += MockIcon("lowContrastFlat", "Weather", imageToPixels(img))
        }

        // 7. Full-bleed illustrated / gradient icon, opaque.
        run {
            val img = newImage()
            val g = img.createGraphics()
            init(g)
            g.paint = LinearGradientPaint(
                0f, 0f, ICON_SIZE.toFloat(), ICON_SIZE.toFloat(),
                floatArrayOf(0f, 0.52f, 1f),
                arrayOf(c(0xFF0E7490.toInt()), c(0xFF6D28D9.toInt()), c(0xFFF59E0B.toInt()))
            )
            g.fillRect(0, 0, ICON_SIZE, ICON_SIZE)
            g.color = c(0xFFFDE68A.toInt())
            g.fill(Ellipse2D.Float(118f, 30f, 46f, 46f))
            val hills = Path2D.Float()
            hills.moveTo(0f, 192f)
            hills.lineTo(0f, 146f)
            hills.lineTo(54f, 104f)
            hills.lineTo(102f, 138f)
            hills.lineTo(150f, 96f)
            hills.lineTo(192f, 128f)
            hills.lineTo(192f, 192f)
            hills.closePath()
            g.color = c(0xCC0B3B4A.toInt())
            g.fill(hills)
            g.color = c(0x99FFFFFF.toInt())
            g.fill(Ellipse2D.Float(30f, 34f, 7f, 7f))
            g.fill(Ellipse2D.Float(64f, 22f, 5f, 5f))
            g.dispose()
            icons += MockIcon("fullBleedGradient", "Music", imageToPixels(img))
        }

        // 8. Solid saturated color tile + white glyph (shaped squircle).
        run {
            val img = newImage()
            val g = img.createGraphics()
            init(g)
            g.paint = LinearGradientPaint(
                0f, 0f, 0f, ICON_SIZE.toFloat(),
                floatArrayOf(0f, 1f),
                arrayOf(c(0xFF3B5BFF.toInt()), c(0xFF1E34CF.toInt()))
            )
            g.fillRect(0, 0, ICON_SIZE, ICON_SIZE)
            g.color = c(0xFFFFFFFF.toInt())
            g.stroke = BasicStroke(16f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            g.draw(Ellipse2D.Float(56f, 56f, 80f, 80f))
            g.fill(Ellipse2D.Float(84f, 84f, 24f, 24f))
            g.fill(RoundRectangle2D.Float(86f, 40f, 20f, 20f, 6f, 6f))
            g.dispose()
            icons += MockIcon(
                "solidSaturatedWhiteGlyph",
                "Camera",
                applyMask(imageToPixels(img), mask)
            )
        }

        return icons
    }

    /** Optional custom PNGs from `test_icons/` (project root or app module). */
    private fun loadCustomIcons(root: File): List<MockIcon> {
        val dirs = listOf(
            File(root, "test_icons"),
            File(root, "app/test_icons"),
            File("test_icons"),
            File("../test_icons")
        )
        val dir = dirs.firstOrNull { it.isDirectory } ?: return emptyList()
        val files = dir.listFiles { f -> f.isFile && f.name.lowercase().endsWith(".png") }
            ?.sortedBy { it.name.lowercase() }
            ?: return emptyList()
        val result = ArrayList<MockIcon>()
        for (file in files) {
            val src = try {
                ImageIO.read(file)
            } catch (_: Throwable) {
                null
            } ?: continue
            val scaled = newImage(ICON_SIZE, ICON_SIZE)
            val g = scaled.createGraphics()
            init(g)
            val scale = min(
                ICON_SIZE.toFloat() / src.width,
                ICON_SIZE.toFloat() / src.height
            )
            val dw = (src.width * scale).roundToInt().coerceAtLeast(1)
            val dh = (src.height * scale).roundToInt().coerceAtLeast(1)
            val dx = (ICON_SIZE - dw) / 2
            val dy = (ICON_SIZE - dh) / 2
            g.drawImage(src, dx, dy, dw, dh, null)
            g.dispose()
            val label = file.nameWithoutExtension
                .replace('_', ' ')
                .replace('-', ' ')
                .take(14)
            result += MockIcon("custom:${file.name}", label, imageToPixels(scaled))
        }
        return result
    }

    // ---------------------------------------------------------------------
    // Real v2 styling
    // ---------------------------------------------------------------------

    private fun styleIcon(icon: MockIcon, palette: StylePalette): BufferedImage {
        val out = BitmapThemeRenderer.renderPixels(
            icon.pixels,
            ICON_SIZE,
            ICON_SIZE,
            palette
        )
        return pixelsToImage(out, ICON_SIZE, ICON_SIZE)
    }

    private fun renderFolderIcon(
        palette: StylePalette,
        previews: List<BufferedImage>
    ): BufferedImage {
        val size = ICON_SIZE
        val mask = squircleMask(size)
        val bg = LiquidGlass.renderGlassBackground(
            mask = mask,
            width = size,
            height = size,
            palette = palette,
            includeRim = true
        )
        val img = pixelsToImage(bg, size, size)
        val g = img.createGraphics()
        init(g)
        if (Argb.alpha(palette.tileColor) == 0 && Argb.alpha(palette.tileColorTop) == 0) {
            g.color = Color(255, 255, 255, 44)
            g.fill(squirclePath(size.toFloat()))
        }
        if (previews.isNotEmpty()) {
            val child = (size * 0.40f).roundToInt()
            val gap = (size * 0.07f).roundToInt()
            val count = min(2, previews.size)
            val totalW = child * count + gap * (count - 1)
            val startX = (size - totalW) / 2
            val startY = (size - child) / 2
            for (i in 0 until count) {
                g.drawImage(
                    previews[i],
                    startX + i * (child + gap),
                    startY,
                    child,
                    child,
                    null
                )
            }
        }
        g.dispose()
        return img
    }

    // ---------------------------------------------------------------------
    // Live Clock / Calendar matching LiveIconRenderer geometry
    // ---------------------------------------------------------------------

    private fun renderLiveIcon(
        kind: LiveIconRenderer.Kind,
        palette: StylePalette,
        config: ThemeConfig,
        now: LocalDateTime
    ): BufferedImage {
        val size = ICON_SIZE
        val mask = squircleMask(size)
        val bg = LiquidGlass.renderGlassBackground(
            mask = mask,
            width = size,
            height = size,
            palette = palette,
            includeRim = true
        )
        val img = pixelsToImage(bg, size, size)
        val g = img.createGraphics()
        init(g)
        val accent = LiveIconKeys.accentColor(palette, config)
        when (kind) {
            LiveIconRenderer.Kind.CLOCK -> drawClockFace(g, size, size, palette, config, now, accent)
            LiveIconRenderer.Kind.CALENDAR -> drawCalendarFace(g, size, size, palette, config, now, accent)
        }
        g.dispose()
        return img
    }

    private fun drawClockFace(
        g: Graphics2D,
        width: Int,
        height: Int,
        palette: StylePalette,
        config: ThemeConfig,
        now: LocalDateTime,
        accent: Int
    ) {
        val cx = width / 2f
        val cy = height / 2f
        val unit = min(width, height).toFloat()
        val glyph = c(palette.glyphColor)

        val ringRadius = unit * 0.285f
        g.color = glyph
        g.stroke = BasicStroke(
            unit * 0.042f,
            BasicStroke.CAP_ROUND,
            BasicStroke.JOIN_ROUND
        )
        g.draw(
            Ellipse2D.Float(
                cx - ringRadius, cy - ringRadius,
                ringRadius * 2f, ringRadius * 2f
            )
        )

        for (i in 0 until 12) {
            val angle = Math.toRadians((i * 30.0) - 90.0)
            val r = ringRadius * 0.79f
            val px = cx + cos(angle).toFloat() * r
            val py = cy + sin(angle).toFloat() * r
            val major = i % 3 == 0
            val dotR = unit * (if (major) 0.0135f else 0.0075f)
            g.color = glyph
            g.fill(Ellipse2D.Float(px - dotR, py - dotR, dotR * 2f, dotR * 2f))
        }

        val second = now.second
        val minuteFloat = now.minute + second / 60f
        val hourFloat = (now.hour % 12) + minuteFloat / 60f

        // Hour hand
        val hourAngle = Math.toRadians((hourFloat * 30f - 90f).toDouble())
        val hourLen = ringRadius * 0.52f
        g.color = glyph
        g.stroke = BasicStroke(unit * 0.038f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        g.draw(
            Line2D.Float(
                cx - cos(hourAngle).toFloat() * unit * 0.018f,
                cy - sin(hourAngle).toFloat() * unit * 0.018f,
                cx + cos(hourAngle).toFloat() * hourLen,
                cy + sin(hourAngle).toFloat() * hourLen
            )
        )

        // Minute hand
        val minuteAngle = Math.toRadians((minuteFloat * 6f - 90f).toDouble())
        val minuteLen = ringRadius * 0.75f
        g.stroke = BasicStroke(unit * 0.028f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        g.draw(
            Line2D.Float(
                cx - cos(minuteAngle).toFloat() * unit * 0.018f,
                cy - sin(minuteAngle).toFloat() * unit * 0.018f,
                cx + cos(minuteAngle).toFloat() * minuteLen,
                cy + sin(minuteAngle).toFloat() * minuteLen
            )
        )

        if (config.secondHand) {
            val secondAngle = Math.toRadians((second * 6f - 90f).toDouble())
            val secondLen = ringRadius * 0.88f
            g.color = c(accent)
            g.stroke = BasicStroke(unit * 0.014f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            g.draw(
                Line2D.Float(
                    cx - cos(secondAngle).toFloat() * unit * 0.05f,
                    cy - sin(secondAngle).toFloat() * unit * 0.05f,
                    cx + cos(secondAngle).toFloat() * secondLen,
                    cy + sin(secondAngle).toFloat() * secondLen
                )
            )
        }

        g.color = glyph
        g.fill(Ellipse2D.Float(cx - unit * 0.027f, cy - unit * 0.027f, unit * 0.054f, unit * 0.054f))
        g.color = c(accent)
        g.fill(Ellipse2D.Float(cx - unit * 0.011f, cy - unit * 0.011f, unit * 0.022f, unit * 0.022f))
    }

    private fun drawCalendarFace(
        g: Graphics2D,
        width: Int,
        height: Int,
        palette: StylePalette,
        config: ThemeConfig,
        now: LocalDateTime,
        accent: Int
    ) {
        @Suppress("UNUSED_VARIABLE")
        val unusedConfig = config
        val cx = width / 2f
        val cy = height / 2f
        val unit = min(width, height).toFloat()
        val locale = Locale.getDefault()
        val weekday = now.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
            .trimEnd('.', ' ')
            .uppercase(locale)
        val day = now.dayOfMonth.toString()
        val shadow = if (palette.darkStyle) Color(0, 0, 0, 102) else Color(255, 255, 255, 51)

        drawFittedText(
            g = g,
            text = weekday,
            cx = cx,
            centerY = cy - unit * 0.140f,
            color = c(accent),
            maxSize = unit * 0.105f,
            maxWidth = unit * 0.58f,
            shadow = shadow,
            shadowOffset = unit * 0.008f
        )
        val dayShadow = if (palette.darkStyle) Color(0, 0, 0, 85) else Color(255, 255, 255, 46)
        drawFittedText(
            g = g,
            text = day,
            cx = cx,
            centerY = cy + unit * 0.09f,
            color = c(palette.glyphColor),
            maxSize = unit * 0.40f,
            maxWidth = unit * 0.58f,
            shadow = dayShadow,
            shadowOffset = unit * 0.012f
        )
    }

    private fun drawFittedText(
        g: Graphics2D,
        text: String,
        cx: Float,
        centerY: Float,
        color: Color,
        maxSize: Float,
        maxWidth: Float,
        shadow: Color,
        shadowOffset: Float
    ) {
        var size = maxSize
        g.font = Font(Font.SANS_SERIF, Font.BOLD, max(6, size.roundToInt()))
        var fm = g.fontMetrics
        var textWidth = fm.stringWidth(text).toFloat()
        if (textWidth > maxWidth && textWidth > 0f) {
            size *= maxWidth / textWidth
            g.font = Font(Font.SANS_SERIF, Font.BOLD, max(6, size.roundToInt()))
            fm = g.fontMetrics
            textWidth = fm.stringWidth(text).toFloat()
        }
        val x = cx - textWidth / 2f
        // AWT font ascent is positive (Canvas uses a negative ascent).
        val baseline = centerY + (fm.ascent - fm.descent) / 2f
        g.color = shadow
        g.drawString(text, x, baseline + shadowOffset)
        g.color = color
        g.drawString(text, x, baseline)
    }

    // ---------------------------------------------------------------------
    // Wallpapers
    // ---------------------------------------------------------------------

    private fun darkTheme(): WallpaperTheme {
        val state = WallpaperTone.buildState(
            primary = 0xFF0B3B3E.toInt(),
            secondary = 0xFFF2A03A.toInt(),
            tertiary = 0xFF1E6B6E.toInt(),
            wallpaperId = 101,
            now = 1_000L
        )
        return WallpaperTheme(
            dark = true,
            name = "dark teal/amber",
            state = state,
            panelBg = c(0xFF10171B.toInt()),
            headerColor = c(0xFFF2F6F8.toInt()),
            subTextColor = c(0xFFB3C2C8.toInt()),
            labelColor = c(0xFFFFFFFF.toInt()),
            statusColor = c(0xFFFFFFFF.toInt())
        )
    }

    private fun lightTheme(): WallpaperTheme {
        val state = WallpaperTone.buildState(
            primary = 0xFFF7EEE4.toInt(),
            secondary = 0xFF7FB8EA.toInt(),
            tertiary = 0xFFE7B3D8.toInt(),
            wallpaperId = 202,
            now = 1_000L
        )
        return WallpaperTheme(
            dark = false,
            name = "bright pastel",
            state = state,
            panelBg = c(0xFFFBF7F2.toInt()),
            headerColor = c(0xFF211C18.toInt()),
            subTextColor = c(0xFF6B625B.toInt()),
            labelColor = c(0xFF221E1A.toInt()),
            statusColor = c(0xFF221E1A.toInt())
        )
    }

    private fun drawWallpaper(
        g: Graphics2D,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        theme: WallpaperTheme
    ) {
        val oldClip = g.clip
        g.clip(Rectangle2D.Float(x, y, w, h))
        if (theme.dark) {
            g.paint = LinearGradientPaint(
                x, y, x + w, y + h,
                floatArrayOf(0f, 0.48f, 1f),
                arrayOf(
                    c(0xFF04262A.toInt()),
                    c(0xFF0B3B3E.toInt()),
                    c(0xFF123C44.toInt())
                )
            )
            g.fill(Rectangle2D.Float(x, y, w, h))

            // Teal glow, top-left.
            g.paint = RadialGradientPaint(
                Point2D.Float(x + w * 0.18f, y + h * 0.16f),
                w * 0.8f,
                floatArrayOf(0f, 0.5f, 1f),
                arrayOf(
                    c(0x6639C6B4.toInt()),
                    c(0x2239C6B4.toInt()),
                    c(0x0039C6B4.toInt())
                )
            )
            g.fill(Rectangle2D.Float(x, y, w, h))

            // Amber glow, lower right.
            g.paint = RadialGradientPaint(
                Point2D.Float(x + w * 0.82f, y + h * 0.66f),
                h * 0.42f,
                floatArrayOf(0f, 0.45f, 1f),
                arrayOf(
                    c(0xDDF2A03A.toInt()),
                    c(0x66D9842A.toInt()),
                    c(0x00D9842A.toInt())
                )
            )
            g.fill(Rectangle2D.Float(x, y, w, h))

            // Small warm highlight near the bottom.
            g.paint = RadialGradientPaint(
                Point2D.Float(x + w * 0.25f, y + h * 0.92f),
                h * 0.22f,
                floatArrayOf(0f, 1f),
                arrayOf(c(0x55E8A13C.toInt()), c(0x00E8A13C.toInt()))
            )
            g.fill(Rectangle2D.Float(x, y, w, h))
        } else {
            g.paint = LinearGradientPaint(
                x, y, x, y + h,
                floatArrayOf(0f, 0.5f, 1f),
                arrayOf(
                    c(0xFFFDF5EE.toInt()),
                    c(0xFFF6F0F8.toInt()),
                    c(0xFFEBF5FD.toInt())
                )
            )
            g.fill(Rectangle2D.Float(x, y, w, h))

            g.paint = RadialGradientPaint(
                Point2D.Float(x + w * 0.18f, y + h * 0.16f),
                w * 0.72f,
                floatArrayOf(0f, 1f),
                arrayOf(c(0x99FBCFE8.toInt()), c(0x00FBCFE8.toInt()))
            )
            g.fill(Rectangle2D.Float(x, y, w, h))

            g.paint = RadialGradientPaint(
                Point2D.Float(x + w * 0.86f, y + h * 0.48f),
                w * 0.78f,
                floatArrayOf(0f, 1f),
                arrayOf(c(0x99BFDBFE.toInt()), c(0x00BFDBFE.toInt()))
            )
            g.fill(Rectangle2D.Float(x, y, w, h))

            g.paint = RadialGradientPaint(
                Point2D.Float(x + w * 0.22f, y + h * 0.82f),
                w * 0.74f,
                floatArrayOf(0f, 1f),
                arrayOf(c(0x88DDD6FE.toInt()), c(0x00DDD6FE.toInt()))
            )
            g.fill(Rectangle2D.Float(x, y, w, h))

            g.paint = RadialGradientPaint(
                Point2D.Float(x + w * 0.72f, y + h * 0.94f),
                w * 0.5f,
                floatArrayOf(0f, 1f),
                arrayOf(c(0x88FED7AA.toInt()), c(0x00FED7AA.toInt()))
            )
            g.fill(Rectangle2D.Float(x, y, w, h))
        }
        g.clip = oldClip
    }

    // ---------------------------------------------------------------------
    // Phone mockup frame
    // ---------------------------------------------------------------------

    private fun renderModePanel(
        mode: StyleMode,
        theme: WallpaperTheme,
        icons: List<MockIcon>,
        now: LocalDateTime
    ): BufferedImage {
        val config = ThemeConfig(mode = mode)
        val palette = StylePalettes.resolve(config, wallpaper = theme.state)
        val styled = icons.map { styleIcon(it, palette) }
        val labels = icons.map { it.label }
        val clock = renderLiveIcon(LiveIconRenderer.Kind.CLOCK, palette, config, now)
        val calendar = renderLiveIcon(LiveIconRenderer.Kind.CALENDAR, palette, config, now)
        val folderPreviews = listOf(
            styled[0],
            styled[3 % styled.size]
        )
        val folder = renderFolderIcon(palette, folderPreviews)

        val panel = newImage(FRAME_W, PANEL_H)
        val pg = panel.createGraphics()
        init(pg)
        pg.color = theme.panelBg
        pg.fillRect(0, 0, FRAME_W, PANEL_H)

        // Header: mode name + extracted wallpaper stats.
        pg.color = theme.headerColor
        pg.font = Font(Font.SANS_SERIF, Font.BOLD, 27)
        pg.drawString(mode.displayName, 26f, 36f)
        pg.color = theme.subTextColor
        pg.font = Font(Font.SANS_SERIF, Font.PLAIN, 14)
        val stats = String.format(
            Locale.US,
            "accent #%06X   lum %.3f   %s   glass %.2f",
            theme.state.accentColor and 0xFFFFFF,
            theme.state.luminance,
            if (theme.state.isDark) "dark" else "light",
            theme.state.suggestedGlassAlpha
        )
        pg.drawString(stats, 26f, 64f)
        pg.dispose()

        val phone = newImage(FRAME_W, FRAME_H)
        val g = phone.createGraphics()
        init(g)
        drawPhone(g, palette, config, theme, styled, labels, clock, calendar, folder)
        g.dispose()

        val out = newImage(FRAME_W, PANEL_H)
        val og = out.createGraphics()
        init(og)
        og.drawImage(panel, 0, 0, null)
        og.drawImage(phone, 0, HEADER_H, null)
        og.dispose()
        return out
    }

    private fun drawPhone(
        g: Graphics2D,
        palette: StylePalette,
        config: ThemeConfig,
        theme: WallpaperTheme,
        icons: List<BufferedImage>,
        labels: List<String>,
        clock: BufferedImage,
        calendar: BufferedImage,
        folder: BufferedImage
    ) {
        // Drop shadow + body bezel.
        g.color = Color(0, 0, 0, 80)
        g.fill(RoundRectangle2D.Float(16f, 16f, 512f, 1148f, 64f, 64f))
        g.color = c(0xFF08080A.toInt())
        g.fill(RoundRectangle2D.Float(10f, 8f, 520f, 1156f, 66f, 66f))
        g.stroke = BasicStroke(2f)
        g.color = c(0xFF34363C.toInt())
        g.draw(RoundRectangle2D.Float(10f, 8f, 520f, 1156f, 66f, 66f))

        val screen = RoundRectangle2D.Float(22f, 20f, 496f, 1130f, 52f, 52f)
        val oldClip = g.clip
        g.clip(screen)

        drawWallpaper(g, 22f, 20f, 496f, 1130f, theme)

        // Status bar.
        val status = theme.statusColor
        g.color = status
        g.font = Font(Font.SANS_SERIF, Font.BOLD, 20)
        g.drawString("9:41", 54f, 54f)
        drawStatusIcons(g, status)

        // Punch-hole camera.
        g.color = Color(0, 0, 0, 255)
        g.fill(Ellipse2D.Float(270f - 7.5f, 46f - 7.5f, 15f, 15f))
        g.stroke = BasicStroke(1.2f)
        g.color = Color(255, 255, 255, 34)
        g.draw(Ellipse2D.Float(270f - 7.5f, 46f - 7.5f, 15f, 15f))

        // 4x5 app grid.
        val cellCount = GRID_COLS * GRID_ROWS
        for (cell in 0 until cellCount) {
            val col = cell % GRID_COLS
            val row = cell / GRID_COLS
            val left = GRID_LEFT + col * GRID_PITCH_X
            val top = GRID_TOP + row * GRID_PITCH_Y
            val cx = left + GRID_ICON / 2f
            val img: BufferedImage
            val label: String
            when (cell) {
                0 -> {
                    img = folder
                    label = "Folder"
                }
                1 -> {
                    img = clock
                    label = "Clock"
                }
                2 -> {
                    img = calendar
                    label = "Calendar"
                }
                else -> {
                    val idx = (cell - 3) % icons.size
                    img = icons[idx]
                    label = labels[idx]
                }
            }
            g.drawImage(img, left.toInt(), top.toInt(), GRID_ICON.toInt(), GRID_ICON.toInt(), null)
            g.font = Font(Font.SANS_SERIF, Font.PLAIN, 13)
            val fm = g.fontMetrics
            val tw = fm.stringWidth(label).toFloat()
            val tx = cx - tw / 2f
            val baseline = top + GRID_ICON + 22f
            g.color = if (theme.dark) Color(0, 0, 0, 160) else Color(0, 0, 0, 48)
            g.drawString(label, tx, baseline + 1f)
            g.color = theme.labelColor
            g.drawString(label, tx, baseline)
        }

        // Subtle search bar.
        val bar = RoundRectangle2D.Float(92f, 788f, 356f, 44f, 44f, 44f)
        g.color = if (theme.dark) Color(255, 255, 255, 34) else Color(255, 255, 255, 135)
        g.fill(bar)
        g.stroke = BasicStroke(1f)
        g.color = if (theme.dark) Color(255, 255, 255, 44) else Color(0, 0, 0, 26)
        g.draw(bar)
        val searchColor = if (theme.dark) Color(255, 255, 255, 155) else Color(40, 36, 32, 150)
        g.color = searchColor
        g.stroke = BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        g.draw(Ellipse2D.Float(112f, 802f, 12f, 12f))
        g.draw(Line2D.Float(121.5f, 811.5f, 127f, 817f))
        g.font = Font(Font.SANS_SERIF, Font.PLAIN, 14)
        g.drawString("Search", 138f, 816f)

        // Dock with 4 icons over a translucent glass pill.
        val dock = RoundRectangle2D.Float(44f, 880f, 452f, 148f, 48f, 48f)
        g.color = if (theme.dark) Color(255, 255, 255, 30) else Color(255, 255, 255, 125)
        g.fill(dock)
        g.stroke = BasicStroke(1f)
        g.color = if (theme.dark) Color(255, 255, 255, 38) else Color(0, 0, 0, 24)
        g.draw(dock)
        val dockSize = 84
        val dockGap = 24
        val totalDockW = 4 * dockSize + 3 * dockGap
        val dockStartX = 270f - totalDockW / 2f
        val dockTop = 880f + (148f - dockSize) / 2f
        val dockIndices = intArrayOf(7, 0, 1, 3)
        for (i in 0 until 4) {
            val img = icons[dockIndices[i] % icons.size]
            g.drawImage(
                img,
                (dockStartX + i * (dockSize + dockGap)).toInt(),
                dockTop.toInt(),
                dockSize,
                dockSize,
                null
            )
        }

        // Gesture bar.
        g.color = if (theme.dark) Color(255, 255, 255, 205) else Color(34, 30, 26, 185)
        g.fill(RoundRectangle2D.Float(180f, 1098f, 180f, 6f, 6f, 6f))

        g.clip = oldClip

        // Screen edge highlight.
        g.stroke = BasicStroke(1.5f)
        g.color = Color(255, 255, 255, 30)
        g.draw(screen)
    }

    private fun drawStatusIcons(g: Graphics2D, color: Color) {
        // Signal bars.
        g.color = color
        for (i in 0 until 4) {
            val bh = 4f + i * 3.5f
            val bx = 388f + i * 6f
            val by = 54f - bh
            g.fill(RoundRectangle2D.Float(bx, by, 4.2f, bh, 1.4f, 1.4f))
        }
        // Wi-Fi arcs.
        g.stroke = BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        g.color = color
        g.draw(java.awt.geom.Arc2D.Float(424f, 38f, 30f, 30f, 40f, 100f, java.awt.geom.Arc2D.OPEN))
        g.draw(java.awt.geom.Arc2D.Float(429f, 43f, 20f, 20f, 40f, 100f, java.awt.geom.Arc2D.OPEN))
        g.fill(Ellipse2D.Float(437f, 51f, 4f, 4f))
        // Battery.
        g.stroke = BasicStroke(1.6f)
        g.draw(RoundRectangle2D.Float(464f, 40f, 28f, 14f, 4f, 4f))
        g.fill(RoundRectangle2D.Float(466f, 42f, 16f, 10f, 2.5f, 2.5f))
        g.fill(RoundRectangle2D.Float(493f, 44f, 2.4f, 6f, 1f, 1f))
    }

    // ---------------------------------------------------------------------
    // Montage + files
    // ---------------------------------------------------------------------

    private fun composeMontage(
        panels: List<BufferedImage>,
        theme: WallpaperTheme
    ): BufferedImage {
        val pad = 28
        val gap = 20
        val panelW = FRAME_W
        val panelH = PANEL_H
        val width = pad * 2 + panelW * panels.size + gap * (panels.size - 1)
        val height = pad * 2 + panelH
        val out = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        val g = out.createGraphics()
        init(g)
        g.color = theme.panelBg
        g.fillRect(0, 0, width, height)
        for ((i, panel) in panels.withIndex()) {
            g.drawImage(panel, pad + i * (panelW + gap), pad, null)
        }
        g.dispose()
        return out
    }

    private fun projectRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (true) {
            if (File(dir, "settings.gradle.kts").isFile) return dir
            val parent = dir.parentFile ?: return File("").absoluteFile
            dir = parent
        }
    }

    @Test
    fun generateSamsungMockups() {
        System.setProperty("java.awt.headless", "true")
        val root = projectRoot()
        val outDir = File(root, "build/reports/samsung_mockup")
        assertTrue("Cannot create output dir: $outDir", outDir.exists() || outDir.mkdirs())

        val icons = buildDummyIcons() + loadCustomIcons(root)
        assertTrue("Expected at least 8 dummy icons", icons.size >= 8)

        // Friday, 1 January 2027, 10:30:15.
        val now = LocalDateTime.of(2027, 1, 1, 10, 30, 15)
        val themes = listOf(darkTheme(), lightTheme())

        val written = ArrayList<File>()
        for (theme in themes) {
            val panels = StyleMode.entries.map { mode ->
                renderModePanel(mode, theme, icons, now)
            }

            // Individual per-mode mockups.
            for ((i, mode) in StyleMode.entries.withIndex()) {
                val fileName = if (theme.dark) "${mode.id}.png" else "${mode.id}_light.png"
                val file = File(outDir, fileName)
                ImageIO.write(panels[i], "png", file)
                written += file
            }

            // Side-by-side montage of all 7 modes.
            val montage = composeMontage(panels, theme)
            val montageName = if (theme.dark) {
                "all_modes_dark_wallpaper.png"
            } else {
                "all_modes_light_wallpaper.png"
            }
            val montageFile = File(outDir, montageName)
            ImageIO.write(montage, "png", montageFile)
            written += montageFile
        }

        for (file in written) {
            assertTrue("Missing or empty output: ${file.absolutePath}", file.isFile && file.length() > 0L)
            println("MOCKUP: ${file.absolutePath}")
        }
        assertTrue("Expected at least 9 PNGs", written.size >= 9)
    }
}

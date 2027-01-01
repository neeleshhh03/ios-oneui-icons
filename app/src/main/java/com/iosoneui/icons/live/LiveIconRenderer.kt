package com.iosoneui.icons.live

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.LruCache
import com.iosoneui.icons.config.StylePalette
import com.iosoneui.icons.config.StylePalettes
import com.iosoneui.icons.config.ThemeConfig
import com.iosoneui.icons.core.LiquidGlass
import com.iosoneui.icons.core.SilhouetteExtractor
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Renders themed, real-time Clock and Calendar live icons.
 *
 * The base bitmap from LiveIconManager is used only as the native shape alpha
 * mask (so One UI's mask/inset/padding are preserved exactly). The tile is
 * rendered by [LiquidGlass] (3-stop glass, specular wash, mask-edge rim); the
 * clock/calendar face is drawn on top in the palette's glyph / accent colors.
 */
object LiveIconRenderer {
    enum class Kind { CLOCK, CALENDAR }

    private const val BG_CACHE_KB = 8 * 1024
    private const val FACE_CACHE_KB = 4 * 1024

    private val backgroundCache = object : LruCache<String, Bitmap>(BG_CACHE_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int = max(1, value.byteCount / 1024)
    }
    private val faceCache = object : LruCache<String, Bitmap>(FACE_CACHE_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int = max(1, value.byteCount / 1024)
    }

    fun clearCaches() {
        backgroundCache.evictAll()
        faceCache.evictAll()
    }

    fun render(
        base: Bitmap,
        kind: Kind,
        now: LocalDateTime,
        config: ThemeConfig,
        palette: StylePalette
    ): Bitmap? {
        if (base.width <= 0 || base.height <= 0) return null
        return try {
            val w = base.width
            val h = base.height
            val maskHash = alphaHash(base)
            val accent = LiveIconKeys.accentColor(palette, config)
            val bgKey = LiveIconKeys.backgroundKey(maskHash, w, h, palette)
            val faceLabel = LiveIconKeys.faceLabel(kind, now, config)
            val faceKey = LiveIconKeys.faceKey(bgKey, kind, now, config, palette)
            faceCache.get(faceKey)?.let { return it }

            val background = backgroundCache.get(bgKey) ?: buildBackground(base, bgKey, palette).also {
                backgroundCache.put(bgKey, it)
            }
            val out = background.copy(Bitmap.Config.ARGB_8888, true) ?: return null
            val canvas = Canvas(out)
            when (kind) {
                Kind.CLOCK -> drawClock(canvas, w, h, palette, config, now, accent)
                Kind.CALENDAR -> drawCalendar(canvas, w, h, palette, config, now, accent)
            }
            faceCache.put(faceKey, out)
            out
        } catch (_: Throwable) {
            null
        }
    }

    private fun alphaHash(bitmap: Bitmap): Long {
        val normalized = normalizedMaskPixels(bitmap)
        return SilhouetteExtractor.hashPixels(normalized)
    }

    /**
     * Extracts the native shape mask from the base bitmap's alpha channel.
     * The base may be a previously themed raster whose interior alpha equals
     * the glass opacity; normalize by the maximum alpha so the native mask is
     * always fully opaque and only its geometry/antialiasing is preserved.
     */
    private fun normalizedMaskPixels(bitmap: Bitmap): IntArray {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        var maxAlpha = 0
        for (p in pixels) {
            val a = (p ushr 24) and 0xFF
            if (a > maxAlpha) maxAlpha = a
        }
        if (maxAlpha <= 0) {
            for (i in pixels.indices) pixels[i] = 0
            return pixels
        }
        val scale = 255f / maxAlpha
        for (i in pixels.indices) {
            val a = (pixels[i] ushr 24) and 0xFF
            val na = if (a == 0) 0 else (a * scale + 0.5f).toInt().coerceIn(0, 255)
            pixels[i] = na shl 24
        }
        return pixels
    }

    private fun buildBackground(base: Bitmap, key: String, palette: StylePalette): Bitmap {
        val w = base.width
        val h = base.height
        val maskPixels = normalizedMaskPixels(base)
        // Same Liquid Glass stack as adaptive/bitmap icons: 3-stop tile,
        // top-left specular wash and a diagonal rim hugging the real native
        // mask edge via a distance transform.
        val pixels = LiquidGlass.renderGlassBackground(
            mask = maskPixels,
            width = w,
            height = h,
            palette = palette,
            includeRim = true
        )
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun drawClock(
        canvas: Canvas,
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
        val glyph = palette.glyphColor

        val ringRadius = unit * 0.285f
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = unit * 0.042f
            strokeCap = Paint.Cap.ROUND
            color = glyph
        }
        canvas.drawCircle(cx, cy, ringRadius, ringPaint)

        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = glyph
        }
        for (i in 0 until 12) {
            val angle = Math.toRadians((i * 30.0) - 90.0)
            val r = ringRadius * 0.79f
            val px = cx + cos(angle).toFloat() * r
            val py = cy + sin(angle).toFloat() * r
            val major = i % 3 == 0
            canvas.drawCircle(px, py, unit * (if (major) 0.0135f else 0.0075f), dotPaint)
        }

        val second = now.second
        val minuteFloat = now.minute + second / 60f
        val hourFloat = (now.hour % 12) + minuteFloat / 60f

        val handPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            color = glyph
        }

        // Hour hand
        val hourAngle = Math.toRadians((hourFloat * 30f - 90f).toDouble())
        val hourLen = ringRadius * 0.52f
        handPaint.strokeWidth = unit * 0.038f
        canvas.drawLine(
            cx - cos(hourAngle).toFloat() * unit * 0.018f,
            cy - sin(hourAngle).toFloat() * unit * 0.018f,
            cx + cos(hourAngle).toFloat() * hourLen,
            cy + sin(hourAngle).toFloat() * hourLen,
            handPaint
        )

        // Minute hand
        val minuteAngle = Math.toRadians((minuteFloat * 6f - 90f).toDouble())
        val minuteLen = ringRadius * 0.75f
        handPaint.strokeWidth = unit * 0.028f
        canvas.drawLine(
            cx - cos(minuteAngle).toFloat() * unit * 0.018f,
            cy - sin(minuteAngle).toFloat() * unit * 0.018f,
            cx + cos(minuteAngle).toFloat() * minuteLen,
            cy + sin(minuteAngle).toFloat() * minuteLen,
            handPaint
        )

        // Optional second hand
        if (config.secondHand) {
            val secondAngle = Math.toRadians((second * 6f - 90f).toDouble())
            val secondLen = ringRadius * 0.88f
            val secPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                color = accent
                strokeWidth = unit * 0.014f
            }
            canvas.drawLine(
                cx - cos(secondAngle).toFloat() * unit * 0.05f,
                cy - sin(secondAngle).toFloat() * unit * 0.05f,
                cx + cos(secondAngle).toFloat() * secondLen,
                cy + sin(secondAngle).toFloat() * secondLen,
                secPaint
            )
        }

        // Center cap
        val capPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = glyph
        }
        canvas.drawCircle(cx, cy, unit * 0.027f, capPaint)
        val pinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = accent
        }
        canvas.drawCircle(cx, cy, unit * 0.011f, pinPaint)
    }

    private fun drawCalendar(
        canvas: Canvas,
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
        val locale = Locale.getDefault()
        val weekday = now.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
            .trimEnd('.', ' ')
            .uppercase(locale)
        val day = now.dayOfMonth.toString()

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        // Weekday label in the wallpaper/tint accent hue with a subtle
        // shadow for crisp contrast on both light and dark glass.
        textPaint.color = accent
        textPaint.textSize = unit * 0.105f
        textPaint.letterSpacing = 0.04f
        val weekCenterY = cy - unit * 0.140f
        val weekMaxWidth = unit * 0.58f
        val weekWidth = textPaint.measureText(weekday)
        if (weekWidth > weekMaxWidth && weekWidth > 0f) {
            textPaint.textSize *= weekMaxWidth / weekWidth
        }
        val weekFm = textPaint.fontMetrics
        val weekBaseline = weekCenterY - (weekFm.ascent + weekFm.descent) / 2f
        val shadowPaint = Paint(textPaint).apply {
            color = if (palette.darkStyle) 0x66000000 else 0x33FFFFFF
            letterSpacing = textPaint.letterSpacing
            textSize = textPaint.textSize
        }
        canvas.drawText(weekday, cx, weekBaseline + unit * 0.008f, shadowPaint)
        canvas.drawText(weekday, cx, weekBaseline, textPaint)

        // Day number in the bright/dark main glyph color.
        textPaint.color = palette.glyphColor
        textPaint.letterSpacing = 0f
        textPaint.textSize = unit * 0.40f
        val dayMaxWidth = unit * 0.58f
        val dayWidth = textPaint.measureText(day)
        if (dayWidth > dayMaxWidth && dayWidth > 0f) {
            textPaint.textSize *= dayMaxWidth / dayWidth
        }
        val dayFm = textPaint.fontMetrics
        val dayCenterY = cy + unit * 0.09f
        val dayBaseline = dayCenterY - (dayFm.ascent + dayFm.descent) / 2f
        shadowPaint.color = if (palette.darkStyle) 0x55000000 else 0x2EFFFFFF
        shadowPaint.textSize = textPaint.textSize
        canvas.drawText(day, cx, dayBaseline + unit * 0.012f, shadowPaint)
        canvas.drawText(day, cx, dayBaseline, textPaint)
    }
}

/**
 * Pure cache-key helpers shared by [LiveIconRenderer] and local JVM tests.
 * Kept outside the renderer object so tests can verify Clock/Calendar cache
 * invalidation without constructing Android bitmaps or LRU caches.
 */
internal object LiveIconKeys {
    fun backgroundKey(
        maskHash: Long,
        width: Int,
        height: Int,
        palette: StylePalette
    ): String = "$maskHash:${width}x$height:${palette.mode.id}:" +
        "${palette.tileColorTop}:${palette.tileColorMid}:${palette.tileColorBottom}:" +
        "${palette.rimTopLeft}:${palette.rimBottomRight}:${palette.highlightColor}"

    fun faceLabel(
        kind: LiveIconRenderer.Kind,
        now: LocalDateTime,
        config: ThemeConfig
    ): String = when (kind) {
        LiveIconRenderer.Kind.CLOCK -> if (config.secondHand) {
            "c:${now.year}-${now.monthValue}-${now.dayOfMonth}-${now.hour}-${now.minute}-${now.second}"
        } else {
            "c:${now.year}-${now.monthValue}-${now.dayOfMonth}-${now.hour}-${now.minute}"
        }
        LiveIconRenderer.Kind.CALENDAR -> "d:${now.toLocalDate()}:${Locale.getDefault()}"
    }

    fun faceKey(
        backgroundKey: String,
        kind: LiveIconRenderer.Kind,
        now: LocalDateTime,
        config: ThemeConfig,
        palette: StylePalette
    ): String = "$backgroundKey|${faceLabel(kind, now, config)}|${accentColor(palette, config)}"

    /** Weekday / second-hand accent: wallpaper auto-accent or manual tint. */
    fun accentColor(palette: StylePalette, config: ThemeConfig): Int {
        val base = palette.accentColor.takeIf { it != 0 } ?: config.tintColor
        val lum = StylePalettes.relativeLuminance(base)
        return if (palette.darkStyle) {
            when {
                lum < 0.30f -> StylePalettes.lighten(base, 0.52f)
                lum > 0.82f -> base
                else -> base
            }
        } else {
            when {
                lum > 0.62f -> StylePalettes.darken(base, 0.34f)
                lum < 0.18f -> StylePalettes.lighten(base, 0.14f)
                else -> base
            }
        }
    }
}

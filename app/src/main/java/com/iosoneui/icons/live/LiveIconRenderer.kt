package com.iosoneui.icons.live

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.Typeface
import android.util.LruCache
import com.iosoneui.icons.config.StylePalette
import com.iosoneui.icons.config.StylePalettes
import com.iosoneui.icons.config.ThemeConfig
import com.iosoneui.icons.core.SilhouetteExtractor
import com.iosoneui.icons.core.TileDrawable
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
 * mask (so One UI's mask/inset/padding are preserved exactly). The tile is our
 * frosted [TileDrawable]; the clock/calendar face is drawn on top in the
 * palette's glyph / accent colors.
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
            val accent = secondHandColor(palette, config)
            val bgKey = "$maskHash:${w}x$h:${palette.mode.id}:${palette.tileColor}:${palette.tileColorTop}:" +
                "${palette.rimColor}:${palette.highlightColor}:${palette.glyphColor}"
            val faceLabel = when (kind) {
                Kind.CLOCK -> if (config.secondHand) {
                    "c:${now.year}-${now.monthValue}-${now.dayOfMonth}-${now.hour}-${now.minute}-${now.second}"
                } else {
                    "c:${now.year}-${now.monthValue}-${now.dayOfMonth}-${now.hour}-${now.minute}"
                }
                Kind.CALENDAR -> "d:${now.toLocalDate()}:${Locale.getDefault()}"
            }
            val faceKey = "$bgKey|$faceLabel|$accent"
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
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val tile = TileDrawable(palette)
        tile.setBounds(0, 0, w, h)
        tile.draw(canvas)
        // Clip the tile to the native icon shape carried by the base bitmap's
        // normalized alpha channel.
        val mask = Bitmap.createBitmap(
            normalizedMaskPixels(base), w, h, Bitmap.Config.ARGB_8888
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        canvas.drawBitmap(mask, Rect(0, 0, w, h), Rect(0, 0, w, h), paint)
        paint.xfermode = null
        mask.recycle()
        return out
    }

    private fun secondHandColor(palette: StylePalette, config: ThemeConfig): Int {
        val accent = config.tintColor
        return if (palette.darkStyle) {
            if (StylePalettes.relativeLuminance(accent) < 0.28f) {
                StylePalettes.lighten(accent, 0.48f)
            } else {
                accent
            }
        } else {
            StylePalettes.darken(accent, 0.10f)
        }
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

        // Weekday label in the accent hue.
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
        canvas.drawText(weekday, cx, weekCenterY - (weekFm.ascent + weekFm.descent) / 2f, textPaint)

        // Day number in the main glyph color.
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
        canvas.drawText(day, cx, dayCenterY - (dayFm.ascent + dayFm.descent) / 2f, textPaint)
    }
}

package com.iosoneui.icons.core

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import com.iosoneui.icons.config.StylePalette
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Shared iOS 26 Liquid Glass primitives used by [TileDrawable],
 * [BitmapThemeRenderer] and the live Clock / Calendar renderer.
 *
 * The same visual stack is generated in two ways:
 *  - Canvas gradient/shader drawing for adaptive background layers;
 *  - per-pixel compositing ([tileArgb], [rimArgb], [renderGlassBackground])
 *    for native-mask rasters so the diagonal rim hugs the launcher's real
 *    squircle edge via a distance transform of the mask alpha.
 */
object LiquidGlass {
    const val GLOW_CX = 0.16f
    const val GLOW_CY = 0.10f
    const val GLOW_RADIUS = 0.95f
    const val GLOW_MID_POS = 0.58f
    const val GLOW_MID_ALPHA = 0.35f

    private const val DIAGONAL_WEIGHT = 0.58f

    /** Draws the full 3-stop tile + top-left specular wash + diagonal rim. */
    fun drawTile(
        canvas: Canvas,
        bounds: Rect,
        palette: StylePalette,
        selfAlpha: Int,
        fillPaint: Paint,
        strokePaint: Paint,
        colorFilter: ColorFilter?
    ) {
        if (bounds.isEmpty) return
        val left = bounds.left.toFloat()
        val top = bounds.top.toFloat()
        val right = bounds.right.toFloat()
        val bottom = bounds.bottom.toFloat()
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        val scale = selfAlpha.coerceIn(0, 255) / 255f

        // 1. Smooth 3-stop vertical/diagonal glass base.
        val topColor = scaled(palette.tileColorTop, scale)
        val midColor = scaled(palette.tileColorMid, scale)
        val bottomColor = scaled(palette.tileColorBottom, scale)
        fillPaint.shader = LinearGradient(
            left, top, right, bottom,
            intArrayOf(topColor, midColor, bottomColor),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        fillPaint.colorFilter = colorFilter
        canvas.drawRect(bounds, fillPaint)

        // 2. Soft top-left radial specular wash (continuous, no hard cut-off).
        val highlight = scaled(palette.highlightColor, scale)
        if (Argb.alpha(highlight) > 0) {
            val hi = highlight
            val hiMid = withScaledAlpha(highlight, GLOW_MID_ALPHA)
            val radius = max(1f, max(w, h) * GLOW_RADIUS)
            fillPaint.shader = RadialGradient(
                left + w * GLOW_CX,
                top + h * GLOW_CY,
                radius,
                intArrayOf(hi, hiMid, Argb.TRANSPARENT),
                floatArrayOf(0f, GLOW_MID_POS, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(bounds, fillPaint)
        }
        fillPaint.shader = null

        // 3. Diagonal hairline rim: TL highlight -> transparent mid -> BR bounce.
        val rimTop = scaled(palette.rimTopLeft, scale)
        val rimBottom = scaled(palette.rimBottomRight, scale)
        if (Argb.alpha(rimTop) > 0 || Argb.alpha(rimBottom) > 0) {
            val strokeWidth = max(1f, min(w, h) * 0.014f)
            strokePaint.strokeWidth = strokeWidth
            strokePaint.colorFilter = colorFilter
            val inset = strokeWidth * 0.85f
            val radius = min(w, h) * 0.24f
            strokePaint.shader = LinearGradient(
                left + inset, top + inset,
                right - inset, bottom - inset,
                intArrayOf(rimTop, Argb.TRANSPARENT, rimBottom),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(
                left + inset, top + inset, right - inset, bottom - inset,
                radius, radius, strokePaint
            )
            strokePaint.shader = null
        }
    }

    /**
     * Pixel version of the tile stack at (x, y). Returns a straight-ARGB
     * color including the tile palette alpha plus source-over specular glow.
     */
    fun tileArgb(palette: StylePalette, x: Int, y: Int, width: Int, height: Int): Int {
        val w = max(1, width - 1).toFloat()
        val h = max(1, height - 1).toFloat()
        val xn = (x / w).coerceIn(0f, 1f)
        val yn = (y / h).coerceIn(0f, 1f)
        val t = gradientPosition(xn, yn, w, h)
        val base = when {
            t <= 0.5f -> mixArgb(palette.tileColorTop, palette.tileColorMid, t * 2f)
            else -> mixArgb(palette.tileColorMid, palette.tileColorBottom, (t - 0.5f) * 2f)
        }
        val highlight = palette.highlightColor
        val hiA = Argb.alpha(highlight)
        if (hiA <= 0) return base
        val cx = GLOW_CX * width
        val cy = GLOW_CY * height
        val radius = max(1f, max(width, height) * GLOW_RADIUS)
        val d = hypot(x - cx, y - cy) / radius
        val factor = when {
            d >= 1f -> 0f
            d <= GLOW_MID_POS -> 1f - (1f - GLOW_MID_ALPHA) * (d / GLOW_MID_POS)
            else -> GLOW_MID_ALPHA *
                (1f - (d - GLOW_MID_POS) / (1f - GLOW_MID_POS))
        }
        if (factor <= 0f) return base
        val glow = withScaledAlpha(highlight, factor)
        return compositeOver(base, glow)
    }

    /**
     * Pixel version of the diagonal rim color (without the edge distance
     * falloff). Alpha fades to transparent at the diagonal midpoint.
     */
    fun rimArgb(palette: StylePalette, x: Int, y: Int, width: Int, height: Int): Int {
        val w = max(1, width - 1).toFloat()
        val h = max(1, height - 1).toFloat()
        val xn = (x / w).coerceIn(0f, 1f)
        val yn = (y / h).coerceIn(0f, 1f)
        val t = gradientPosition(xn, yn, w, h)
        val source: Int
        val factor: Float
        if (t <= 0.5f) {
            source = palette.rimTopLeft
            factor = 1f - t / 0.5f
        } else {
            source = palette.rimBottomRight
            factor = (t - 0.5f) / 0.5f
        }
        if (factor <= 0f) return 0
        return withScaledAlpha(source, factor)
    }

    /**
     * Distance (in pixels) from each pixel to the nearest transparent/edge
     * pixel of the native icon mask. Transparent pixels get distance 0, pixels
     * touching the bitmap frame also report distance 1 so full-bleed square
     * icons still get a rim.
     *
     * [mask] entries use their alpha channel (ARGB pixels are accepted).
     */
    fun edgeDistance(
        mask: IntArray,
        width: Int,
        height: Int,
        alphaThreshold: Int = 32
    ): FloatArray {
        val n = width * height
        val dist = FloatArray(n) { i ->
            val x = i % width
            val y = i / width
            val alpha = (mask[i] ushr 24) and 0xFF
            if (alpha <= alphaThreshold) {
                0f
            } else {
                // Baseline distance to the outside of the bitmap frame. This
                // also acts as a seed for full-opaque icons.
                minOf(x + 1, y + 1, width - x, height - y).toFloat()
            }
        }
        val diagonal = 1.4142135f

        // Forward pass.
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                val i = row + x
                val a = (mask[i] ushr 24) and 0xFF
                if (a <= alphaThreshold) continue
                var d = dist[i]
                if (x > 0) {
                    val cand = dist[i - 1] + 1f
                    if (cand < d) d = cand
                }
                if (y > 0) {
                    val up = i - width
                    val candUp = dist[up] + 1f
                    if (candUp < d) d = candUp
                    if (x > 0) {
                        val cand = dist[up - 1] + diagonal
                        if (cand < d) d = cand
                    }
                    if (x < width - 1) {
                        val cand = dist[up + 1] + diagonal
                        if (cand < d) d = cand
                    }
                }
                dist[i] = d
            }
        }

        // Backward pass.
        for (y in height - 1 downTo 0) {
            val row = y * width
            for (x in width - 1 downTo 0) {
                val i = row + x
                val a = (mask[i] ushr 24) and 0xFF
                if (a <= alphaThreshold) continue
                var d = dist[i]
                if (x < width - 1) {
                    val cand = dist[i + 1] + 1f
                    if (cand < d) d = cand
                }
                if (y < height - 1) {
                    val down = i + width
                    val candDown = dist[down] + 1f
                    if (candDown < d) d = candDown
                    if (x > 0) {
                        val cand = dist[down - 1] + diagonal
                        if (cand < d) d = cand
                    }
                    if (x < width - 1) {
                        val cand = dist[down + 1] + diagonal
                        if (cand < d) d = cand
                    }
                }
                dist[i] = d
            }
        }
        return dist
    }

    /**
     * Renders the full Liquid Glass background (3-stop tile + top-left glow +
     * diagonal rim computed from the real native mask alpha edge) into an ARGB
     * pixel array. The mask shape alpha is applied to the final output alpha.
     *
     * [mask] is an ARGB array whose alpha channel is the native icon shape
     * (opaque interior, transparent outside/anti-aliased edge).
     */
    fun renderGlassBackground(
        mask: IntArray,
        width: Int,
        height: Int,
        palette: StylePalette,
        includeRim: Boolean = true
    ): IntArray {
        val n = width * height
        val out = IntArray(n)
        val dist = if (includeRim) edgeDistance(mask, width, height) else null
        val rimWidth = max(1.1f, min(width, height) * 0.013f)
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                val i = row + x
                val shapeA = (mask[i] ushr 24) and 0xFF
                if (shapeA == 0) continue
                var color = tileArgb(palette, x, y, width, height)
                if (includeRim && dist != null) {
                    val d = dist[i]
                    if (d < rimWidth) {
                        val strength = 1f - smoothstep(0f, rimWidth, d)
                        val rim = rimArgb(palette, x, y, width, height)
                        val rimA = Argb.alpha(rim)
                        if (rimA > 0 && strength > 0f) {
                            val scaledRim = withScaledAlpha(rim, strength)
                            color = compositeOver(color, scaledRim)
                        }
                    }
                }
                val colorA = Argb.alpha(color)
                val finalA = ((colorA * shapeA + 127) / 255).coerceIn(0, 255)
                out[i] = (finalA shl 24) or (color and 0x00FFFFFF)
            }
        }
        return out
    }

    /**
     * Composites the diagonal mask-edge rim on top of already rendered pixels.
     * Useful when a glyph/foreground covers the full native shape (for example
     * raster fallbacks) so the rim still hugs the real mask edge.
     */
    fun applyRim(
        colors: IntArray,
        mask: IntArray,
        width: Int,
        height: Int,
        palette: StylePalette
    ) {
        val dist = edgeDistance(mask, width, height)
        val rimWidth = max(1.1f, min(width, height) * 0.013f)
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                val i = row + x
                val shapeA = (mask[i] ushr 24) and 0xFF
                if (shapeA == 0) continue
                val d = dist[i]
                if (d >= rimWidth) continue
                val strength = 1f - smoothstep(0f, rimWidth, d)
                if (strength <= 0f) continue
                val rim = rimArgb(palette, x, y, width, height)
                if (Argb.alpha(rim) <= 0) continue
                val scaled = withScaledAlpha(rim, strength * (shapeA / 255f))
                if (Argb.alpha(scaled) <= 0) continue
                colors[i] = compositeOver(colors[i], scaled)
            }
        }
    }

    /** Source-over composite of two straight-ARGB colors. */
    fun compositeOver(dst: Int, src: Int): Int {
        val sa = (src ushr 24) and 0xFF
        if (sa == 0) return dst
        if (sa == 255) return src
        val da = (dst ushr 24) and 0xFF
        if (da == 0) return (sa shl 24) or (src and 0x00FFFFFF)
        val sA = sa / 255f
        val dA = da / 255f
        val invS = 1f - sA
        val outA = sA + dA * invS
        if (outA <= 0.0001f) return 0
        val r = ((Argb.red(src) * sA + Argb.red(dst) * dA * invS) / outA)
            .roundToInt().coerceIn(0, 255)
        val g = ((Argb.green(src) * sA + Argb.green(dst) * dA * invS) / outA)
            .roundToInt().coerceIn(0, 255)
        val b = ((Argb.blue(src) * sA + Argb.blue(dst) * dA * invS) / outA)
            .roundToInt().coerceIn(0, 255)
        val a = (outA * 255f).roundToInt().coerceIn(0, 255)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun withScaledAlpha(color: Int, factor: Float): Int {
        val a = (Argb.alpha(color) * factor.coerceIn(0f, 1f)).roundToInt().coerceIn(0, 255)
        return (a shl 24) or (color and 0x00FFFFFF)
    }

    private fun gradientPosition(xn: Float, yn: Float, w: Float, h: Float): Float {
        // Projection onto the diagonal from top-left to bottom-right. For
        // square icons this is simply (xn + yn) / 2 with a slight vertical bias.
        val denom = w * w + h * h
        if (denom <= 0f) return (xn * (1f - DIAGONAL_WEIGHT) + yn * DIAGONAL_WEIGHT)
        val projected = (xn * w * w + yn * h * h) / denom
        return (projected * 0.90f + yn * 0.10f).coerceIn(0f, 1f)
    }

    private fun mixArgb(a: Int, b: Int, f: Float): Int {
        val t = f.coerceIn(0f, 1f)
        val aa = Argb.alpha(a)
        val ba = Argb.alpha(b)
        val alpha = (aa * (1f - t) + ba * t).roundToInt().coerceIn(0, 255)
        val r = (Argb.red(a) * (1f - t) + Argb.red(b) * t).roundToInt().coerceIn(0, 255)
        val g = (Argb.green(a) * (1f - t) + Argb.green(b) * t).roundToInt().coerceIn(0, 255)
        val bl = (Argb.blue(a) * (1f - t) + Argb.blue(b) * t).roundToInt().coerceIn(0, 255)
        return (alpha shl 24) or (r shl 16) or (g shl 8) or bl
    }

    private fun scaled(color: Int, factor: Float): Int = withScaledAlpha(color, factor)

    fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        if (edge1 <= edge0) return if (x >= edge1) 1f else 0f
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}

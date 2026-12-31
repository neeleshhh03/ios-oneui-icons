package com.iosoneui.icons.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.Drawable
import com.iosoneui.icons.config.StylePalettes
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Extracts a clean monochrome glyph silhouette from adaptive icon layers.
 *
 * Strategy:
 *  1. If the layer already has sparse alpha (normal foreground artwork), the
 *     alpha channel itself is the silhouette.
 *  2. If the layer is a solid blob (full-bleed bitmap/photo/background), the
 *     dominant background color is estimated and pixels differing from it are
 *     kept. A luminance-based Otsu-like fallback guarantees we never return a
 *     solid rectangle.
 */
object SilhouetteExtractor {
    const val RENDER_SIZE = 192

    private const val ALPHA_VISIBLE = 16
    private const val ALPHA_OPAQUE = 200

    /** Hash of rendered pixels, used for cache keys. */
    fun hashPixels(pixels: IntArray): Long {
        var h = -3750763034362895579L // FNV-1a offset basis
        for (p in pixels) {
            h = h xor (p.toLong() and 0xFFFFFFFFL)
            h *= 1099511628211L
        }
        return h
    }

    fun renderToPixels(drawable: Drawable?, context: Context?, size: Int = RENDER_SIZE): IntArray {
        val w = size
        val h = size
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        if (drawable != null) {
            val canvas = Canvas(bitmap)
            val clone = DrawableUtils.clone(drawable, context)
            if (clone != null) {
                clone.setBounds(0, 0, w, h)
                clone.draw(canvas)
            } else {
                val old = Rect(drawable.bounds)
                try {
                    drawable.setBounds(0, 0, w, h)
                    drawable.draw(canvas)
                } finally {
                    drawable.setBounds(old)
                }
            }
        }
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        bitmap.recycle()
        return pixels
    }

    /**
     * Silhouette for an AdaptiveIconDrawable foreground layer (transparent
     * canvas with the artwork on top).
     */
    fun foregroundMask(pixels: IntArray, width: Int, height: Int): IntArray {
        val n = width * height
        val alpha = IntArray(n)
        var visible = 0
        var opaque = 0
        for (i in 0 until n) {
            val a = (pixels[i] ushr 24) and 0xFF
            alpha[i] = a
            if (a > ALPHA_VISIBLE) visible++
            if (a > ALPHA_OPAQUE) opaque++
        }
        if (visible == 0) return alpha
        val coverage = opaque.toFloat() / n
        // Normal foregrounds have sparse artwork or transparent margins.
        if (coverage in 0.004f..0.60f) return alpha
        val background = dominantColor(pixels, alpha, width, height, preferEdges = true)
        return blobMask(pixels, alpha, width, height, background)
    }

    /**
     * Silhouette for a fully rasterized icon bitmap (background + foreground
     * already flattened inside the native mask).
     */
    fun rasterMask(pixels: IntArray, width: Int, height: Int): IntArray {
        val n = width * height
        val alpha = IntArray(n)
        var visible = 0
        var opaque = 0
        for (i in 0 until n) {
            val a = (pixels[i] ushr 24) and 0xFF
            alpha[i] = a
            if (a > ALPHA_VISIBLE) visible++
            if (a > ALPHA_OPAQUE) opaque++
        }
        if (visible == 0) return alpha
        val coverage = opaque.toFloat() / n
        // A glyph-only raster (e.g. rasterized themed icon) can use alpha directly.
        if (coverage < 0.42f) return alpha
        val background = dominantColor(pixels, alpha, width, height, preferEdges = false)
        return blobMask(pixels, alpha, width, height, background)
    }

    private fun blobMask(
        pixels: IntArray,
        alpha: IntArray,
        width: Int,
        height: Int,
        background: Int
    ): IntArray {
        val n = width * height
        val mask = IntArray(n)
        val bgLuma = StylePalettes.relativeLuminance(background)
        var visible = 0
        var kept = 0
        for (i in 0 until n) {
            val a = alpha[i]
            if (a <= ALPHA_VISIBLE) continue
            visible++
            val p = pixels[i]
            val dist = StylePalettes.colorDistance(p, background)
            val lumaDiff = abs(StylePalettes.relativeLuminance(p) - bgLuma)
            val score = max(dist, lumaDiff * 1.15f)
            val f = smoothstep(0.10f, 0.26f, score)
            val ma = (a * f + 0.5f).toInt().coerceIn(0, 255)
            mask[i] = ma
            if (ma > 64) kept++
        }
        if (visible == 0) return mask
        val coverage = kept.toFloat() / visible
        if (coverage in 0.012f..0.80f) return mask
        return lumaFallbackMask(pixels, alpha, width, height)
    }

    /**
     * Last-resort silhouette: split by luminance around the mean and keep the
     * minority side, which avoids returning a solid rectangle for busy images.
     */
    private fun lumaFallbackMask(
        pixels: IntArray,
        alpha: IntArray,
        width: Int,
        height: Int
    ): IntArray {
        val n = width * height
        val luma = FloatArray(n)
        var visible = 0
        var sum = 0f
        for (i in 0 until n) {
            if (alpha[i] > ALPHA_VISIBLE) {
                val l = StylePalettes.relativeLuminance(pixels[i])
                luma[i] = l
                sum += l
                visible++
            }
        }
        val mask = IntArray(n)
        if (visible == 0) return mask
        val mean = sum / visible
        var variance = 0f
        for (i in 0 until n) {
            if (alpha[i] > ALPHA_VISIBLE) {
                val d = luma[i] - mean
                variance += d * d
            }
        }
        val std = sqrt(variance / visible)
        val threshold = max(0.09f, 0.72f * std)

        var brighter = 0
        var darker = 0
        for (i in 0 until n) {
            if (alpha[i] <= ALPHA_VISIBLE) continue
            val d = luma[i] - mean
            if (d > threshold) brighter++
            if (d < -threshold) darker++
        }
        val wantBrighter = brighter in 1 until darker
        val wantDarker = darker in 1 until brighter
        val combinedUse = (brighter + darker) == 0

        var kept = 0
        for (i in 0 until n) {
            val a = alpha[i]
            if (a <= ALPHA_VISIBLE) continue
            val d = luma[i] - mean
            val keep = when {
                combinedUse -> abs(d) > max(0.05f, 0.35f * std)
                wantBrighter -> d > threshold
                wantDarker -> d < -threshold
                else -> if (brighter <= darker) d > threshold else d < -threshold
            }
            if (keep) {
                mask[i] = a
                kept++
            }
        }
        val coverage = kept.toFloat() / visible
        if (coverage > 0.85f) {
            // Extremely flat/low-contrast image: keep a thin diagonal-free
            // highlight band (top half luminance split) instead of a solid blob.
            val sortedThreshold = medianLuma(luma, alpha, n)
            var altKept = 0
            for (i in 0 until n) {
                mask[i] = 0
            }
            for (i in 0 until n) {
                val a = alpha[i]
                if (a <= ALPHA_VISIBLE) continue
                val keep = if (brighter <= darker) luma[i] > sortedThreshold else luma[i] < sortedThreshold
                if (keep) {
                    mask[i] = a
                    altKept++
                }
            }
            if (altKept == 0 || altKept.toFloat() / visible > 0.88f) {
                // Give up on foreground extraction for a near-uniform blob:
                // draw a subtle inner glyph using alpha edges only.
                for (i in 0 until n) mask[i] = 0
                for (y in 0 until height) {
                    for (x in 0 until width) {
                        val i = y * width + x
                        if (alpha[i] <= ALPHA_VISIBLE) continue
                        val border = x < width / 4 || x >= width * 3 / 4 ||
                            y < height / 4 || y >= height * 3 / 4
                        if (!border) mask[i] = (alpha[i] * 0.9f).toInt()
                    }
                }
            }
        }
        return mask
    }

    private fun medianLuma(luma: FloatArray, alpha: IntArray, n: Int): Float {
        val values = ArrayList<Float>(n / 2)
        for (i in 0 until n) if (alpha[i] > ALPHA_VISIBLE) values.add(luma[i])
        if (values.isEmpty()) return 0.5f
        values.sort()
        return values[values.size / 2]
    }

    /**
     * Estimates the dominant background color of the artwork.
     * When [preferEdges] is true (foreground layer) the outer canvas band is
     * sampled first, because the background of a full-bleed foreground usually
     * extends to the canvas edges.
     */
    private fun dominantColor(
        pixels: IntArray,
        alpha: IntArray,
        width: Int,
        height: Int,
        preferEdges: Boolean
    ): Int {
        if (preferEdges) {
            val band = max(4, min(width, height) * 10 / 100)
            val edge = dominantInRegion(pixels, alpha, width, height) { x, y ->
                x < band || y < band || x >= width - band || y >= height - band
            }
            if (edge.first > 0) return edge.second
        }
        val all = dominantInRegion(pixels, alpha, width, height) { _, _ -> true }
        return if (all.first > 0) all.second else Color.BLACK
    }

    private fun dominantInRegion(
        pixels: IntArray,
        alpha: IntArray,
        width: Int,
        height: Int,
        region: (Int, Int) -> Boolean
    ): Pair<Int, Int> {
        val bins = IntArray(4096)
        var total = 0
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                if (!region(x, y)) continue
                val i = row + x
                if (alpha[i] <= ALPHA_OPAQUE) continue
                val p = pixels[i]
                val key = (((p shr 20) and 0xF) shl 8) or (((p shr 12) and 0xF) shl 4) or ((p shr 4) and 0xF)
                bins[key]++
                total++
            }
        }
        if (total == 0) return 0 to Color.BLACK
        var best = 0
        var bestCount = 0
        for (b in bins.indices) {
            if (bins[b] > bestCount) {
                bestCount = bins[b]
                best = b
            }
        }
        var r = 0L
        var g = 0L
        var bSum = 0L
        var count = 0
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                if (!region(x, y)) continue
                val i = row + x
                if (alpha[i] <= ALPHA_OPAQUE) continue
                val p = pixels[i]
                val key = (((p shr 20) and 0xF) shl 8) or (((p shr 12) and 0xF) shl 4) or ((p shr 4) and 0xF)
                if (key == best) {
                    r += Color.red(p)
                    g += Color.green(p)
                    bSum += Color.blue(p)
                    count++
                }
            }
        }
        if (count == 0) return 0 to Color.BLACK
        val color = Color.rgb((r / count).toInt(), (g / count).toInt(), (bSum / count).toInt())
        return count to color
    }

    fun tintMask(mask: IntArray, width: Int, height: Int, color: Int): Bitmap {
        val rgb = color and 0x00FFFFFF
        val out = IntArray(width * height)
        for (i in out.indices) {
            val a = mask[i]
            if (a > 0) out[i] = (a shl 24) or rgb
        }
        return Bitmap.createBitmap(out, width, height, Bitmap.Config.ARGB_8888)
    }

    fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        if (edge1 <= edge0) return if (x >= edge1) 1f else 0f
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}

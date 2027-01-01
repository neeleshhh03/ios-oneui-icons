package com.iosoneui.icons.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.drawable.Drawable
import com.iosoneui.icons.config.StylePalette
import com.iosoneui.icons.config.StylePalettes
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Extracts clean shaded monochrome glyphs from adaptive icon layers and
 * rasterized icon bitmaps.
 *
 * Strategy:
 *  1. If the layer has sparse alpha (normal foreground artwork / glyph-only
 *     raster), its alpha channel defines the mask.
 *  2. If the layer is a solid blob (full-bleed bitmap/photo/background), the
 *     dominant background color is estimated and pixels differing from it are
 *     kept.
 *  3. A guard detects heavily clipped or broken corner-cutout masks (e.g.
 *     Gallery / HMA-OSS) and switches to a smooth luminance-mapped glyph inside
 *     the native mask so internal detail is preserved instead of returning an
 *     inverted blob or half-cut rectangle.
 *
 * Masks in this class are alpha-byte arrays (each entry in 0..255).
 */
object SilhouetteExtractor {
    const val RENDER_SIZE = 192

    private const val ALPHA_VISIBLE = 16
    private const val ALPHA_OPAQUE = 200

    data class Extraction(
        val mask: IntArray,
        val broken: Boolean
    )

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

    fun alphaChannel(pixels: IntArray): IntArray {
        val out = IntArray(pixels.size)
        for (i in pixels.indices) out[i] = (pixels[i] ushr 24) and 0xFF
        return out
    }

    /**
     * Extraction for an AdaptiveIconDrawable foreground layer (transparent
     * canvas with artwork on top).
     */
    fun extractForeground(pixels: IntArray, width: Int, height: Int): Extraction {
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
        if (visible == 0) return Extraction(alpha, true)
        val coverage = opaque.toFloat() / n
        // Normal foregrounds have sparse artwork or transparent margins.
        if (coverage in 0.004f..0.60f) return Extraction(alpha, false)
        val background = dominantColor(pixels, alpha, width, height, preferEdges = true)
        val mask = blobMask(pixels, alpha, width, height, background)
        return Extraction(mask, isMaskBroken(mask, alpha, width, height))
    }

    /**
     * Extraction for a fully rasterized icon bitmap (background + foreground
     * already flattened inside the native mask).
     */
    fun extractRaster(pixels: IntArray, width: Int, height: Int): Extraction {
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
        if (visible == 0) return Extraction(alpha, true)
        val coverage = opaque.toFloat() / n
        // A glyph-only raster (e.g. rasterized themed icon) can use alpha directly.
        if (coverage < 0.42f) return Extraction(alpha, false)
        val background = dominantColor(pixels, alpha, width, height, preferEdges = false)
        val mask = blobMask(pixels, alpha, width, height, background)
        return Extraction(mask, isMaskBroken(mask, alpha, width, height))
    }

    /** Backwards-compatible mask accessors. */
    fun foregroundMask(pixels: IntArray, width: Int, height: Int): IntArray =
        extractForeground(pixels, width, height).mask

    fun rasterMask(pixels: IntArray, width: Int, height: Int): IntArray =
        extractRaster(pixels, width, height).mask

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
        for (i in 0 until n) {
            val a = alpha[i]
            if (a <= ALPHA_VISIBLE) continue
            val p = pixels[i]
            val dist = StylePalettes.colorDistance(p, background)
            val lumaDiff = abs(StylePalettes.relativeLuminance(p) - bgLuma)
            val score = max(dist, lumaDiff * 1.15f)
            val f = smoothstep(0.10f, 0.26f, score)
            mask[i] = (a * f + 0.5f).toInt().coerceIn(0, 255)
        }
        return mask
    }

    /**
     * Detects masks where dominant/edge extraction clipped too much or cut a
     * giant corner/region out of the artwork. Callers then fall back to
     * [smoothLuminanceGlyphBitmap] inside the native mask.
     */
    private fun isMaskBroken(
        mask: IntArray,
        nativeAlpha: IntArray,
        width: Int,
        height: Int
    ): Boolean {
        val n = width * height
        var visible = 0
        var kept = 0
        val visQuad = IntArray(4)
        val keepQuad = IntArray(4)
        val midX = width / 2
        val midY = height / 2
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                val i = row + x
                val a = nativeAlpha[i]
                if (a <= ALPHA_VISIBLE) continue
                visible++
                val q = (if (y < midY) 0 else 2) + (if (x < midX) 0 else 1)
                visQuad[q]++
                if (mask[i] > 64) {
                    kept++
                    keepQuad[q]++
                }
            }
        }
        if (visible == 0 || kept == 0) return true
        val coverage = kept.toFloat() / visible
        if (coverage < 0.018f || coverage > 0.78f) return true

        // Giant broken corner / half cutout: one substantial region is almost
        // entirely missing while another region keeps significant artwork.
        var strongQuadrants = 0
        var missingQuads = 0
        for (q in 0 until 4) {
            if (visQuad[q] < max(1, (visible * 0.06f).toInt())) continue
            val frac = keepQuad[q].toFloat() / visQuad[q]
            if (frac < 0.02f) missingQuads++
            if (frac > 0.25f) strongQuadrants++
        }
        if (coverage > 0.05f && missingQuads >= 1 && strongQuadrants >= 1) return true
        if (coverage > 0.08f && missingQuads >= 2) return true
        return false
    }

    /**
     * Renders a luminance-preserving shaded monochrome glyph bitmap.
     *
     * [mask] is the alpha-byte glyph mask (0..255). [sourcePixels] supplies
     * internal luminance detail so photos/logos keep shading; when
     * [monochromeLayer] is true the soft top-to-bottom sheen dominates (API 33
     * monochrome layers only carry flat alpha).
     */
    fun shadedMonochromeBitmap(
        mask: IntArray,
        width: Int,
        height: Int,
        palette: StylePalette,
        sourcePixels: IntArray? = null,
        monochromeLayer: Boolean = false
    ): Bitmap {
        val out = shadedMonochromePixels(
            mask, width, height, palette, sourcePixels, monochromeLayer
        )
        return Bitmap.createBitmap(out, width, height, Bitmap.Config.ARGB_8888)
    }

    fun shadedMonochromePixels(
        mask: IntArray,
        width: Int,
        height: Int,
        palette: StylePalette,
        sourcePixels: IntArray? = null,
        monochromeLayer: Boolean = false
    ): IntArray {
        val n = width * height
        val out = IntArray(n)

        var minLuma = 1f
        var maxLuma = 0f
        var lumaCount = 0
        if (sourcePixels != null) {
            for (i in 0 until n) {
                if (mask[i] <= 0) continue
                if (((sourcePixels[i] ushr 24) and 0xFF) <= 0) continue
                val l = ColorMatrices.luminance(sourcePixels[i])
                if (l < minLuma) minLuma = l
                if (l > maxLuma) maxLuma = l
                lumaCount++
            }
        }
        val lumaRange = if (lumaCount > 0) maxLuma - minLuma else 0f
        val hasLumaDetail = sourcePixels != null && lumaCount > 0 && lumaRange > 0.08f
        val lumWeight = when {
            !hasLumaDetail -> 0f
            monochromeLayer -> 0.24f
            else -> 0.78f
        }
        val sheenWeight = 1f - lumWeight
        val invW = if (width > 1) 1f / (width - 1) else 0f
        val invH = if (height > 1) 1f / (height - 1) else 0f

        for (y in 0 until height) {
            val row = y * width
            val sy = 1f - y * invH
            for (x in 0 until width) {
                val i = row + x
                val a = mask[i] and 0xFF
                if (a <= 0) continue
                val src = sourcePixels?.get(i)
                val norm = if (hasLumaDetail && src != null) {
                    ((ColorMatrices.luminance(src) - minLuma) / lumaRange).coerceIn(0f, 1f)
                } else {
                    0.5f
                }
                val sx = 1f - x * invW
                val sheen = (sy * 0.78f + sx * 0.22f).coerceIn(0f, 1f)
                val t = (norm * lumWeight + sheen * sheenWeight).coerceIn(0f, 1f)
                val rgb = ColorMatrices.shadedGlyphColor(palette, t) and 0x00FFFFFF
                out[i] = (a shl 24) or rgb
            }
        }
        return out
    }

    /**
     * Smooth luminance-mapped glyph drawn inside [nativeMask] (alpha-byte
     * array). Used as the guard fallback when extraction produces a broken
     * silhouette; every gradient of a photo/logo becomes a smooth shade of the
     * palette glyph colors instead of an inverted blob.
     */
    fun smoothLuminanceGlyphBitmap(
        pixels: IntArray,
        width: Int,
        height: Int,
        palette: StylePalette,
        nativeMask: IntArray? = null
    ): Bitmap {
        val out = smoothLuminanceGlyphPixels(pixels, width, height, palette, nativeMask)
        return Bitmap.createBitmap(out, width, height, Bitmap.Config.ARGB_8888)
    }

    fun smoothLuminanceGlyphPixels(
        pixels: IntArray,
        width: Int,
        height: Int,
        palette: StylePalette,
        nativeMask: IntArray? = null
    ): IntArray {
        val n = width * height
        val out = IntArray(n)
        val alpha = nativeMask ?: alphaChannel(pixels)

        val luma = FloatArray(n)
        val bins = IntArray(256)
        var visible = 0
        for (i in 0 until n) {
            if (alpha[i] <= ALPHA_VISIBLE) continue
            val l = ColorMatrices.luminance(pixels[i])
            luma[i] = l
            bins[(l * 255f).toInt().coerceIn(0, 255)]++
            visible++
        }
        if (visible == 0) return out

        // 2nd / 98th percentile luminance range for robust normalization.
        val lowTarget = max(1, (visible * 0.02f).toInt())
        val highTarget = max(1, (visible * 0.98f).toInt())
        var acc = 0
        var loBin = 0
        var hiBin = 255
        var foundLo = false
        var foundHi = false
        for (b in 0 until 256) {
            acc += bins[b]
            if (!foundLo && acc >= lowTarget) {
                loBin = b
                foundLo = true
            }
            if (!foundHi && acc >= highTarget) {
                hiBin = b
                foundHi = true
                break
            }
        }
        val lo = loBin / 255f
        val hi = max(lo + 0.05f, hiBin / 255f)

        val invW = if (width > 1) 1f / (width - 1) else 0f
        val invH = if (height > 1) 1f / (height - 1) else 0f
        for (y in 0 until height) {
            val row = y * width
            val sy = 1f - y * invH
            for (x in 0 until width) {
                val i = row + x
                val a = alpha[i]
                if (a <= 0) continue
                val norm = ((luma[i] - lo) / (hi - lo)).coerceIn(0f, 1f)
                val sx = 1f - x * invW
                val sheen = (sy * 0.82f + sx * 0.18f).coerceIn(0f, 1f)
                val t = (norm * 0.82f + sheen * 0.18f).coerceIn(0f, 1f)
                val rgb = ColorMatrices.shadedGlyphColor(palette, t) and 0x00FFFFFF
                out[i] = (a shl 24) or rgb
            }
        }
        return out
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
        return if (all.first > 0) all.second else Argb.BLACK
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
        if (total == 0) return 0 to Argb.BLACK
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
                    r += Argb.red(p)
                    g += Argb.green(p)
                    bSum += Argb.blue(p)
                    count++
                }
            }
        }
        if (count == 0) return 0 to Argb.BLACK
        val color = Argb.rgb((r / count).toInt(), (g / count).toInt(), (bSum / count).toInt())
        return count to color
    }

    fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        if (edge1 <= edge0) return if (x >= edge1) 1f else 0f
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}

package com.iosoneui.icons.core

import android.graphics.Bitmap
import com.iosoneui.icons.config.StyleMode
import com.iosoneui.icons.config.StylePalette
import com.iosoneui.icons.config.StylePalettes
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Renders a styled bitmap of the exact same dimensions as the source.
 * Used when a raw drawable was already rasterized before our drawable hooks
 * could run (or when only a bitmap is available).
 *
 * Shaped rasters render the exact same Liquid Glass stack as adaptive icons:
 * 3-stop tile + top-left specular wash + diagonal rim computed from the real
 * native mask alpha edge + shaded glyph (or vibrant foreground in Dark mode).
 */
object BitmapThemeRenderer {

    fun render(raw: Bitmap, palette: StylePalette): Bitmap {
        val width = raw.width
        val height = raw.height
        if (width <= 0 || height <= 0) return raw
        if (palette.mode == StyleMode.DEFAULT) return raw
        val pixels = IntArray(width * height)
        raw.getPixels(pixels, 0, width, 0, 0, width, height)
        val out = renderPixels(pixels, width, height, palette)
        return Bitmap.createBitmap(out, width, height, Bitmap.Config.ARGB_8888)
    }

    /**
     * Pure-JVM pixel entry point for [render]. Returns a new non-premultiplied
     * ARGB array styled exactly like [render] does, without touching Android
     * bitmap APIs.
     */
    fun renderPixels(
        pixels: IntArray,
        width: Int,
        height: Int,
        palette: StylePalette
    ): IntArray {
        if (width <= 0 || height <= 0) return pixels.copyOf()
        if (palette.mode == StyleMode.DEFAULT) return pixels.copyOf()

        var transparent = 0
        for (p in pixels) if (((p ushr 24) and 0xFF) < 16) transparent++
        val shaped = transparent.toFloat() / pixels.size > 0.03f

        return when {
            shaped -> renderShaped(pixels, width, height, palette)

            palette.mode == StyleMode.DARK -> {
                val brightBg = detectSolidBrightBackground(pixels, width, height)
                if (brightBg != null) {
                    renderFullBleedDark(pixels, width, height, palette, brightBg)
                } else {
                    renderFlatMatrix(pixels, width, height, palette)
                }
            }

            else -> renderFlatMatrix(pixels, width, height, palette)
        }
    }

    private fun renderFlatMatrix(
        pixels: IntArray,
        width: Int,
        height: Int,
        palette: StylePalette
    ): IntArray {
        val out = pixels.copyOf()
        val matrix = if (palette.mode == StyleMode.DARK) {
            ColorMatrices.subduedDarkMatrix()
        } else {
            ColorMatrices.legacyTintMatrix(palette)
        }
        ColorMatrices.applyToPixels(out, matrix)
        return out
    }

    /**
     * Full Liquid Glass stack for a shaped bitmap, clipping the tile/rim to
     * the native alpha mask so fallback icons match AdaptiveIconDrawable.
     */
    private fun renderShaped(
        pixels: IntArray,
        width: Int,
        height: Int,
        palette: StylePalette
    ): IntArray {
        val out = LiquidGlass.renderGlassBackground(
            mask = pixels,
            width = width,
            height = height,
            palette = palette,
            includeRim = false
        )
        if (palette.mode == StyleMode.DARK) {
            compositeDarkForeground(out, pixels, width, height, palette)
        } else if (palette.usesMonochromeGlyph) {
            compositeMonochromeGlyph(out, pixels, width, height, palette)
        }
        LiquidGlass.applyRim(out, pixels, width, height, palette)
        return out
    }

    /**
     * Dark mode: keep the original foreground artwork fully vibrant over the
     * obsidian glass tile. A solid bright background inside the shaped icon is
     * detected and removed first so the obsidian tile shows through with the
     * logo on top; otherwise the extracted foreground mask is used.
     */
    private fun compositeDarkForeground(
        out: IntArray,
        pixels: IntArray,
        width: Int,
        height: Int,
        palette: StylePalette
    ) {
        val brightBg = detectSolidBrightBackground(pixels, width, height)
        if (brightBg != null) {
            val fg = extractForegroundFromSolidBackground(pixels, width, height, brightBg)
            var any = false
            for (i in out.indices) {
                val p = fg[i]
                if (((p ushr 24) and 0xFF) > 0) {
                    out[i] = LiquidGlass.compositeOver(out[i], p)
                    any = true
                }
            }
            if (any) return
        }

        val extraction = SilhouetteExtractor.extractRaster(pixels, width, height)
        if (!extraction.broken) {
            var any = false
            for (i in out.indices) {
                val maskA = extraction.mask[i]
                if (maskA <= 0) continue
                val src = pixels[i]
                val sa = (src ushr 24) and 0xFF
                if (sa == 0) continue
                val a = ((sa * maskA + 127) / 255).coerceIn(0, 255)
                if (a <= 0) continue
                out[i] = LiquidGlass.compositeOver(
                    out[i],
                    (a shl 24) or (src and 0x00FFFFFF)
                )
                any = true
            }
            if (any) return
        }

        // Extraction failed: preserve the full vibrant artwork inside the
        // native shape rather than desaturating or returning a glyph blob.
        for (i in out.indices) {
            val src = pixels[i]
            if (((src ushr 24) and 0xFF) == 0) continue
            out[i] = LiquidGlass.compositeOver(out[i], src)
        }
    }

    /** Clear / Tinted / Flux on a shaped raster: shaded monochrome glyph. */
    private fun compositeMonochromeGlyph(
        out: IntArray,
        pixels: IntArray,
        width: Int,
        height: Int,
        palette: StylePalette
    ) {
        val extraction = SilhouetteExtractor.extractRaster(pixels, width, height)
        val glyph: IntArray = if (extraction.broken) {
            SilhouetteExtractor.smoothLuminanceGlyphPixels(
                pixels = pixels,
                width = width,
                height = height,
                palette = palette,
                nativeMask = SilhouetteExtractor.alphaChannel(pixels)
            )
        } else {
            SilhouetteExtractor.shadedMonochromePixels(
                mask = extraction.mask,
                width = width,
                height = height,
                palette = palette,
                sourcePixels = pixels,
                monochromeLayer = false
            )
        }
        for (i in out.indices) {
            val g = glyph[i]
            if (((g ushr 24) and 0xFF) <= 0) continue
            out[i] = LiquidGlass.compositeOver(out[i], g)
        }
    }

    /**
     * Dark mode on a non-transparent square/full-bleed icon with a solid
     * white/bright background: replace the background with the obsidian glass
     * tile while keeping the vibrant foreground logo on top.
     */
    private fun renderFullBleedDark(
        pixels: IntArray,
        width: Int,
        height: Int,
        palette: StylePalette,
        background: Int
    ): IntArray {
        val n = width * height
        val mask = IntArray(n) { 0xFF000000.toInt() }
        val out = LiquidGlass.renderGlassBackground(
            mask = mask,
            width = width,
            height = height,
            palette = palette,
            includeRim = false
        )
        val fg = extractForegroundFromSolidBackground(pixels, width, height, background)
        for (i in out.indices) {
            val p = fg[i]
            if (((p ushr 24) and 0xFF) > 0) {
                out[i] = LiquidGlass.compositeOver(out[i], p)
            }
        }
        LiquidGlass.applyRim(out, mask, width, height, palette)
        return out
    }

    // ---------------------------------------------------------------------
    // Solid background detection / removal
    // ---------------------------------------------------------------------

    private fun opaqueBounds(pixels: IntArray, width: Int, height: Int): IntArray? {
        var minX = width
        var minY = height
        var maxX = -1
        var maxY = -1
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                if (((pixels[row + x] ushr 24) and 0xFF) < 128) continue
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
        }
        if (maxX < minX || maxY < minY) return null
        return intArrayOf(minX, minY, maxX, maxY)
    }

    private fun isOuterBand(x: Int, y: Int, bounds: IntArray): Boolean {
        val bw = bounds[2] - bounds[0] + 1
        val bh = bounds[3] - bounds[1] + 1
        val band = max(2, min(bw, bh) / 10)
        return x < bounds[0] + band || x > bounds[2] - band ||
            y < bounds[1] + band || y > bounds[3] - band
    }

    /**
     * Returns the solid outer/background color when it is bright (white or
     * near-white), or null otherwise.
     */
    private fun detectSolidBrightBackground(
        pixels: IntArray,
        width: Int,
        height: Int
    ): Int? {
        val bounds = opaqueBounds(pixels, width, height) ?: return null
        val bins = IntArray(4096)
        var samples = 0
        for (y in bounds[1]..bounds[3]) {
            val row = y * width
            for (x in bounds[0]..bounds[2]) {
                if (!isOuterBand(x, y, bounds)) continue
                val p = pixels[row + x]
                if (((p ushr 24) and 0xFF) < 128) continue
                val key = (((p shr 20) and 0xF) shl 8) or
                    (((p shr 12) and 0xF) shl 4) or
                    ((p shr 4) and 0xF)
                bins[key]++
                samples++
            }
        }
        if (samples == 0) return null
        var best = 0
        var bestCount = 0
        for (b in bins.indices) {
            if (bins[b] > bestCount) {
                bestCount = bins[b]
                best = b
            }
        }
        val solidity = bestCount.toFloat() / samples
        if (solidity < 0.66f) return null
        var r = 0L
        var g = 0L
        var bSum = 0L
        var count = 0
        for (y in bounds[1]..bounds[3]) {
            val row = y * width
            for (x in bounds[0]..bounds[2]) {
                if (!isOuterBand(x, y, bounds)) continue
                val p = pixels[row + x]
                if (((p ushr 24) and 0xFF) < 128) continue
                val key = (((p shr 20) and 0xF) shl 8) or
                    (((p shr 12) and 0xF) shl 4) or
                    ((p shr 4) and 0xF)
                if (key != best) continue
                r += Argb.red(p)
                g += Argb.green(p)
                bSum += Argb.blue(p)
                count++
            }
        }
        if (count == 0) return null
        val color = Argb.rgb((r / count).toInt(), (g / count).toInt(), (bSum / count).toInt())
        if (StylePalettes.relativeLuminance(color) < 0.55f) return null
        return color
    }

    /**
     * Flood-fills the solid background inward from the outer band (and from
     * transparent exterior pixels for shaped icons), then returns foreground
     * pixels with soft, de-fringed edges.
     */
    private fun extractForegroundFromSolidBackground(
        pixels: IntArray,
        width: Int,
        height: Int,
        background: Int
    ): IntArray {
        val n = width * height
        val bounds = opaqueBounds(pixels, width, height)
            ?: return IntArray(n)
        val bgMask = BooleanArray(n)
        val queue = IntArray(n)
        var head = 0
        var tail = 0
        val threshold = 0.16f

        fun isBackgroundLike(p: Int): Boolean =
            ((p ushr 24) and 0xFF) < 32 ||
                StylePalettes.colorDistance(p, background) < threshold

        // Seed the flood with the outer band of the opaque bounds and with any
        // transparent exterior pixels (shaped icons).
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                val i = row + x
                val p = pixels[i]
                val outer = x in bounds[0]..bounds[2] &&
                    y in bounds[1]..bounds[3] &&
                    isOuterBand(x, y, bounds)
                if ((outer && isBackgroundLike(p)) || ((p ushr 24) and 0xFF) < 32) {
                    if (!bgMask[i]) {
                        bgMask[i] = true
                        if (tail < n) queue[tail++] = i
                    }
                }
            }
        }

        while (head < tail) {
            val i = queue[head++]
            val x = i % width
            val y = i / width
            if (x > 0) {
                val j = i - 1
                if (!bgMask[j] && isBackgroundLike(pixels[j])) {
                    bgMask[j] = true
                    if (tail < queue.size) queue[tail++] = j
                }
            }
            if (x < width - 1) {
                val j = i + 1
                if (!bgMask[j] && isBackgroundLike(pixels[j])) {
                    bgMask[j] = true
                    if (tail < queue.size) queue[tail++] = j
                }
            }
            if (y > 0) {
                val j = i - width
                if (!bgMask[j] && isBackgroundLike(pixels[j])) {
                    bgMask[j] = true
                    if (tail < queue.size) queue[tail++] = j
                }
            }
            if (y < height - 1) {
                val j = i + width
                if (!bgMask[j] && isBackgroundLike(pixels[j])) {
                    bgMask[j] = true
                    if (tail < queue.size) queue[tail++] = j
                }
            }
        }

        val fg = IntArray(n)
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                val i = row + x
                val src = pixels[i]
                val sa = (src ushr 24) and 0xFF
                if (sa == 0 || bgMask[i]) continue
                var adjacentBg = false
                if (x > 0 && isOpaqueBg(i - 1, bgMask, pixels)) adjacentBg = true
                if (!adjacentBg && x < width - 1 && isOpaqueBg(i + 1, bgMask, pixels)) adjacentBg = true
                if (!adjacentBg && y > 0 && isOpaqueBg(i - width, bgMask, pixels)) adjacentBg = true
                if (!adjacentBg && y < height - 1 && isOpaqueBg(i + width, bgMask, pixels)) adjacentBg = true
                if (adjacentBg) {
                    val dist = StylePalettes.colorDistance(src, background)
                    val soft = SilhouetteExtractor.smoothstep(0.015f, 0.20f, dist)
                    val a = (sa / 255f) * soft
                    if (a <= 0.01f) continue
                    val invA = 1f / a
                    val r = ((Argb.red(src) - (1f - a) * Argb.red(background)) * invA)
                        .roundToInt().coerceIn(0, 255)
                    val g = ((Argb.green(src) - (1f - a) * Argb.green(background)) * invA)
                        .roundToInt().coerceIn(0, 255)
                    val b = ((Argb.blue(src) - (1f - a) * Argb.blue(background)) * invA)
                        .roundToInt().coerceIn(0, 255)
                    val outA = (a * 255f).roundToInt().coerceIn(0, 255)
                    fg[i] = (outA shl 24) or (r shl 16) or (g shl 8) or b
                } else {
                    fg[i] = src
                }
            }
        }
        return fg
    }

    private fun isOpaqueBg(i: Int, bgMask: BooleanArray, pixels: IntArray): Boolean =
        bgMask[i] && ((pixels[i] ushr 24) and 0xFF) >= 128
}
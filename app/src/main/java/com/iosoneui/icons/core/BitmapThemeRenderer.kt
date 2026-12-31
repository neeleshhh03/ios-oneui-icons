package com.iosoneui.icons.core

import android.graphics.Bitmap
import android.graphics.Color
import com.iosoneui.icons.config.StyleMode
import com.iosoneui.icons.config.StylePalette
import com.iosoneui.icons.config.StylePalettes
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Renders a styled bitmap of the exact same dimensions as the source.
 * Used when a raw drawable was already rasterized before our drawable hooks
 * could run (or when only a bitmap is available).
 */
object BitmapThemeRenderer {

    fun render(raw: Bitmap, palette: StylePalette): Bitmap {
        val width = raw.width
        val height = raw.height
        if (width <= 0 || height <= 0) return raw
        val pixels = IntArray(width * height)
        raw.getPixels(pixels, 0, width, 0, 0, width, height)

        var transparent = 0
        for (p in pixels) if (((p ushr 24) and 0xFF) < 16) transparent++
        val shaped = transparent.toFloat() / pixels.size > 0.03f

        return when {
            palette.mode == StyleMode.DARK -> {
                if (shaped) renderDarkShaped(pixels, width, height) else renderFlatMatrix(pixels, width, height, palette)
            }

            palette.usesMonochromeGlyph && shaped -> renderGlassShaped(pixels, width, height, palette)
            else -> renderFlatMatrix(pixels, width, height, palette)
        }
    }

    private fun renderFlatMatrix(
        pixels: IntArray,
        width: Int,
        height: Int,
        palette: StylePalette
    ): Bitmap {
        val out = pixels.copyOf()
        val matrix = if (palette.mode == StyleMode.DARK) {
            ColorMatrices.subduedDark()
        } else {
            ColorMatrices.legacyTint(palette)
        }
        ColorMatrices.applyToPixels(out, matrix)
        return Bitmap.createBitmap(out, width, height, Bitmap.Config.ARGB_8888)
    }

    /**
     * Dark mode on a shaped raster: fill the native shape mask with the
     * #1C1C1E tile and draw the subdued original artwork clipped to the
     * extracted glyph silhouette.
     */
    private fun renderDarkShaped(pixels: IntArray, width: Int, height: Int): Bitmap {
        val mask = SilhouetteExtractor.rasterMask(pixels, width, height)
        var glyphPixels = 0
        for (a in mask) if (a > 32) glyphPixels++
        if (glyphPixels < pixels.size / 200) {
            // Extraction failed; fall back to subdued original preserving shape.
            return renderFlatMatrix(pixels, width, height, StylePalettes.resolve(
                com.iosoneui.icons.config.ThemeConfig(mode = StyleMode.DARK)
            ))
        }
        val matrix = ColorMatrices.subduedDark()
        val subdued = IntArray(pixels.size)
        for (i in pixels.indices) subdued[i] = ColorMatrices.transformColor(matrix, pixels[i])

        val out = IntArray(pixels.size)
        val top = 0xFF232327.toInt()
        val bottom = 0xFF1C1C1E.toInt()
        for (y in 0 until height) {
            val t = if (height > 1) y.toFloat() / (height - 1) else 0f
            val tile = blendRgb(top, bottom, t)
            val row = y * width
            for (x in 0 until width) {
                val i = row + x
                val shapeA = (pixels[i] ushr 24) and 0xFF
                if (shapeA == 0) continue
                val tileA = shapeA
                val gA = mask[i]
                if (gA == 0) {
                    out[i] = (tileA shl 24) or tile
                } else {
                    val gRgb = subdued[i] and 0xFFFFFF
                    out[i] = composite(tile, tileA, gRgb, gA)
                }
            }
        }
        return Bitmap.createBitmap(out, width, height, Bitmap.Config.ARGB_8888)
    }

    /**
     * Clear/Tinted/Flux on a shaped raster: frosted tile clipped to the native
     * shape with a clean monochrome glyph on top.
     */
    private fun renderGlassShaped(
        pixels: IntArray,
        width: Int,
        height: Int,
        palette: StylePalette
    ): Bitmap {
        val mask = SilhouetteExtractor.rasterMask(pixels, width, height)
        val glyphRgb = palette.glyphColor and 0xFFFFFF
        val tileAlpha = Color.alpha(palette.tileColor)
        val topRgb = palette.tileColorTop and 0xFFFFFF
        val bottomRgb = palette.tileColor and 0xFFFFFF

        val out = IntArray(pixels.size)
        for (y in 0 until height) {
            val t = if (height > 1) y.toFloat() / (height - 1) else 0f
            val tileRgb = blendRgb(topRgb, bottomRgb, t)
            val row = y * width
            for (x in 0 until width) {
                val i = row + x
                val shapeA = (pixels[i] ushr 24) and 0xFF
                if (shapeA == 0) continue
                val tileA = (shapeA * tileAlpha + 127) / 255
                val gA = mask[i]
                out[i] = if (gA == 0) {
                    (tileA shl 24) or tileRgb
                } else {
                    composite(tileRgb, tileA, glyphRgb, gA)
                }
            }
        }
        return Bitmap.createBitmap(out, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun blendRgb(a: Int, b: Int, t: Float): Int {
        val r = (Color.red(a) * (1f - t) + Color.red(b) * t).roundToInt()
        val g = (Color.green(a) * (1f - t) + Color.green(b) * t).roundToInt()
        val bl = (Color.blue(a) * (1f - t) + Color.blue(b) * t).roundToInt()
        return (r shl 16) or (g shl 8) or bl
    }

    /** Source-over composite of a glyph color (alpha 0..255) over a tile color. */
    private fun composite(tileRgb: Int, tileA: Int, glyphRgb: Int, glyphA: Int): Int {
        if (glyphA <= 0) return (tileA shl 24) or tileRgb
        if (tileA <= 0) return (glyphA shl 24) or glyphRgb
        val ga = glyphA / 255f
        val ta = (tileA / 255f) * (1f - ga)
        val outA = ga + ta
        if (outA <= 0f) return 0
        val r = ((Color.red(glyphRgb) * ga + Color.red(tileRgb) * ta) / outA).roundToInt().coerceIn(0, 255)
        val g = ((Color.green(glyphRgb) * ga + Color.green(tileRgb) * ta) / outA).roundToInt().coerceIn(0, 255)
        val b = ((Color.blue(glyphRgb) * ga + Color.blue(tileRgb) * ta) / outA).roundToInt().coerceIn(0, 255)
        val a = max(0, (outA * 255f).roundToInt().coerceIn(0, 255))
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }
}

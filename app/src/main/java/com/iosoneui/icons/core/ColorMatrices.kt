package com.iosoneui.icons.core

import android.graphics.ColorMatrix
import com.iosoneui.icons.config.StyleMode
import com.iosoneui.icons.config.StylePalette
import com.iosoneui.icons.config.StylePalettes

/**
 * ColorMatrix builders used for original foreground artwork (Dark mode) and
 * flat/legacy icons that cannot be re-shaped into adaptive layers.
 *
 * All matrix math is implemented as pure 4x5 float arrays so it can be
 * exercised by fast local JVM unit tests without an Android runtime.
 */
object ColorMatrices {
    private const val LR = 0.213f
    private const val LG = 0.715f
    private const val LB = 0.072f

    internal const val SUBDUED_DARK_SATURATION = 1.08f

    private val SUBDUED_DARK_CONTRAST = floatArrayOf(
        1.03f, 0f, 0f, 0f, -7.5f,
        0f, 1.03f, 0f, 0f, -7.5f,
        0f, 0f, 1.03f, 0f, -7.5f,
        0f, 0f, 0f, 1f, 0f
    )

    /**
     * Dark mode foreground treatment: keep artwork vibrant on the obsidian
     * #1E1E22 -> #111113 glass tile. A slight saturation boost plus a subtle
     * contrast lift is used instead of the old heavy desaturation; the lift is
     * pivoted so near-white pixels do not blow out.
     */
    fun subduedDark(): ColorMatrix = ColorMatrix(subduedDarkMatrix())

    internal fun subduedDarkMatrix(): FloatArray =
        concat4x5(SUBDUED_DARK_CONTRAST, saturationMatrix(SUBDUED_DARK_SATURATION))

    /**
     * Legacy/flat icon fallback: blends the original pixels with a monochrome
     * luminance mapping of the palette glyph color. No alpha/bounds/size change.
     */
    fun legacyTint(palette: StylePalette): ColorMatrix =
        ColorMatrix(legacyTintMatrix(palette))

    internal fun legacyTintMatrix(palette: StylePalette): FloatArray {
        val glyph = palette.glyphColor
        val gr = Argb.red(glyph) / 255f
        val gg = Argb.green(glyph) / 255f
        val gb = Argb.blue(glyph) / 255f

        val strength = when (palette.mode) {
            StyleMode.DARK -> 0.38f
            StyleMode.CLEAR_LIGHT, StyleMode.CLEAR_DARK,
            StyleMode.TINTED_LIGHT, StyleMode.TINTED_DARK,
            StyleMode.FLUX -> 0.86f
            StyleMode.DEFAULT -> 0f
        }
        // Base floor keeps dark artwork visible on both light and dark tiles.
        val base = if (palette.darkStyle) 0.10f else 0.34f
        val keep = 1f - strength
        val lumaScale = strength * (1f - base)
        val constant = strength * base * 255f

        return floatArrayOf(
            keep + gr * lumaScale * LR, gr * lumaScale * LG, gr * lumaScale * LB, 0f, gr * constant,
            gg * lumaScale * LR, keep + gg * lumaScale * LG, gg * lumaScale * LB, 0f, gg * constant,
            gb * lumaScale * LR, gb * lumaScale * LG, keep + gb * lumaScale * LB, 0f, gb * constant,
            0f, 0f, 0f, 1f, 0f
        )
    }

    /** Weighted sRGB luminance in 0..1. */
    fun luminance(color: Int): Float {
        val r = Argb.red(color)
        val g = Argb.green(color)
        val b = Argb.blue(color)
        return (LR * r + LG * g + LB * b) / 255f
    }

    /**
     * Maps a normalized glyph shade (0 = shadow, 0.5 = base color, 1 =
     * highlight) through the palette's multi-tone glyph colors.
     */
    fun shadedGlyphColor(palette: StylePalette, shade: Float): Int {
        val t = shade.coerceIn(0f, 1f)
        return if (t <= 0.5f) {
            StylePalettes.blend(palette.glyphShadow, palette.glyphColor, t * 2f)
        } else {
            StylePalettes.blend(palette.glyphColor, palette.glyphHighlight, (t - 0.5f) * 2f)
        }
    }

    /**
     * Applies [matrix] to [pixels] in-place (non-premultiplied ARGB, alpha is
     * preserved). This mirrors android.graphics.ColorMatrix semantics closely
     * enough for bitmap fallbacks without allocating a Canvas.
     */
    fun applyToPixels(pixels: IntArray, matrix: ColorMatrix) =
        applyToPixels(pixels, matrix.array)

    internal fun applyToPixels(pixels: IntArray, matrix: FloatArray) {
        val m = matrix
        for (i in pixels.indices) {
            val c = pixels[i]
            val a = (c ushr 24) and 0xFF
            if (a == 0) continue
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            val nr = clamp(m[0] * r + m[1] * g + m[2] * b + m[4])
            val ng = clamp(m[5] * r + m[6] * g + m[7] * b + m[9])
            val nb = clamp(m[10] * r + m[11] * g + m[12] * b + m[14])
            pixels[i] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
        }
    }

    /** Applies [matrix] to a single non-premultiplied ARGB color. */
    fun transformColor(matrix: ColorMatrix, color: Int): Int =
        transformColor(matrix.array, color)

    internal fun transformColor(m: FloatArray, color: Int): Int {
        val a = (color ushr 24) and 0xFF
        if (a == 0) return 0
        val r = (color ushr 16) and 0xFF
        val g = (color ushr 8) and 0xFF
        val b = color and 0xFF
        val nr = clamp(m[0] * r + m[1] * g + m[2] * b + m[4])
        val ng = clamp(m[5] * r + m[6] * g + m[7] * b + m[9])
        val nb = clamp(m[10] * r + m[11] * g + m[12] * b + m[14])
        return (a shl 24) or (nr shl 16) or (ng shl 8) or nb
    }

    private fun saturationMatrix(saturation: Float): FloatArray {
        val invSat = 1f - saturation
        val r = LR * invSat
        val g = LG * invSat
        val b = LB * invSat
        return floatArrayOf(
            r + saturation, g, b, 0f, 0f,
            r, g + saturation, b, 0f, 0f,
            r, g, b + saturation, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
    }

    /** Row-major 4x5 affine composition: returns [post] * [base]. */
    private fun concat4x5(post: FloatArray, base: FloatArray): FloatArray {
        val out = FloatArray(20)
        for (row in 0 until 4) {
            for (col in 0 until 4) {
                var value = 0f
                for (k in 0 until 4) {
                    value += post[row * 5 + k] * base[k * 5 + col]
                }
                out[row * 5 + col] = value
            }
            var translate = post[row * 5 + 4]
            for (k in 0 until 4) {
                translate += post[row * 5 + k] * base[k * 5 + 4]
            }
            out[row * 5 + 4] = translate
        }
        return out
    }

    private fun clamp(v: Float): Int = when {
        v <= 0f -> 0
        v >= 255f -> 255
        else -> (v + 0.5f).toInt()
    }
}

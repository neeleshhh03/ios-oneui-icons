package com.iosoneui.icons.core

import android.graphics.Color
import android.graphics.ColorMatrix
import com.iosoneui.icons.config.StyleMode
import com.iosoneui.icons.config.StylePalette

/**
 * ColorMatrix builders used for original foreground artwork (Dark mode) and
 * flat/legacy icons that cannot be re-shaped into adaptive layers.
 */
object ColorMatrices {
    private const val LR = 0.213f
    private const val LG = 0.715f
    private const val LB = 0.072f

    /** Subdued colors for Dark mode (#1C1C1E tile). */
    fun subduedDark(): ColorMatrix {
        val m = ColorMatrix()
        m.setSaturation(0.34f)
        val scale = ColorMatrix()
        scale.setScale(0.86f, 0.87f, 0.90f, 1f)
        m.postConcat(scale)
        return m
    }

    /**
     * Legacy/flat icon fallback: blends the original pixels with a monochrome
     * luminance mapping of the palette glyph color. No alpha/bounds/size change.
     */
    fun legacyTint(palette: StylePalette): ColorMatrix {
        val glyph = palette.glyphColor
        val gr = Color.red(glyph) / 255f
        val gg = Color.green(glyph) / 255f
        val gb = Color.blue(glyph) / 255f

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

        val r = floatArrayOf(
            keep + gr * lumaScale * LR, gr * lumaScale * LG, gr * lumaScale * LB, 0f, gr * constant,
            gg * lumaScale * LR, keep + gg * lumaScale * LG, gg * lumaScale * LB, 0f, gg * constant,
            gb * lumaScale * LR, gb * lumaScale * LG, keep + gb * lumaScale * LB, 0f, gb * constant,
            0f, 0f, 0f, 1f, 0f
        )
        return ColorMatrix(r)
    }

    /**
     * Applies [matrix] to [pixels] in-place (non-premultiplied ARGB, alpha is
     * preserved). This mirrors android.graphics.ColorMatrix semantics closely
     * enough for bitmap fallbacks without allocating a Canvas.
     */
    fun applyToPixels(pixels: IntArray, matrix: ColorMatrix) {
        val m = matrix.array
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
    fun transformColor(matrix: ColorMatrix, color: Int): Int {
        val a = (color ushr 24) and 0xFF
        if (a == 0) return 0
        val m = matrix.array
        val r = (color ushr 16) and 0xFF
        val g = (color ushr 8) and 0xFF
        val b = color and 0xFF
        val nr = clamp(m[0] * r + m[1] * g + m[2] * b + m[4])
        val ng = clamp(m[5] * r + m[6] * g + m[7] * b + m[9])
        val nb = clamp(m[10] * r + m[11] * g + m[12] * b + m[14])
        return (a shl 24) or (nr shl 16) or (ng shl 8) or nb
    }

    private fun clamp(v: Float): Int = when {
        v <= 0f -> 0
        v >= 255f -> 255
        else -> (v + 0.5f).toInt()
    }
}

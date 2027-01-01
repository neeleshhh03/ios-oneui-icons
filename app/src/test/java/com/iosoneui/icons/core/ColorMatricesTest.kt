package com.iosoneui.icons.core

import com.iosoneui.icons.config.StyleMode
import com.iosoneui.icons.config.StylePalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorMatricesTest {

    private fun palette(
        mode: StyleMode,
        glyphColor: Int,
        darkStyle: Boolean
    ) = StylePalette(
        mode = mode,
        tileColor = 0xFF111113.toInt(),
        tileColorTop = 0xFF1E1E22.toInt(),
        rimColor = 0xFFAAAAAA.toInt(),
        glyphColor = glyphColor,
        highlightColor = 0x22FFFFFF,
        usesMonochromeGlyph = mode != StyleMode.DARK,
        darkStyle = darkStyle,
        glyphHighlight = glyphColor,
        glyphShadow = glyphColor,
        accentColor = glyphColor
    )

    private fun alpha(color: Int): Int = (color ushr 24) and 0xFF

    private fun saturation(color: Int): Float {
        val r = ((color ushr 16) and 0xFF) / 255f
        val g = ((color ushr 8) and 0xFF) / 255f
        val b = (color and 0xFF) / 255f
        val hi = maxOf(r, g, b)
        val lo = minOf(r, g, b)
        return if (hi <= 0.0001f) 0f else (hi - lo) / hi
    }

    @Test
    fun subduedDark_keepsSaturationAtLeastOneAndColorsVibrant() {
        val matrix = ColorMatrices.subduedDarkMatrix()
        assertTrue(ColorMatrices.SUBDUED_DARK_SATURATION >= 1.0f)

        val vibrant = intArrayOf(
            0xFFD32F2F.toInt(),
            0xFF00C853.toInt(),
            0xFF2962FF.toInt(),
            0xFFFF6D00.toInt(),
            0xFFE91E63.toInt(),
            0xFF9C27B0.toInt(),
            0xFF00BCD4.toInt(),
            0xFFFFEB3B.toInt()
        )
        for (color in vibrant) {
            val out = ColorMatrices.transformColor(matrix, color)
            assertEquals(0xFF, alpha(out))
            val before = saturation(color)
            val after = saturation(out)
            assertTrue(
                "color ${color.toUInt().toString(16)} lost saturation: $before -> $after",
                after >= before - 0.001f
            )
            assertTrue("vibrant color should stay vibrant", after > 0.70f)
        }
    }

    @Test
    fun subduedDark_pureGrayStaysGrayAndAlphaIsPreserved() {
        val matrix = ColorMatrices.subduedDarkMatrix()
        val grays = intArrayOf(
            0xFF000000.toInt(),
            0xFF404040.toInt(),
            0xFF808080.toInt(),
            0xFFC0C0C0.toInt(),
            0xFFFFFFFF.toInt()
        )
        for (gray in grays) {
            val out = ColorMatrices.transformColor(matrix, gray)
            val r = (out ushr 16) and 0xFF
            val g = (out ushr 8) and 0xFF
            val b = out and 0xFF
            assertEquals("red/green mismatch for gray", r, g)
            assertEquals("green/blue mismatch for gray", g, b)
        }

        val halfAlpha = 0x80123456.toInt()
        val out = ColorMatrices.transformColor(matrix, halfAlpha)
        assertEquals(0x80, alpha(out))

        val transparent = ColorMatrices.transformColor(matrix, 0x00123456)
        assertEquals(0, alpha(transparent))
    }

    @Test
    fun legacyTint_preservesTransparentPixelsAndClampsRgb() {
        val darkPalette = palette(StyleMode.CLEAR_DARK, 0xFFF1F4FB.toInt(), darkStyle = true)
        val matrix = ColorMatrices.legacyTintMatrix(darkPalette)

        // Alpha=0 stays fully transparent.
        assertEquals(0, ColorMatrices.transformColor(matrix, 0x00000000))
        assertEquals(0, alpha(ColorMatrices.transformColor(matrix, 0x00FF00FF)))
        val pixels = intArrayOf(
            0x00000000,
            0x00FACADE,
            0x80FFFFFF.toInt(),
            0xFFFFFFFF.toInt(),
            0xFF000000.toInt(),
            0xFFFF0000.toInt(),
            0xFF00FF00.toInt(),
            0xFF0000FF.toInt()
        )
        ColorMatrices.applyToPixels(pixels, matrix)
        assertEquals(0, alpha(pixels[0]))
        assertEquals(0, alpha(pixels[1]))
        assertEquals(0x80, alpha(pixels[2]))
        for (p in pixels) {
            val r = (p ushr 16) and 0xFF
            val g = (p ushr 8) and 0xFF
            val b = p and 0xFF
            assertTrue(r in 0..255)
            assertTrue(g in 0..255)
            assertTrue(b in 0..255)
        }

        // The shared clamp path saturates overflowing / underflowing channels.
        val extreme = floatArrayOf(
            2f, 0f, 0f, 0f, 300f,
            0f, 2f, 0f, 0f, 300f,
            0f, 0f, -1f, 0f, -50f,
            0f, 0f, 0f, 1f, 0f
        )
        val clamped = ColorMatrices.transformColor(extreme, 0xFF336699.toInt())
        assertEquals(0xFF, (clamped ushr 24) and 0xFF)
        assertEquals(255, (clamped ushr 16) and 0xFF)
        assertEquals(255, (clamped ushr 8) and 0xFF)
        assertEquals(0, clamped and 0xFF)

        // Different modes produce genuinely different tint matrices.
        val lightPalette = palette(StyleMode.TINTED_LIGHT, 0xFF4F7DF3.toInt(), darkStyle = false)
        val tinted = ColorMatrices.transformColor(
            ColorMatrices.legacyTintMatrix(lightPalette),
            0xFF336699.toInt()
        )
        val dark = ColorMatrices.transformColor(matrix, 0xFF336699.toInt())
        assertNotEquals(tinted, dark)
    }
}

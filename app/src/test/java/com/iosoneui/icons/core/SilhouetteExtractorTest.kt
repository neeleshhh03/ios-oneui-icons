package com.iosoneui.icons.core

import com.iosoneui.icons.config.StyleMode
import com.iosoneui.icons.config.StylePalettes
import com.iosoneui.icons.config.ThemeConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot

class SilhouetteExtractorTest {

    private val size = 32
    private val palette = StylePalettes.resolve(ThemeConfig(mode = StyleMode.TINTED_LIGHT))

    private fun argbOpaque(r: Int, g: Int, b: Int): Int =
        0xFF000000.toInt() or (r.coerceIn(0, 255) shl 16) or
            (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    private fun alpha(color: Int): Int = (color ushr 24) and 0xFF

    private fun gradientPixels(w: Int = size, h: Int = size): IntArray {
        val out = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val t = (x + y) / (2f * (w + h - 2))
                val r = (20 + 230 * t).toInt()
                val g = (40 + 140 * (1f - t)).toInt()
                val b = (220 - 195 * t).toInt()
                out[y * w + x] = argbOpaque(r, g, b)
            }
        }
        return out
    }

    private fun splitHalfPixels(w: Int = size, h: Int = size): IntArray {
        val out = IntArray(w * h)
        val left = argbOpaque(30, 136, 229)
        val right = argbOpaque(229, 57, 53)
        for (y in 0 until h) {
            for (x in 0 until w) {
                out[y * w + x] = if (x < w / 2) left else right
            }
        }
        return out
    }

    private fun whiteOnColorPixels(w: Int = size, h: Int = size): IntArray {
        val out = IntArray(w * h)
        val bg = argbOpaque(21, 101, 192)
        val white = 0xFFFFFFFF.toInt()
        val cx = (w - 1) / 2f
        val cy = (h - 1) / 2f
        for (y in 0 until h) {
            for (x in 0 until w) {
                val dx = x - cx
                val dy = y - cy
                // White glyph (ring + dot) on a saturated color tile.
                val d = hypot(dx.toDouble(), dy.toDouble())
                val isGlyph = d in (w * 0.18)..(w * 0.34) || d < w * 0.10
                out[y * w + x] = if (isGlyph) white else bg
            }
        }
        return out
    }

    private fun radialFlowerPixels(
        foreground: Boolean,
        w: Int = size,
        h: Int = size
    ): IntArray {
        val out = IntArray(w * h)
        val cx = (w - 1) / 2f
        val cy = (h - 1) / 2f
        val petalA = argbOpaque(233, 30, 99)
        val petalB = argbOpaque(255, 152, 0)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val dx = x - cx
                val dy = y - cy
                val r = hypot(dx.toDouble(), dy.toDouble())
                val angle = atan2(dy.toDouble(), dx.toDouble())
                val petal = abs(cos(angle * 3.0))
                val inside = r < (3.0 + w * 0.34 * petal)
                val color = if (inside) {
                    if (petal > 0.5) petalA else petalB
                } else {
                    if (foreground) 0 else 0xFFFFFFFF.toInt()
                }
                out[y * w + x] = color
            }
        }
        return out
    }

    private fun quadrantFractions(
        mask: IntArray,
        pixels: IntArray,
        w: Int,
        h: Int
    ): Pair<Array<Float>, Float> {
        val visible = IntArray(4)
        val kept = IntArray(4)
        var totalVisible = 0
        var totalKept = 0
        val midX = w / 2
        val midY = h / 2
        for (y in 0 until h) {
            for (x in 0 until w) {
                val i = y * w + x
                if (alpha(pixels[i]) <= 16) continue
                val q = (if (y < midY) 0 else 2) + (if (x < midX) 0 else 1)
                visible[q]++
                totalVisible++
                if (mask[i] > 64) {
                    kept[q]++
                    totalKept++
                }
            }
        }
        val fractions = Array(4) { q ->
            if (visible[q] == 0) 1f else kept[q].toFloat() / visible[q]
        }
        val coverage = if (totalVisible == 0) 0f else totalKept.toFloat() / totalVisible
        return fractions to coverage
    }

    private fun hasCorruptedCornerCutout(
        mask: IntArray,
        pixels: IntArray,
        w: Int,
        h: Int
    ): Boolean {
        val (fractions, coverage) = quadrantFractions(mask, pixels, w, h)
        val strong = fractions.count { it > 0.25f }
        val missing = fractions.count { it < 0.02f }
        return coverage > 0.05f && missing >= 1 && strong >= 1
    }

    private fun assertSafeGlyph(
        name: String,
        pixels: IntArray,
        w: Int,
        h: Int,
        foreground: Boolean
    ) {
        val extraction = if (foreground) {
            SilhouetteExtractor.extractForeground(pixels, w, h)
        } else {
            SilhouetteExtractor.extractRaster(pixels, w, h)
        }
        assertEquals(w * h, extraction.mask.size)

        val kept = extraction.mask.count { it > 64 }
        assertTrue("$name returned an empty mask", kept > 0)
        assertTrue(
            "$name returned a solid full rectangle (kept=$kept of ${w * h})",
            kept < (w * h * 98) / 100
        )

        if (extraction.broken) {
            // Production falls back to a smooth luminance glyph inside the
            // native mask when the extractor flags a broken silhouette.
            val alphaMask = SilhouetteExtractor.alphaChannel(pixels)
            val glyph = SilhouetteExtractor.smoothLuminanceGlyphPixels(
                pixels = pixels,
                width = w,
                height = h,
                palette = palette,
                nativeMask = alphaMask
            )
            val visible = glyph.count { alpha(it) > 0 }
            assertTrue("$name fallback glyph is empty", visible > 0)
            val colors = glyph.asSequence()
                .filter { alpha(it) > 0 }
                .map { it and 0x00FFFFFF }
                .toSet()
            assertTrue("$name fallback lost luminance detail", colors.size > 1)
        } else {
            assertFalse(
                "$name returned a corrupted inverted corner cutout",
                hasCorruptedCornerCutout(extraction.mask, pixels, w, h)
            )
        }
    }

    @Test
    fun fullBleedPhotoGradient_neverReturnsEmptySolidOrCornerCutout() {
        assertSafeGlyph(
            name = "full-bleed gradient",
            pixels = gradientPixels(),
            w = size,
            h = size,
            foreground = false
        )
    }

    @Test
    fun splitHalfColoredIcon_neverReturnsEmptySolidOrCornerCutout() {
        assertSafeGlyph(
            name = "split half-colored HMA-OSS",
            pixels = splitHalfPixels(),
            w = size,
            h = size,
            foreground = false
        )
        // Also exercise the foreground-layer path.
        assertSafeGlyph(
            name = "split half-colored foreground",
            pixels = splitHalfPixels(),
            w = size,
            h = size,
            foreground = true
        )
    }

    @Test
    fun whiteOnColorIcon_neverReturnsEmptySolidOrCornerCutout() {
        assertSafeGlyph(
            name = "white-on-color",
            pixels = whiteOnColorPixels(),
            w = size,
            h = size,
            foreground = false
        )
    }

    @Test
    fun radialFlowerIcon_neverReturnsEmptySolidOrCornerCutout() {
        assertSafeGlyph(
            name = "radial flower raster (Gallery)",
            pixels = radialFlowerPixels(foreground = false),
            w = size,
            h = size,
            foreground = false
        )
        assertSafeGlyph(
            name = "radial flower foreground (Gallery)",
            pixels = radialFlowerPixels(foreground = true),
            w = size,
            h = size,
            foreground = true
        )
    }

    @Test
    fun smoothstep_isMonotonicAndBoundaryClamped() {
        assertEquals(0f, SilhouetteExtractor.smoothstep(0f, 1f, 0f), 0f)
        assertEquals(0.5f, SilhouetteExtractor.smoothstep(0f, 1f, 0.5f), 1e-6f)
        assertEquals(1f, SilhouetteExtractor.smoothstep(0f, 1f, 1f), 0f)
        assertEquals(0f, SilhouetteExtractor.smoothstep(0f, 1f, -0.5f), 0f)
        assertEquals(1f, SilhouetteExtractor.smoothstep(0f, 1f, 2f), 0f)

        var previous = -1f
        for (step in -10..30) {
            val x = step / 20f
            val y = SilhouetteExtractor.smoothstep(0f, 1f, x)
            assertTrue("smoothstep out of range at x=$x", y in 0f..1f)
            assertTrue("smoothstep not monotonic at x=$x: $previous -> $y", y >= previous - 1e-7f)
            previous = y
        }

        assertEquals(0f, SilhouetteExtractor.smoothstep(0.2f, 0.8f, 0.1f), 0f)
        assertEquals(1f, SilhouetteExtractor.smoothstep(0.2f, 0.8f, 0.9f), 0f)
        assertEquals(0.5f, SilhouetteExtractor.smoothstep(0.2f, 0.8f, 0.5f), 1e-6f)
    }

    @Test
    fun hashPixels_isDeterministicAndSensitiveToOnePixel() {
        val pixels = IntArray(256) { i ->
            argbOpaque((i * 37) and 0xFF, (i * 73 + 11) and 0xFF, (i * 19 + 5) and 0xFF)
        }
        val copy = pixels.copyOf()
        val hash = SilhouetteExtractor.hashPixels(pixels)
        assertEquals(hash, SilhouetteExtractor.hashPixels(copy))
        assertEquals(hash, SilhouetteExtractor.hashPixels(pixels.copyOf()))

        val changedColor = pixels.copyOf()
        changedColor[123] = changedColor[123] xor 0x0000FF00
        assertNotEquals(hash, SilhouetteExtractor.hashPixels(changedColor))

        val changedAlpha = pixels.copyOf()
        changedAlpha[7] = changedAlpha[7] xor 0x80000000.toInt()
        assertNotEquals(hash, SilhouetteExtractor.hashPixels(changedAlpha))
    }
}

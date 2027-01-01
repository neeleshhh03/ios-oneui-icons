package com.iosoneui.icons.config

import com.iosoneui.icons.core.WallpaperTone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StylePaletteTest {

    private fun alpha(color: Int): Int = (color ushr 24) and 0xFF

    private fun saturation(color: Int): Float {
        val r = ((color ushr 16) and 0xFF) / 255f
        val g = ((color ushr 8) and 0xFF) / 255f
        val b = (color and 0xFF) / 255f
        val hi = maxOf(r, g, b)
        val lo = minOf(r, g, b)
        return if (hi <= 0.0001f) 0f else (hi - lo) / hi
    }

    private fun state(
        primary: Int,
        secondary: Int,
        tertiary: Int,
        isDark: Boolean,
        accent: Int,
        suggestedAlpha: Float = 0.62f
    ) = WallpaperTone.State(
        primaryColor = primary,
        secondaryColor = secondary,
        tertiaryColor = tertiary,
        luminance = StylePalettes.relativeLuminance(primary),
        isDark = isDark,
        suggestedGlassAlpha = suggestedAlpha,
        accentColor = accent,
        wallpaperId = if (isDark) 2 else 1,
        timestamp = 1_000L
    )

    private val brightBlue = state(
        primary = 0xFF1E88E5.toInt(),
        secondary = 0xFF42A5F5.toInt(),
        tertiary = 0xFF90CAF9.toInt(),
        isDark = false,
        accent = 0xFF1E88E5.toInt()
    )

    private val darkWarmRed = state(
        primary = 0xFF6D1B12.toInt(),
        secondary = 0xFF8E2A1A.toInt(),
        tertiary = 0xFFB33A24.toInt(),
        isDark = true,
        accent = 0xFFE53935.toInt()
    )

    @Test
    fun default_isTransparentPassThrough() {
        val palette = StylePalettes.resolve(
            config = ThemeConfig(mode = StyleMode.DEFAULT),
            wallpaper = brightBlue
        )

        assertEquals(0, palette.tileColor)
        assertEquals(0, palette.tileColorTop)
        assertEquals(0, palette.tileColorMid)
        assertEquals(0, palette.tileColorBottom)
        assertEquals(0, palette.rimColor)
        assertEquals(0, palette.rimTopLeft)
        assertEquals(0, palette.rimBottomRight)
        assertEquals(0, palette.highlightColor)
        assertEquals(0xFFFFFFFF.toInt(), palette.glyphColor)
        assertFalse(palette.usesMonochromeGlyph)
        assertFalse(palette.darkStyle)
        assertFalse(palette.useWallpaperTint)
        assertFalse(palette.fluxDark)
    }

    @Test
    fun dark_usesDeepObsidianTileAndKeepsVibrantGlyphHue() {
        val vividBlue = state(
            primary = 0xFF0066FF.toInt(),
            secondary = 0xFF3399FF.toInt(),
            tertiary = 0xFF66CCFF.toInt(),
            isDark = true,
            accent = 0xFF0066FF.toInt()
        )
        val palette = StylePalettes.resolve(
            config = ThemeConfig(mode = StyleMode.DARK),
            wallpaper = vividBlue
        )

        assertTrue(StylePalettes.relativeLuminance(palette.tileColor) < 0.08f)
        assertTrue(StylePalettes.relativeLuminance(palette.tileColorTop) < 0.08f)
        assertTrue(StylePalettes.relativeLuminance(palette.tileColorMid) < 0.08f)
        assertTrue(StylePalettes.relativeLuminance(palette.tileColorBottom) < 0.08f)
        assertTrue(palette.darkStyle)
        assertFalse(palette.usesMonochromeGlyph)

        // Dark mode keeps the vivid wallpaper accent and a hued fallback glyph
        // instead of collapsing to desaturated grayscale.
        assertEquals(vividBlue.accentColor, palette.accentColor)
        assertTrue(saturation(palette.accentColor) > 0.5f)
        assertTrue(
            "DARK fallback glyph must keep a hue, not grayscale: sat=${saturation(palette.glyphColor)}",
            saturation(palette.glyphColor) > 0.04f
        )
        val glyphChroma = maxOf(
            (palette.glyphColor ushr 16) and 0xFF,
            (palette.glyphColor ushr 8) and 0xFF,
            palette.glyphColor and 0xFF
        ) - minOf(
            (palette.glyphColor ushr 16) and 0xFF,
            (palette.glyphColor ushr 8) and 0xFF,
            palette.glyphColor and 0xFF
        )
        assertTrue("DARK glyph should not be pure gray", glyphChroma >= 4)
    }

    @Test
    fun clearTintedAndFluxReactToWallpaperToneState() {
        val modes = listOf(
            StyleMode.CLEAR_LIGHT,
            StyleMode.CLEAR_DARK,
            StyleMode.TINTED_LIGHT,
            StyleMode.TINTED_DARK,
            StyleMode.FLUX
        )

        for (mode in modes) {
            val config = ThemeConfig(mode = mode)
            val blue = StylePalettes.resolve(config, wallpaper = brightBlue)
            val red = StylePalettes.resolve(config, wallpaper = darkWarmRed)

            assertNotEquals("$mode tile bottom should change", blue.tileColor, red.tileColor)
            assertNotEquals("$mode tile top should change", blue.tileColorTop, red.tileColorTop)
            assertNotEquals("$mode tile mid should change", blue.tileColorMid, red.tileColorMid)
            assertNotEquals("$mode tile bottom stop should change", blue.tileColorBottom, red.tileColorBottom)
            assertNotEquals("$mode top-left rim should change", blue.rimTopLeft, red.rimTopLeft)
            assertNotEquals("$mode bottom-right rim should change", blue.rimBottomRight, red.rimBottomRight)
            assertNotEquals("$mode accent should change", blue.accentColor, red.accentColor)
            assertTrue(
                "$mode palette should visibly react to wallpaper tone",
                StylePalettes.colorDistance(blue.tileColorTop, red.tileColorTop) > 0.01f
            )
            assertTrue(blue.useWallpaperTint)
            assertTrue(red.useWallpaperTint)
        }
    }

    @Test
    fun flux_flipsPolarityWithWallpaperStateAndLegacyOverride() {
        val config = ThemeConfig(mode = StyleMode.FLUX)

        val bluePalette = StylePalettes.resolve(config, wallpaper = brightBlue)
        assertFalse(bluePalette.fluxDark)
        assertFalse(bluePalette.darkStyle)

        val redPalette = StylePalettes.resolve(config, wallpaper = darkWarmRed)
        assertTrue(redPalette.fluxDark)
        assertTrue(redPalette.darkStyle)

        // Wallpaper state wins over the legacy flag when supplied.
        val wallpaperWins = StylePalettes.resolve(
            config = config,
            wallpaper = darkWarmRed,
            fluxDarkForWallpaper = false
        )
        assertTrue(wallpaperWins.fluxDark)

        // Legacy overload without wallpaper still honours the explicit flag.
        val forcedDark = StylePalettes.resolve(
            config = config,
            wallpaper = null,
            fluxDarkForWallpaper = true
        )
        assertTrue(forcedDark.fluxDark)

        val forcedLight = StylePalettes.resolve(
            config = config,
            wallpaper = null,
            fluxDarkForWallpaper = false
        )
        assertFalse(forcedLight.fluxDark)
    }

    @Test
    fun manualTintOverrideOnlyWhenExplicitlySet() {
        val modes = listOf(
            StyleMode.DARK,
            StyleMode.CLEAR_LIGHT,
            StyleMode.CLEAR_DARK,
            StyleMode.TINTED_LIGHT,
            StyleMode.TINTED_DARK,
            StyleMode.FLUX
        )
        val manualHex = "#FF6600"
        val manualColor = ThemeConfig.parseTint(manualHex)

        for (mode in modes) {
            val auto = StylePalettes.resolve(
                config = ThemeConfig(mode = mode),
                wallpaper = brightBlue
            )
            assertEquals(
                "$mode must use wallpaper accent while tint is default",
                brightBlue.accentColor,
                auto.accentColor
            )

            val manual = StylePalettes.resolve(
                config = ThemeConfig(mode = mode, tintHex = manualHex),
                wallpaper = brightBlue
            )
            assertEquals(
                "$mode must prefer an explicitly chosen manual tint",
                manualColor,
                manual.accentColor
            )
            assertNotEquals(
                "$mode manual tint must differ from wallpaper accent",
                auto.accentColor,
                manual.accentColor
            )
        }

        val tintedAuto = StylePalettes.resolve(
            ThemeConfig(mode = StyleMode.TINTED_LIGHT),
            wallpaper = brightBlue
        )
        val tintedManual = StylePalettes.resolve(
            ThemeConfig(mode = StyleMode.TINTED_LIGHT, tintHex = manualHex),
            wallpaper = brightBlue
        )
        assertTrue(tintedAuto.useWallpaperTint)
        assertFalse(tintedManual.useWallpaperTint)
        assertNotEquals(tintedAuto.tileColorTop, tintedManual.tileColorTop)
    }

    @Test
    fun glassOpacity_isClampedTo015Through095() {
        assertEquals(0.15f, ThemeConfig.clampOpacity(0f), 0.0001f)
        assertEquals(0.15f, ThemeConfig.clampOpacity(-5f), 0.0001f)
        assertEquals(0.95f, ThemeConfig.clampOpacity(1f), 0.0001f)
        assertEquals(0.95f, ThemeConfig.clampOpacity(25f), 0.0001f)
        assertEquals(ThemeConfig.DEFAULT_OPACITY, ThemeConfig.clampOpacity(Float.NaN), 0.0001f)

        assertEquals(0.15f, ThemeConfig(glassOpacity = 0f).normalizedOpacity, 0.0001f)
        assertEquals(0.95f, ThemeConfig(glassOpacity = 4f).normalizedOpacity, 0.0001f)

        val low = StylePalettes.resolve(
            ThemeConfig(mode = StyleMode.CLEAR_LIGHT, glassOpacity = 0.01f)
        )
        val high = StylePalettes.resolve(
            ThemeConfig(mode = StyleMode.CLEAR_LIGHT, glassOpacity = 3f)
        )
        assertEquals(38, alpha(low.tileColor))
        assertEquals(242, alpha(high.tileColor))

        // Even with an out-of-range wallpaper suggestion the resolved glass
        // alpha stays inside the 0.15..0.95 envelope.
        val lowSuggested = brightBlue.copy(suggestedGlassAlpha = -2f)
        val highSuggested = brightBlue.copy(suggestedGlassAlpha = 5f)
        val lowMixed = StylePalettes.resolve(
            ThemeConfig(mode = StyleMode.CLEAR_LIGHT, glassOpacity = 0.15f),
            wallpaper = lowSuggested
        )
        val highMixed = StylePalettes.resolve(
            ThemeConfig(mode = StyleMode.CLEAR_LIGHT, glassOpacity = 0.95f),
            wallpaper = highSuggested
        )
        assertEquals(38, alpha(lowMixed.tileColor))
        assertEquals(242, alpha(highMixed.tileColor))
    }
}

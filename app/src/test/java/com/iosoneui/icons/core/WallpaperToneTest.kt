package com.iosoneui.icons.core

import com.iosoneui.icons.config.StylePalettes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperToneTest {

    @Test
    fun pickAccentColor_prefersMostSaturatedCandidateOverMuddyGray() {
        val gray = 0xFF808080.toInt()
        val muddyBrown = 0xFF7A7168.toInt()
        val vividGreen = 0xFF00C853.toInt()
        val vividBlue = 0xFF1E88E5.toInt()

        // Vivid color wins regardless of which slot it occupies.
        assertEquals(vividGreen, WallpaperTone.pickAccentColor(gray, muddyBrown, vividGreen))
        assertEquals(vividGreen, WallpaperTone.pickAccentColor(vividGreen, gray, muddyBrown))
        assertEquals(vividGreen, WallpaperTone.pickAccentColor(muddyBrown, vividGreen, gray))

        // Primary is muddy; secondary is the only vivid candidate.
        assertEquals(
            vividBlue,
            WallpaperTone.pickAccentColor(0xFF6E6E6E.toInt(), vividBlue, 0xFF8A8A8A.toInt())
        )

        // All neutral fallback still returns a valid candidate rather than 0.
        val neutral = WallpaperTone.pickAccentColor(gray, 0xFF707070.toInt(), 0xFF909090.toInt())
        assertTrue(neutral in intArrayOf(gray, 0xFF707070.toInt(), 0xFF909090.toInt()))
    }

    @Test
    fun buildState_computesIsDarkPolarityForLightAndDarkWallpapers() {
        val light = WallpaperTone.buildState(
            primary = 0xFFF2F2F2.toInt(),
            secondary = 0xFF90CAF9.toInt(),
            tertiary = 0xFFE0E0E0.toInt(),
            wallpaperId = 11,
            now = 1_000L
        )
        assertFalse(light.isDark)
        assertFalse(light.fluxDark)
        assertEquals(StylePalettes.relativeLuminance(light.primaryColor), light.luminance, 1e-6f)
        assertEquals("light wallpaper should pick the vivid secondary as accent", 0xFF90CAF9.toInt(), light.accentColor)
        assertTrue(light.suggestedGlassAlpha in 0.42f..0.76f)

        val dark = WallpaperTone.buildState(
            primary = 0xFF101014.toInt(),
            secondary = 0xFF5A1A12.toInt(),
            tertiary = 0xFF2A0E0B.toInt(),
            wallpaperId = 22,
            now = 2_000L
        )
        assertTrue(dark.isDark)
        assertTrue(dark.fluxDark)
        assertEquals(StylePalettes.relativeLuminance(dark.primaryColor), dark.luminance, 1e-6f)
        assertEquals("dark wallpaper should pick the vivid secondary as accent", 0xFF5A1A12.toInt(), dark.accentColor)
        assertTrue(dark.suggestedGlassAlpha in 0.42f..0.76f)

        // Around the luminance threshold: medium-light is light, near-black is dark.
        val mediumLight = WallpaperTone.buildState(
            primary = 0xFFCCCCCC.toInt(),
            secondary = 0xFFDDDDDD.toInt(),
            tertiary = 0xFFEEEEEE.toInt(),
            wallpaperId = 33,
            now = 3_000L
        )
        assertFalse(mediumLight.isDark)

        val mediumDark = WallpaperTone.buildState(
            primary = 0xFF202020.toInt(),
            secondary = 0xFF303030.toInt(),
            tertiary = 0xFF404040.toInt(),
            wallpaperId = 44,
            now = 4_000L
        )
        assertTrue(mediumDark.isDark)
        assertEquals(mediumDark.isDark, mediumDark.fluxDark)
    }
}

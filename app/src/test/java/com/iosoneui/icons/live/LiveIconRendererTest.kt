package com.iosoneui.icons.live

import com.iosoneui.icons.config.StyleMode
import com.iosoneui.icons.config.StylePalettes
import com.iosoneui.icons.config.ThemeConfig
import com.iosoneui.icons.core.WallpaperTone
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class LiveIconRendererTest {

    private fun state(
        primary: Int,
        secondary: Int,
        tertiary: Int,
        isDark: Boolean,
        accent: Int
    ) = WallpaperTone.State(
        primaryColor = primary,
        secondaryColor = secondary,
        tertiaryColor = tertiary,
        luminance = StylePalettes.relativeLuminance(primary),
        isDark = isDark,
        suggestedGlassAlpha = 0.60f,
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

    private fun palette(mode: StyleMode, wallpaper: WallpaperTone.State) =
        StylePalettes.resolve(ThemeConfig(mode = mode), wallpaper = wallpaper)

    @Test
    fun styleHash_differsAcrossModesTintOpacityAndSecondsHand() {
        val perModeHashes = StyleMode.entries.map { mode ->
            ThemeConfig(mode = mode).styleHash
        }
        assertEquals(
            "styleHash must be unique for every style mode",
            StyleMode.entries.size,
            perModeHashes.toSet().size
        )
        assertEquals(
            "styleHash must be deterministic",
            ThemeConfig(mode = StyleMode.FLUX).styleHash,
            ThemeConfig(mode = StyleMode.FLUX).styleHash
        )

        val base = ThemeConfig(mode = StyleMode.TINTED_LIGHT)
        assertNotEquals(base.styleHash, base.copy(tintHex = "#FF6600").styleHash)
        assertNotEquals(base.styleHash, base.copy(glassOpacity = 0.30f).styleHash)
        assertNotEquals(base.styleHash, base.copy(secondHand = false).styleHash)
        assertNotEquals(
            base.styleHash,
            base.copy(mode = StyleMode.TINTED_DARK).styleHash
        )
    }

    @Test
    fun backgroundCacheKey_differsAcrossModesAndWallpaperTones() {
        val maskHash = 0x5A17C0DEL
        val keysByMode = StyleMode.entries.map { mode ->
            LiveIconKeys.backgroundKey(maskHash, 64, 64, palette(mode, brightBlue))
        }
        assertEquals(
            "background cache key must differ across modes",
            StyleMode.entries.size,
            keysByMode.toSet().size
        )

        val themedModes = listOf(
            StyleMode.DARK,
            StyleMode.CLEAR_LIGHT,
            StyleMode.CLEAR_DARK,
            StyleMode.TINTED_LIGHT,
            StyleMode.TINTED_DARK,
            StyleMode.FLUX
        )
        for (mode in themedModes) {
            val blue = LiveIconKeys.backgroundKey(maskHash, 64, 64, palette(mode, brightBlue))
            val red = LiveIconKeys.backgroundKey(maskHash, 64, 64, palette(mode, darkWarmRed))
            assertNotEquals("$mode background key must react to wallpaper tone", blue, red)
        }

        val fluxBlue = palette(StyleMode.FLUX, brightBlue)
        val baseKey = LiveIconKeys.backgroundKey(maskHash, 64, 64, fluxBlue)
        assertNotEquals(baseKey, LiveIconKeys.backgroundKey(maskHash + 1, 64, 64, fluxBlue))
        assertNotEquals(baseKey, LiveIconKeys.backgroundKey(maskHash, 48, 48, fluxBlue))
    }

    @Test
    fun clockAndCalendarCacheKeys_invalidateForSecondsHandMinuteAndDay() {
        val palette = palette(StyleMode.CLEAR_LIGHT, brightBlue)
        val bgKey = LiveIconKeys.backgroundKey(42L, 48, 48, palette)

        val t0 = LocalDateTime.of(2027, 1, 1, 10, 30, 15)
        val sameTime = LocalDateTime.of(2027, 1, 1, 10, 30, 15)
        val nextSecond = LocalDateTime.of(2027, 1, 1, 10, 30, 16)
        val nextMinute = LocalDateTime.of(2027, 1, 1, 10, 31, 15)
        val nextDay = LocalDateTime.of(2027, 1, 2, 10, 30, 15)

        val withSeconds = ThemeConfig(mode = StyleMode.CLEAR_LIGHT, secondHand = true)
        val withoutSeconds = ThemeConfig(mode = StyleMode.CLEAR_LIGHT, secondHand = false)

        fun clockKey(now: LocalDateTime, config: ThemeConfig, p: com.iosoneui.icons.config.StylePalette = palette): String =
            LiveIconKeys.faceKey(bgKey, LiveIconRenderer.Kind.CLOCK, now, config, p)

        fun calendarKey(now: LocalDateTime, config: ThemeConfig, p: com.iosoneui.icons.config.StylePalette = palette): String =
            LiveIconKeys.faceKey(bgKey, LiveIconRenderer.Kind.CALENDAR, now, config, p)

        val clockWith = clockKey(t0, withSeconds)
        assertEquals(clockWith, clockKey(sameTime, withSeconds))
        assertNotEquals(
            "clock with seconds hand must invalidate every second",
            clockWith,
            clockKey(nextSecond, withSeconds)
        )
        assertNotEquals(
            "clock must invalidate when the minute changes",
            clockWith,
            clockKey(nextMinute, withSeconds)
        )

        val clockWithout = clockKey(t0, withoutSeconds)
        assertEquals(
            "clock without seconds hand must stay stable within the same minute",
            clockWithout,
            clockKey(nextSecond, withoutSeconds)
        )
        assertNotEquals(
            "clock must still invalidate when the minute changes without seconds",
            clockWithout,
            clockKey(nextMinute, withoutSeconds)
        )
        assertNotEquals(
            "seconds-hand toggle must invalidate the clock face key",
            clockWith,
            clockWithout
        )
        assertNotEquals(
            "clock and calendar must not share face keys",
            clockWith,
            calendarKey(t0, withSeconds)
        )

        val calendarDay1 = calendarKey(t0, withSeconds)
        val calendarDay1Later = calendarKey(t0.withHour(23).withMinute(59), withSeconds)
        assertEquals(
            "calendar must stay stable within the same day",
            calendarDay1,
            calendarDay1Later
        )
        assertNotEquals(
            "calendar must invalidate on day change",
            calendarDay1,
            calendarKey(nextDay, withSeconds)
        )

        // Wallpaper tone changes must flow through face keys as well.
        val redPalette = palette(StyleMode.CLEAR_LIGHT, darkWarmRed)
        val redBgKey = LiveIconKeys.backgroundKey(42L, 48, 48, redPalette)
        val redClock = LiveIconKeys.faceKey(
            redBgKey,
            LiveIconRenderer.Kind.CLOCK,
            t0,
            withSeconds,
            redPalette
        )
        assertNotEquals(clockWith, redClock)
    }
}

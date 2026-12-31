package com.iosoneui.icons.config

import android.graphics.Color
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Resolved colors for one style pass. All colors are ARGB.
 */
data class StylePalette(
    val mode: StyleMode,
    val tileColor: Int,
    val tileColorTop: Int,
    val rimColor: Int,
    val glyphColor: Int,
    val highlightColor: Int,
    val usesMonochromeGlyph: Boolean,
    val darkStyle: Boolean,
    val fluxDark: Boolean = false
)

/**
 * Color utilities and palette resolution for every mode.
 */
object StylePalettes {
    const val DARK_TILE = 0xFF1C1C1E.toInt()

    /**
     * @param fluxDarkForWallpaper when [StyleMode.FLUX] is active, whether the
     * current wallpaper is dark (luminance below 0.5). Ignored for other modes.
     * @param wallpaperColor dominant wallpaper color for FLUX glass tinting.
     */
    fun resolve(
        config: ThemeConfig,
        fluxDarkForWallpaper: Boolean = false,
        wallpaperColor: Int? = null
    ): StylePalette {
        val opacity = config.normalizedOpacity
        val accent = if (config.mode == StyleMode.FLUX && wallpaperColor != null) {
            wallpaperColor
        } else {
            config.tintColor
        }
        val alpha = (opacity.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)

        return when (config.mode) {
            StyleMode.DEFAULT -> StylePalette(
                mode = config.mode,
                tileColor = Color.TRANSPARENT,
                tileColorTop = Color.TRANSPARENT,
                rimColor = Color.TRANSPARENT,
                glyphColor = Color.WHITE,
                highlightColor = Color.TRANSPARENT,
                usesMonochromeGlyph = false,
                darkStyle = false
            )

            StyleMode.DARK -> StylePalette(
                mode = config.mode,
                tileColor = DARK_TILE,
                tileColorTop = blend(DARK_TILE, 0xFFFFFFFF.toInt(), 0.08f),
                rimColor = withAlpha(Color.WHITE, 0.14f),
                // Subdued original artwork; glyphColor is only used for silhouette fallbacks.
                glyphColor = blend(Color.WHITE, accent, 0.18f),
                highlightColor = withAlpha(Color.WHITE, 0.06f),
                usesMonochromeGlyph = false,
                darkStyle = true
            )

            StyleMode.CLEAR_LIGHT -> StylePalette(
                mode = config.mode,
                tileColor = argb(alpha, 236, 241, 249),
                tileColorTop = argb(alpha, 255, 255, 255),
                rimColor = argb(178, 255, 255, 255),
                glyphColor = 0xFF3B4454.toInt(), // slate monochrome
                highlightColor = argb(96, 255, 255, 255),
                usesMonochromeGlyph = true,
                darkStyle = false
            )

            StyleMode.CLEAR_DARK -> StylePalette(
                mode = config.mode,
                tileColor = argb(alpha, 22, 24, 30),
                tileColorTop = argb(alpha, 42, 46, 56),
                rimColor = argb(74, 255, 255, 255),
                glyphColor = 0xFFF4F6FA.toInt(), // white monochrome
                highlightColor = argb(40, 255, 255, 255),
                usesMonochromeGlyph = true,
                darkStyle = true
            )

            StyleMode.TINTED_LIGHT -> StylePalette(
                mode = config.mode,
                tileColor = withAlpha(blend(0xFFF4F6FA.toInt(), accent, 0.16f), alpha / 255f),
                tileColorTop = withAlpha(blend(0xFFFFFFFF.toInt(), accent, 0.08f), alpha / 255f),
                rimColor = withAlpha(blend(0xFFFFFFFF.toInt(), accent, 0.35f), 0.62f),
                glyphColor = darken(accent, 0.46f),
                highlightColor = withAlpha(blend(0xFFFFFFFF.toInt(), accent, 0.1f), 0.42f),
                usesMonochromeGlyph = true,
                darkStyle = false
            )

            StyleMode.TINTED_DARK -> StylePalette(
                mode = config.mode,
                tileColor = withAlpha(blend(0xFF0F1116.toInt(), accent, 0.24f), alpha / 255f),
                tileColorTop = withAlpha(blend(0xFF232733.toInt(), accent, 0.26f), alpha / 255f),
                rimColor = withAlpha(lighten(accent, 0.55f), 0.30f),
                glyphColor = lighten(accent, 0.62f),
                highlightColor = withAlpha(lighten(accent, 0.6f), 0.16f),
                usesMonochromeGlyph = true,
                darkStyle = true
            )

            StyleMode.FLUX -> {
                if (fluxDarkForWallpaper) {
                    StylePalette(
                        mode = config.mode,
                        tileColor = withAlpha(blend(0xFF101218.toInt(), accent, 0.16f), alpha / 255f),
                        tileColorTop = withAlpha(blend(0xFF2B3040.toInt(), accent, 0.18f), alpha / 255f),
                        rimColor = withAlpha(lighten(accent, 0.55f), 0.30f),
                        glyphColor = 0xFFF7F9FF.toInt(),
                        highlightColor = withAlpha(Color.WHITE, 0.14f),
                        usesMonochromeGlyph = true,
                        darkStyle = true,
                        fluxDark = true
                    )
                } else {
                    val glyph = if (relativeLuminance(accent) > 0.42f) {
                        darken(accent, 0.55f)
                    } else {
                        0xFF222B3B.toInt()
                    }
                    StylePalette(
                        mode = config.mode,
                        tileColor = withAlpha(blend(0xFFF1F5FC.toInt(), accent, 0.14f), alpha / 255f),
                        tileColorTop = withAlpha(blend(0xFFFFFFFF.toInt(), accent, 0.06f), alpha / 255f),
                        rimColor = withAlpha(blend(0xFFFFFFFF.toInt(), accent, 0.25f), 0.66f),
                        glyphColor = glyph,
                        highlightColor = withAlpha(Color.WHITE, 0.45f),
                        usesMonochromeGlyph = true,
                        darkStyle = false,
                        fluxDark = false
                    )
                }
            }
        }
    }

    fun argb(alpha: Int, r: Int, g: Int, b: Int): Int =
        (alpha.coerceIn(0, 255) shl 24) or
            (r.coerceIn(0, 255) shl 16) or
            (g.coerceIn(0, 255) shl 8) or
            b.coerceIn(0, 255)

    fun withAlpha(color: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255f).roundToInt()
        return (a shl 24) or (color and 0x00FFFFFF)
    }

    /** Blends [fg] over [bg]; ratio 0 = bg, 1 = fg. Alpha ignored. */
    fun blend(bg: Int, fg: Int, ratio: Float): Int {
        val t = ratio.coerceIn(0f, 1f)
        val r = (Color.red(bg) * (1f - t) + Color.red(fg) * t).roundToInt()
        val g = (Color.green(bg) * (1f - t) + Color.green(fg) * t).roundToInt()
        val b = (Color.blue(bg) * (1f - t) + Color.blue(fg) * t).roundToInt()
        return argb(255, r, g, b)
    }

    fun lighten(color: Int, amount: Float): Int = blend(color, 0xFFFFFFFF.toInt(), amount)

    fun darken(color: Int, amount: Float): Int = blend(color, 0xFF000000.toInt(), amount)

    fun relativeLuminance(color: Int): Float {
        fun channel(c: Int): Float {
            val s = c / 255f
            return if (s <= 0.03928f) s / 12.92f else ((s + 0.055f) / 1.055f).pow(2.4f)
        }
        return 0.2126f * channel(Color.red(color)) +
            0.7152f * channel(Color.green(color)) +
            0.0722f * channel(Color.blue(color))
    }

    fun isDark(color: Int): Boolean = relativeLuminance(color) < 0.45f

    /** Perceptual-ish color distance in 0..1 range, ignoring alpha. */
    fun colorDistance(a: Int, b: Int): Float {
        val dh = max(Color.red(a), Color.red(b)) - min(Color.red(a), Color.red(b))
        val dg = max(Color.green(a), Color.green(b)) - min(Color.green(a), Color.green(b))
        val db = max(Color.blue(a), Color.blue(b)) - min(Color.blue(a), Color.blue(b))
        // Weighted Euclidean distance, normalized by sqrt(3)*255.
        return kotlin.math.sqrt((dh * dh * 0.9f + dg * dg * 1.2f + db * db * 0.7f) / 3f) / 255f
    }
}

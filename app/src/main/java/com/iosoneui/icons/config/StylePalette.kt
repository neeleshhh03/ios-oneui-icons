package com.iosoneui.icons.config

import com.iosoneui.icons.core.Argb
import com.iosoneui.icons.core.WallpaperTone
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Resolved colors for one style pass. All colors are ARGB.
 *
 * The extended fields (mid/bottom gradient stops, directional rim colors and
 * glyph shading colors) are shared by [TileDrawable], StyleEngine's adaptive
 * paths, BitmapThemeRenderer and the live Clock/Calendar renderer so every
 * surface renders the exact same Liquid Glass stack.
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
    val fluxDark: Boolean = false,
    val tileColorMid: Int = tileColor,
    val tileColorBottom: Int = tileColor,
    val rimTopLeft: Int = rimColor,
    val rimBottomRight: Int = rimColor,
    val glyphHighlight: Int = glyphColor,
    val glyphShadow: Int = glyphColor,
    val useWallpaperTint: Boolean = false,
    val accentColor: Int = glyphColor
)

/**
 * Color utilities and palette resolution for every mode.
 */
object StylePalettes {
    const val DARK_TILE = 0xFF111113.toInt()
    const val DARK_TILE_TOP = 0xFF1E1E22.toInt()
    const val DARK_TILE_MID = 0xFF17171A.toInt()

    /**
     * Resolve the full iOS 26 palette for [config], adapting to the current
     * wallpaper tone state for every mode (not only Flux).
     *
     * @param wallpaper rich wallpaper tone state from [WallpaperTone.state].
     * @param fluxDarkForWallpaper backwards-compatible Flux polarity override
     * when no [wallpaper] state is supplied.
     * @param wallpaperColor backwards-compatible dominant wallpaper color.
     */
    fun resolve(
        config: ThemeConfig,
        wallpaper: WallpaperTone.State? = null,
        fluxDarkForWallpaper: Boolean = wallpaper?.isDark ?: false,
        wallpaperColor: Int? = null
    ): StylePalette {
        val opacity = effectiveOpacity(config, wallpaper)
        val alpha = (opacity.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)

        val primary = wallpaper?.primaryColor ?: wallpaperColor ?: config.tintColor
        val secondary = wallpaper?.secondaryColor ?: primary
        val tertiary = wallpaper?.tertiaryColor ?: secondary
        val wallpaperHasTint = wallpaper != null || wallpaperColor != null

        val manualTint = ThemeConfig.normalizeTint(config.tintHex) != ThemeConfig.DEFAULT_TINT
        val wallpaperAccent = wallpaper?.accentColor?.takeIf { !isMuddy(it) }
        val autoTint = !manualTint && wallpaperAccent != null
        val tintAccent = when {
            manualTint -> config.tintColor
            wallpaperAccent != null -> wallpaperAccent
            wallpaperColor != null && !isMuddy(wallpaperColor) -> wallpaperColor
            else -> config.tintColor
        }
        val fluxAccent = when {
            manualTint -> config.tintColor
            !isMuddy(primary) -> primary
            else -> tintAccent
        }

        return when (config.mode) {
            StyleMode.DEFAULT -> StylePalette(
                mode = config.mode,
                tileColor = Argb.TRANSPARENT,
                tileColorTop = Argb.TRANSPARENT,
                tileColorMid = Argb.TRANSPARENT,
                tileColorBottom = Argb.TRANSPARENT,
                rimColor = Argb.TRANSPARENT,
                rimTopLeft = Argb.TRANSPARENT,
                rimBottomRight = Argb.TRANSPARENT,
                glyphColor = Argb.WHITE,
                glyphHighlight = Argb.WHITE,
                glyphShadow = Argb.WHITE,
                highlightColor = Argb.TRANSPARENT,
                usesMonochromeGlyph = false,
                darkStyle = false,
                useWallpaperTint = false,
                accentColor = config.tintColor
            )

            StyleMode.DARK -> {
                val top = DARK_TILE_TOP
                val mid = DARK_TILE_MID
                val bottom = DARK_TILE
                val rimTop = withAlpha(blend(0xFFFFFFFF.toInt(), secondary, 0.12f), 0.42f)
                val rimBottom = withAlpha(blend(0xFFFFFFFF.toInt(), primary, 0.10f), 0.28f)
                val glyph = blend(0xFFFFFFFF.toInt(), takeVivid(primary, tintAccent), 0.10f)
                StylePalette(
                    mode = config.mode,
                    tileColor = bottom,
                    tileColorTop = top,
                    tileColorMid = mid,
                    tileColorBottom = bottom,
                    rimColor = rimTop,
                    rimTopLeft = rimTop,
                    rimBottomRight = rimBottom,
                    // Original foreground artwork stays fully vibrant; these
                    // glyph colors are only used for silhouette fallbacks.
                    glyphColor = glyph,
                    glyphHighlight = 0xFFF8FAFF.toInt(),
                    glyphShadow = 0xFFB8C0CE.toInt(),
                    highlightColor = withAlpha(
                        blend(0xFFFFFFFF.toInt(), secondary, 0.12f),
                        0.10f
                    ),
                    usesMonochromeGlyph = false,
                    darkStyle = true,
                    useWallpaperTint = wallpaperHasTint,
                    accentColor = tintAccent
                )
            }

            StyleMode.CLEAR_LIGHT -> {
                val topRgb = blend(0xFFFFFFFF.toInt(), primary, 0.10f)
                val midRgb = blend(0xFFF0F3F8.toInt(), secondary, 0.12f)
                val bottomRgb = blend(0xFFDCE3EE.toInt(), primary, 0.14f)
                val rimTop = withAlpha(blend(0xFFFFFFFF.toInt(), secondary, 0.08f), 0.72f)
                val rimBottom = withAlpha(blend(0xFFFFFFFF.toInt(), primary, 0.18f), 0.34f)
                StylePalette(
                    mode = config.mode,
                    tileColor = withAlpha(bottomRgb, opacity),
                    tileColorTop = withAlpha(topRgb, opacity),
                    tileColorMid = withAlpha(midRgb, opacity),
                    tileColorBottom = withAlpha(bottomRgb, opacity),
                    rimColor = rimTop,
                    rimTopLeft = rimTop,
                    rimBottomRight = rimBottom,
                    glyphColor = 0xFF3B4454.toInt(), // shaded slate monochrome
                    glyphHighlight = 0xFF77869B.toInt(),
                    glyphShadow = 0xFF222935.toInt(),
                    highlightColor = withAlpha(blend(0xFFFFFFFF.toInt(), secondary, 0.05f), 0.52f),
                    usesMonochromeGlyph = true,
                    darkStyle = false,
                    useWallpaperTint = wallpaperHasTint,
                    accentColor = tintAccent
                )
            }

            StyleMode.CLEAR_DARK -> {
                val topRgb = blend(0xFF242833.toInt(), primary, 0.10f)
                val midRgb = blend(0xFF1B1E26.toInt(), secondary, 0.08f)
                val bottomRgb = blend(0xFF14161B.toInt(), primary, 0.06f)
                val rimTop = withAlpha(blend(0xFFE8F0FF.toInt(), secondary, 0.12f), 0.45f)
                val rimBottom = withAlpha(blend(0xFFDCE6FF.toInt(), primary, 0.10f), 0.26f)
                StylePalette(
                    mode = config.mode,
                    tileColor = withAlpha(bottomRgb, opacity),
                    tileColorTop = withAlpha(topRgb, opacity),
                    tileColorMid = withAlpha(midRgb, opacity),
                    tileColorBottom = withAlpha(bottomRgb, opacity),
                    rimColor = rimTop,
                    rimTopLeft = rimTop,
                    rimBottomRight = rimBottom,
                    glyphColor = 0xFFF1F4FB.toInt(), // luminous silver-white
                    glyphHighlight = 0xFFFFFFFF.toInt(),
                    glyphShadow = 0xFF9CA8BE.toInt(),
                    highlightColor = withAlpha(blend(0xFFFFFFFF.toInt(), secondary, 0.10f), 0.18f),
                    usesMonochromeGlyph = true,
                    darkStyle = true,
                    useWallpaperTint = wallpaperHasTint,
                    accentColor = tintAccent
                )
            }

            StyleMode.TINTED_LIGHT -> {
                val accent = tintAccent
                val topRgb = blend(0xFFFFFFFF.toInt(), accent, 0.10f)
                val midRgb = blend(0xFFF2F5FB.toInt(), accent, 0.16f)
                val bottomRgb = blend(0xFFE2E8F3.toInt(), accent, 0.20f)
                val rimTop = withAlpha(blend(0xFFFFFFFF.toInt(), accent, 0.15f), 0.72f)
                val rimBottom = withAlpha(blend(0xFFFFFFFF.toInt(), accent, 0.38f), 0.36f)
                val glyph = darken(accent, 0.42f)
                StylePalette(
                    mode = config.mode,
                    tileColor = withAlpha(bottomRgb, opacity),
                    tileColorTop = withAlpha(topRgb, opacity),
                    tileColorMid = withAlpha(midRgb, opacity),
                    tileColorBottom = withAlpha(bottomRgb, opacity),
                    rimColor = rimTop,
                    rimTopLeft = rimTop,
                    rimBottomRight = rimBottom,
                    glyphColor = glyph,
                    glyphHighlight = blend(lighten(accent, 0.12f), 0xFFFFFFFF.toInt(), 0.22f),
                    glyphShadow = darken(accent, 0.66f),
                    highlightColor = withAlpha(blend(0xFFFFFFFF.toInt(), accent, 0.10f), 0.48f),
                    usesMonochromeGlyph = true,
                    darkStyle = false,
                    useWallpaperTint = autoTint,
                    accentColor = accent
                )
            }

            StyleMode.TINTED_DARK -> {
                val accent = tintAccent
                val topRgb = blend(0xFF232733.toInt(), accent, 0.24f)
                val midRgb = blend(0xFF181B23.toInt(), accent, 0.20f)
                val bottomRgb = blend(0xFF0E1015.toInt(), accent, 0.16f)
                val rimTop = withAlpha(lighten(accent, 0.55f), 0.42f)
                val rimBottom = withAlpha(lighten(accent, 0.40f), 0.26f)
                val glyph = blend(lighten(accent, 0.50f), 0xFFFFFFFF.toInt(), 0.18f)
                StylePalette(
                    mode = config.mode,
                    tileColor = withAlpha(bottomRgb, opacity),
                    tileColorTop = withAlpha(topRgb, opacity),
                    tileColorMid = withAlpha(midRgb, opacity),
                    tileColorBottom = withAlpha(bottomRgb, opacity),
                    rimColor = rimTop,
                    rimTopLeft = rimTop,
                    rimBottomRight = rimBottom,
                    glyphColor = glyph,
                    glyphHighlight = blend(lighten(accent, 0.75f), 0xFFFFFFFF.toInt(), 0.55f),
                    glyphShadow = blend(darken(accent, 0.30f), lighten(accent, 0.20f), 0.35f),
                    highlightColor = withAlpha(lighten(accent, 0.60f), 0.16f),
                    usesMonochromeGlyph = true,
                    darkStyle = true,
                    useWallpaperTint = autoTint,
                    accentColor = accent
                )
            }

            StyleMode.FLUX -> {
                val fluxDark = if (wallpaper != null) wallpaper.isDark else fluxDarkForWallpaper
                if (fluxDark) {
                    // Multi-stop wallpaper gradient primary -> secondary ->
                    // tertiary, pulled into a deep liquid-glass range so the
                    // contrasting glyph stays crisp.
                    val topRgb = blend(0xFF14161F.toInt(), primary, 0.58f)
                    val midRgb = blend(0xFF0E1017.toInt(), secondary, 0.56f)
                    val bottomRgb = blend(0xFF08090D.toInt(), tertiary, 0.54f)
                    val tileAvg = (
                        relativeLuminance(topRgb) +
                            relativeLuminance(midRgb) +
                            relativeLuminance(bottomRgb)
                        ) / 3f
                    val glyph = if (tileAvg > 0.48f) {
                        blend(0xFF1B2230.toInt(), darken(primary, 0.55f), 0.25f)
                    } else {
                        blend(0xFFFFFFFF.toInt(), lighten(tertiary, 0.55f), 0.14f)
                    }
                    val rimTop = withAlpha(blend(0xFFFFFFFF.toInt(), primary, 0.20f), 0.42f)
                    val rimBottom = withAlpha(blend(0xFFFFFFFF.toInt(), secondary, 0.25f), 0.26f)
                    StylePalette(
                        mode = config.mode,
                        tileColor = withAlpha(bottomRgb, opacity),
                        tileColorTop = withAlpha(topRgb, opacity),
                        tileColorMid = withAlpha(midRgb, opacity),
                        tileColorBottom = withAlpha(bottomRgb, opacity),
                        rimColor = rimTop,
                        rimTopLeft = rimTop,
                        rimBottomRight = rimBottom,
                        glyphColor = glyph,
                        glyphHighlight = lighten(glyph, 0.30f),
                        glyphShadow = darken(glyph, 0.28f),
                        highlightColor = withAlpha(blend(0xFFFFFFFF.toInt(), primary, 0.15f), 0.22f),
                        usesMonochromeGlyph = true,
                        darkStyle = true,
                        fluxDark = true,
                        useWallpaperTint = wallpaperHasTint,
                        accentColor = fluxAccent
                    )
                } else {
                    val topRgb = blend(0xFFFFFFFF.toInt(), primary, 0.56f)
                    val midRgb = blend(0xFFF7F9FD.toInt(), secondary, 0.58f)
                    val bottomRgb = blend(0xFFEAF0F9.toInt(), tertiary, 0.60f)
                    val glyphBase = blend(primary, 0xFF1B2230.toInt(), 0.55f)
                    val glyph = darken(glyphBase, 0.32f)
                    val rimTop = withAlpha(blend(0xFFFFFFFF.toInt(), primary, 0.18f), 0.72f)
                    val rimBottom = withAlpha(blend(0xFFFFFFFF.toInt(), secondary, 0.30f), 0.36f)
                    StylePalette(
                        mode = config.mode,
                        tileColor = withAlpha(bottomRgb, opacity),
                        tileColorTop = withAlpha(topRgb, opacity),
                        tileColorMid = withAlpha(midRgb, opacity),
                        tileColorBottom = withAlpha(bottomRgb, opacity),
                        rimColor = rimTop,
                        rimTopLeft = rimTop,
                        rimBottomRight = rimBottom,
                        glyphColor = glyph,
                        glyphHighlight = lighten(glyph, 0.28f),
                        glyphShadow = darken(glyph, 0.45f),
                        highlightColor = withAlpha(blend(0xFFFFFFFF.toInt(), primary, 0.10f), 0.50f),
                        usesMonochromeGlyph = true,
                        darkStyle = false,
                        fluxDark = false,
                        useWallpaperTint = wallpaperHasTint,
                        accentColor = fluxAccent
                    )
                }
            }
        }
    }

    /** Backwards-compatible overload for callers that pass Flux flags only. */
    fun resolve(
        config: ThemeConfig,
        fluxDarkForWallpaper: Boolean,
        wallpaperColor: Int? = null
    ): StylePalette = resolve(
        config = config,
        wallpaper = null,
        fluxDarkForWallpaper = fluxDarkForWallpaper,
        wallpaperColor = wallpaperColor
    )

    private fun effectiveOpacity(config: ThemeConfig, wallpaper: WallpaperTone.State?): Float {
        val user = config.normalizedOpacity
        val suggested = wallpaper?.suggestedGlassAlpha ?: return user
        return (user * 0.72f + suggested * 0.28f)
            .coerceIn(ThemeConfig.MIN_OPACITY, ThemeConfig.MAX_OPACITY)
    }

    private fun takeVivid(primary: Int, fallback: Int): Int =
        if (!isMuddy(primary)) primary else fallback

    fun isMuddy(color: Int): Boolean {
        val r = Argb.red(color) / 255f
        val g = Argb.green(color) / 255f
        val b = Argb.blue(color) / 255f
        val hi = max(r, max(g, b))
        val lo = min(r, min(g, b))
        val saturation = if (hi <= 0.0001f) 0f else (hi - lo) / hi
        return saturation < 0.10f && (hi - lo) < 0.08f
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

    fun withAlphaValue(color: Int, alpha: Int): Int =
        (alpha.coerceIn(0, 255) shl 24) or (color and 0x00FFFFFF)

    /** Blends [fg] over [bg]; ratio 0 = bg, 1 = fg. Alpha ignored. */
    fun blend(bg: Int, fg: Int, ratio: Float): Int {
        val t = ratio.coerceIn(0f, 1f)
        val r = (Argb.red(bg) * (1f - t) + Argb.red(fg) * t).roundToInt()
        val g = (Argb.green(bg) * (1f - t) + Argb.green(fg) * t).roundToInt()
        val b = (Argb.blue(bg) * (1f - t) + Argb.blue(fg) * t).roundToInt()
        return argb(255, r, g, b)
    }

    fun lighten(color: Int, amount: Float): Int = blend(color, 0xFFFFFFFF.toInt(), amount)

    fun darken(color: Int, amount: Float): Int = blend(color, 0xFF000000.toInt(), amount)

    fun relativeLuminance(color: Int): Float {
        fun channel(c: Int): Float {
            val s = c / 255f
            return if (s <= 0.03928f) s / 12.92f else ((s + 0.055f) / 1.055f).pow(2.4f)
        }
        return 0.2126f * channel(Argb.red(color)) +
            0.7152f * channel(Argb.green(color)) +
            0.0722f * channel(Argb.blue(color))
    }

    fun isDark(color: Int): Boolean = relativeLuminance(color) < 0.45f

    /** Perceptual-ish color distance in 0..1 range, ignoring alpha. */
    fun colorDistance(a: Int, b: Int): Float {
        val dh = max(Argb.red(a), Argb.red(b)) - min(Argb.red(a), Argb.red(b))
        val dg = max(Argb.green(a), Argb.green(b)) - min(Argb.green(a), Argb.green(b))
        val db = max(Argb.blue(a), Argb.blue(b)) - min(Argb.blue(a), Argb.blue(b))
        // Weighted Euclidean distance, normalized by sqrt(3)*255.
        return kotlin.math.sqrt((dh * dh * 0.9f + dg * dg * 1.2f + db * db * 0.7f) / 3f) / 255f
    }
}

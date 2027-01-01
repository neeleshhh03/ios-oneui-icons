package com.iosoneui.icons.core

import android.app.WallpaperManager
import android.content.Context
import android.content.res.Configuration
import android.os.SystemClock
import com.iosoneui.icons.config.StylePalettes
import kotlin.math.max
import kotlin.math.min

/**
 * Rich wallpaper palette sampling for every adaptive style (Dark, Clear,
 * Tinted and Flux).
 *
 * Uses [WallpaperManager.getWallpaperColors] (FLAG_SYSTEM) to extract the
 * primary / secondary / tertiary wallpaper tones, their relative luminance,
 * polarity, a suggested glass opacity and the most saturated accent color.
 * The result is cached for 30 seconds and invalidated immediately when the
 * wallpaper id changes or ACTION_WALLPAPER_CHANGED is received.
 */
object WallpaperTone {
    private const val CACHE_TTL_MS = 30_000L

    private const val NEUTRAL_DARK = 0xFF2A2D35.toInt()
    private const val NEUTRAL_LIGHT = 0xFFD8DEE8.toInt()

    data class State(
        val primaryColor: Int,
        val secondaryColor: Int,
        val tertiaryColor: Int,
        val luminance: Float,
        val isDark: Boolean,
        val suggestedGlassAlpha: Float,
        val accentColor: Int,
        val wallpaperId: Int,
        val timestamp: Long
    ) {
        /** Backwards-compatible alias used by Flux polarity selection. */
        val fluxDark: Boolean get() = isDark
    }

    @Volatile
    private var cached: State? = null

    fun state(context: Context?): State {
        val now = SystemClock.elapsedRealtime()
        val ctx = context?.applicationContext ?: context
        val currentId = wallpaperId(ctx)

        val previous = cached
        if (previous != null &&
            now - previous.timestamp in 0..CACHE_TTL_MS &&
            (currentId == -1 || previous.wallpaperId == currentId)
        ) {
            return previous
        }

        val computed = compute(ctx, currentId, now)
        cached = computed
        return computed
    }

    fun isDarkWallpaper(context: Context?): Boolean = state(context).isDark

    fun wallpaperColor(context: Context?): Int? = state(context).primaryColor.takeIf { it != 0 }

    fun accentColor(context: Context?): Int = state(context).accentColor

    fun invalidate() {
        cached = null
    }

    private fun wallpaperId(context: Context?): Int {
        if (context == null) return -1
        return try {
            (context.getSystemService(Context.WALLPAPER_SERVICE) as? WallpaperManager)
                ?.getWallpaperId(WallpaperManager.FLAG_SYSTEM) ?: -1
        } catch (_: Throwable) {
            -1
        }
    }

    private fun compute(context: Context?, wallpaperId: Int, now: Long): State {
        if (context != null) {
            try {
                val wm = context.getSystemService(Context.WALLPAPER_SERVICE) as? WallpaperManager
                val colors = wm?.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
                val primary = colors?.primaryColor?.toArgb()?.opaque()
                if (primary != null) {
                    val secondary = colors.secondaryColor?.toArgb()?.opaque() ?: primary
                    val tertiary = colors.tertiaryColor?.toArgb()?.opaque()
                        ?: StylePalettes.blend(primary, secondary, 0.5f)
                    return buildState(primary, secondary, tertiary, wallpaperId, now)
                }
            } catch (_: Throwable) {
                // Fall through to night-mode + safe neutral slate fallback.
            }
        }

        val night = try {
            val uiMode = context?.resources?.configuration?.uiMode
                ?.and(Configuration.UI_MODE_NIGHT_MASK)
            uiMode == Configuration.UI_MODE_NIGHT_YES
        } catch (_: Throwable) {
            false
        }
        val primary = if (night) NEUTRAL_DARK else NEUTRAL_LIGHT
        val secondary = StylePalettes.blend(
            primary,
            if (night) NEUTRAL_LIGHT else NEUTRAL_DARK,
            0.14f
        )
        val tertiary = StylePalettes.blend(
            primary,
            if (night) NEUTRAL_LIGHT else NEUTRAL_DARK,
            0.28f
        )
        return buildState(primary, secondary, tertiary, wallpaperId, now)
    }

    internal fun buildState(
        primary: Int,
        secondary: Int,
        tertiary: Int,
        wallpaperId: Int,
        now: Long
    ): State {
        val luminance = StylePalettes.relativeLuminance(primary)
        val isDark = luminance < 0.48f
        val accent = pickAccentColor(primary, secondary, tertiary)
        val glassAlpha = suggestedGlassAlpha(primary, secondary, tertiary, luminance)
        return State(
            primaryColor = primary,
            secondaryColor = secondary,
            tertiaryColor = tertiary,
            luminance = luminance,
            isDark = isDark,
            suggestedGlassAlpha = glassAlpha,
            accentColor = accent,
            wallpaperId = wallpaperId,
            timestamp = now
        )
    }

    private fun Int.opaque(): Int = this or 0xFF000000.toInt()

    /**
     * Most saturated of the three wallpaper colors. Muddy near-gray colors lose
     * to any genuinely tinted candidate, and a small chroma/value tie-breaker
     * keeps the result vivid.
     */
    internal fun pickAccentColor(primary: Int, secondary: Int, tertiary: Int): Int {
        val candidates = intArrayOf(primary, secondary, tertiary)
        var best = primary
        var bestSat = saturationOf(best)
        var bestChroma = chromaOf(best)
        for (i in 1 until candidates.size) {
            val c = candidates[i]
            val sat = saturationOf(c)
            val chroma = chromaOf(c)
            if (sat > bestSat + 0.0001f ||
                (kotlin.math.abs(sat - bestSat) <= 0.0001f && chroma > bestChroma)
            ) {
                best = c
                bestSat = sat
                bestChroma = chroma
            }
        }
        return best
    }

    /**
     * Glass opacity heuristic:
     *  - vibrant / high-contrast wallpapers -> more translucent glass
     *  - busy / very bright wallpapers -> slightly denser glass for legibility
     */
    internal fun suggestedGlassAlpha(
        primary: Int,
        secondary: Int,
        tertiary: Int,
        luminance: Float
    ): Float {
        val sats = floatArrayOf(
            saturationOf(primary),
            saturationOf(secondary),
            saturationOf(tertiary)
        )
        val maxSat = max(sats[0], max(sats[1], sats[2]))
        val avgSat = (sats[0] + sats[1] + sats[2]) / 3f
        val lumas = floatArrayOf(
            StylePalettes.relativeLuminance(primary),
            StylePalettes.relativeLuminance(secondary),
            StylePalettes.relativeLuminance(tertiary)
        )
        val maxLuma = max(lumas[0], max(lumas[1], lumas[2]))
        val minLuma = min(lumas[0], min(lumas[1], lumas[2]))
        val contrast = (maxLuma - minLuma).coerceIn(0f, 1f)
        val avgLuma = (lumas[0] + lumas[1] + lumas[2]) / 3f
        val vibrancy = max(maxSat, avgSat * 1.12f).coerceIn(0f, 1f)
        val busy = (
            StylePalettes.colorDistance(primary, secondary) +
                StylePalettes.colorDistance(secondary, tertiary) +
                StylePalettes.colorDistance(primary, tertiary)
            ).coerceIn(0f, 1f)
        val veryBright = ((maxOf(avgLuma, luminance) - 0.68f) / 0.32f).coerceIn(0f, 1f)

        var alpha = 0.62f
        alpha -= 0.11f * smoothstep(0.18f, 0.82f, vibrancy)
        alpha -= 0.08f * smoothstep(0.16f, 0.72f, contrast)
        alpha += 0.08f * smoothstep(0.14f, 0.58f, busy)
        alpha += 0.07f * veryBright
        return alpha.coerceIn(0.42f, 0.76f)
    }

    private fun saturationOf(color: Int): Float {
        val r = Argb.red(color) / 255f
        val g = Argb.green(color) / 255f
        val b = Argb.blue(color) / 255f
        val hi = max(r, max(g, b))
        val lo = min(r, min(g, b))
        if (hi <= 0.0001f) return 0f
        return ((hi - lo) / hi).coerceIn(0f, 1f)
    }

    private fun chromaOf(color: Int): Float {
        val r = Argb.red(color)
        val g = Argb.green(color)
        val b = Argb.blue(color)
        return (max(r, max(g, b)) - min(r, min(g, b))).toFloat()
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        if (edge1 <= edge0) return if (x >= edge1) 1f else 0f
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}

package com.iosoneui.icons.core

import android.app.WallpaperManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.SystemClock
import com.iosoneui.icons.config.StylePalettes

/**
 * Wallpaper luminance / dominant-tone sampling for Flux mode.
 * The result is cached briefly (30 s) and invalidated whenever the wallpaper
 * id changes or ACTION_WALLPAPER_CHANGED is observed.
 */
object WallpaperTone {
    private const val CACHE_TTL_MS = 30_000L

    data class State(
        val fluxDark: Boolean,
        val primaryColor: Int,
        val wallpaperId: Int,
        val timestamp: Long
    )

    @Volatile
    private var cached: State? = null

    fun state(context: Context?): State {
        val now = SystemClock.elapsedRealtime()
        val ctx = context?.applicationContext
        val currentId = try {
            if (ctx != null) {
                (ctx.getSystemService(Context.WALLPAPER_SERVICE) as? WallpaperManager)
                    ?.getWallpaperId(WallpaperManager.FLAG_SYSTEM) ?: -1
            } else {
                -1
            }
        } catch (_: Throwable) {
            -1
        }

        val previous = cached
        if (previous != null && now - previous.timestamp in 0..CACHE_TTL_MS &&
            (currentId == -1 || previous.wallpaperId == currentId)
        ) {
            return previous
        }

        val computed = compute(ctx, currentId, now)
        cached = computed
        return computed
    }

    fun isDarkWallpaper(context: Context?): Boolean = state(context).fluxDark

    fun wallpaperColor(context: Context?): Int? = state(context).primaryColor.takeIf { it != 0 }

    fun invalidate() {
        cached = null
    }

    private fun compute(context: Context?, wallpaperId: Int, now: Long): State {
        if (context != null) {
            try {
                val wm = context.getSystemService(Context.WALLPAPER_SERVICE) as? WallpaperManager
                val colors = wm?.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
                val primary = colors?.primaryColor?.toArgb()
                if (primary != null) {
                    val dark = StylePalettes.relativeLuminance(primary) < 0.48f
                    return State(dark, primary, wallpaperId, now)
                }
            } catch (_: Throwable) {
                // Fall through to night-mode heuristic.
            }
        }
        val night = try {
            val uiMode = context?.resources?.configuration?.uiMode?.and(Configuration.UI_MODE_NIGHT_MASK)
            uiMode == Configuration.UI_MODE_NIGHT_YES
        } catch (_: Throwable) {
            false
        }
        return State(night, if (night) Color.DKGRAY else Color.LTGRAY, wallpaperId, now)
    }
}

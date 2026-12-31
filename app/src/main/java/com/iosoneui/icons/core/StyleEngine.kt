package com.iosoneui.icons.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.DrawableWrapper
import android.util.LruCache
import com.iosoneui.icons.config.StyleMode
import com.iosoneui.icons.config.StylePalette
import com.iosoneui.icons.config.StylePalettes
import com.iosoneui.icons.config.ThemeConfig
import java.lang.reflect.Method
import kotlin.math.max

/**
 * Central styling engine.
 *
 * AdaptiveIconDrawable:
 *   - keeps the native adaptive mask (the launcher clips our new
 *     AdaptiveIconDrawable exactly like the original);
 *   - replaces the background with a frosted [TileDrawable];
 *   - uses the API 33 monochrome layer when available, otherwise extracts a
 *     clean silhouette from the foreground;
 *   - Dark mode keeps the original foreground with a subdued ColorMatrix.
 *
 * Wrappers (badges, insets, scales): styled recursively while preserving the
 * wrapper itself, so badges stay on top of the themed icon.
 *
 * Legacy/flat drawables: wrapped in [LegacyTintDrawable] (ColorMatrix fallback)
 * without touching bounds or intrinsic size.
 */
object StyleEngine {
    private const val BITMAP_CACHE_KB = 8 * 1024
    private const val SILHOUETTE_CACHE_KB = 6 * 1024

    private val silhouetteCache = object : LruCache<String, Bitmap>(SILHOUETTE_CACHE_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int = max(1, value.byteCount / 1024)
    }

    private val bitmapCache = object : LruCache<String, Bitmap>(BITMAP_CACHE_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int = max(1, value.byteCount / 1024)
    }

    fun clearCaches() {
        silhouetteCache.evictAll()
        bitmapCache.evictAll()
        WallpaperTone.invalidate()
    }

    fun resolvePalette(context: Context?, config: ThemeConfig): StylePalette {
        return if (config.mode == StyleMode.FLUX) {
            val state = WallpaperTone.state(context)
            StylePalettes.resolve(
                config,
                fluxDarkForWallpaper = state.fluxDark,
                wallpaperColor = state.primaryColor
            )
        } else {
            StylePalettes.resolve(config)
        }
    }

    fun styleDrawable(
        context: Context?,
        source: Drawable,
        componentKey: String,
        config: ThemeConfig
    ): Drawable {
        val mark = Markers.drawableMark(source)
        if (mark != null) {
            if (mark.styleHash == config.styleHash) return source
            val original = mark.original
            if (config.isDefault) return original ?: source
            return styleUnmarked(context, original ?: source, componentKey, config)
        }
        if (config.isDefault) return source
        return styleUnmarked(context, source, componentKey, config)
    }

    private fun styleUnmarked(
        context: Context?,
        source: Drawable,
        componentKey: String,
        config: ThemeConfig
    ): Drawable {
        val palette = resolvePalette(context, config)

        // 1. Wrappers (badges / insets / scale / rotate): restyle the child and
        //    keep the wrapper so the badge stays intact.
        if (source !is LegacyTintDrawable) {
            val inner = getWrappedDrawable(source)
            if (inner != null) {
                val styledInner = styleDrawable(context, inner, componentKey, config)
                if (styledInner === inner) return source
                val wrapped = wrapWithStyledChild(source, styledInner, context)
                if (wrapped != null) {
                    Markers.markDrawable(wrapped, source, config.styleHash, componentKey)
                    return wrapped
                }
                // Could not mutate the wrapper: fall through to flat styling
                // so the icon is still themed (even if the badge is baked in).
            }
        }

        // 2. Adaptive icon.
        if (source is AdaptiveIconDrawable) {
            return styleAdaptive(context, source, componentKey, config, palette)
        }

        // 3. BitmapDrawable holding an already themed bitmap.
        if (source is BitmapDrawable) {
            val bmp = source.bitmap
            if (bmp != null) {
                val bm = Markers.bitmapMark(bmp)
                if (bm?.styleHash == config.styleHash) return source
            }
        }

        // 4. Legacy/flat drawable: ColorMatrix wrapper, bounds/size untouched.
        val clone = DrawableUtils.clone(source, context)
        val inner = clone ?: source
        val legacy = LegacyTintDrawable(inner, palette)
        DrawableUtils.applyBounds(legacy, source)
        legacy.alpha = source.alpha
        Markers.markDrawable(legacy, source, config.styleHash, componentKey)
        return legacy
    }

    private fun styleAdaptive(
        context: Context?,
        source: AdaptiveIconDrawable,
        componentKey: String,
        config: ThemeConfig,
        palette: StylePalette
    ): Drawable {
        val originalForeground = source.foreground
        val originalMonochrome = try {
            source.monochrome
        } catch (_: Throwable) {
            null
        }
        val tile = TileDrawable(palette)

        val foregroundOut: Drawable
        var monochromeOut: Drawable? = null

        if (palette.usesMonochromeGlyph) {
            val monoClone = DrawableUtils.clone(originalMonochrome, context)
            if (monoClone != null) {
                // Tinted copy drives the visible foreground.
                val visibleMono = DrawableUtils.clone(originalMonochrome, context) ?: monoClone
                foregroundOut = tintGlyph(visibleMono, palette.glyphColor)
                // Untinted clone kept as the API 33 monochrome layer.
                monochromeOut = DrawableUtils.clone(originalMonochrome, context)
            } else {
                val silhouette = buildSilhouetteDrawable(context, originalForeground, palette.glyphColor)
                foregroundOut = silhouette ?: buildFallbackForeground(context, originalForeground, palette)
                monochromeOut = originalMonochrome?.let { DrawableUtils.clone(it, context) }
            }
        } else {
            // Dark mode: subdued original foreground on the #1C1C1E tile.
            val fgClone = DrawableUtils.clone(originalForeground, context)
            if (fgClone != null) {
                fgClone.mutate()
                fgClone.colorFilter = android.graphics.ColorMatrixColorFilter(ColorMatrices.subduedDark())
                foregroundOut = fgClone
            } else if (originalForeground != null) {
                val fallbackPalette = StylePalettes.resolve(ThemeConfig(mode = StyleMode.DARK))
                foregroundOut = LegacyTintDrawable(originalForeground, fallbackPalette)
            } else {
                foregroundOut = ColorDrawable(Color.TRANSPARENT)
            }
            monochromeOut = originalMonochrome?.let { DrawableUtils.clone(it, context) }
        }

        val themed = try {
            if (monochromeOut != null) {
                AdaptiveIconDrawable(tile, foregroundOut, monochromeOut)
            } else {
                AdaptiveIconDrawable(tile, foregroundOut)
            }
        } catch (_: Throwable) {
            AdaptiveIconDrawable(tile, foregroundOut)
        }

        val b = source.bounds
        themed.setBounds(b.left, b.top, b.right, b.bottom)
        themed.alpha = source.alpha
        Markers.markDrawable(themed, source, config.styleHash, componentKey)
        return themed
    }

    private fun tintGlyph(drawable: Drawable, color: Int): Drawable {
        drawable.mutate()
        drawable.colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
        return drawable
    }

    /**
     * Builds a monochrome glyph drawable from the foreground's extracted
     * silhouette. Returns null when nothing usable could be extracted.
     */
    private fun buildSilhouetteDrawable(
        context: Context?,
        foreground: Drawable?,
        glyphColor: Int
    ): Drawable? {
        if (foreground == null) return null
        return try {
            val size = SilhouetteExtractor.RENDER_SIZE
            val pixels = SilhouetteExtractor.renderToPixels(foreground, context, size)
            val hash = SilhouetteExtractor.hashPixels(pixels)
            val cacheKey = "$hash|$size|$glyphColor"
            silhouetteCache.get(cacheKey)?.let { return bitmapDrawable(it, context) }

            val mask = SilhouetteExtractor.foregroundMask(pixels, size, size)
            var kept = 0
            for (a in mask) if (a > 32) kept++
            if (kept < 8) return null

            val bitmap = SilhouetteExtractor.tintMask(mask, size, size, glyphColor)
            silhouetteCache.put(cacheKey, bitmap)
            bitmapDrawable(bitmap, context)
        } catch (_: Throwable) {
            null
        }
    }

    private fun buildFallbackForeground(
        context: Context?,
        originalForeground: Drawable?,
        palette: StylePalette
    ): Drawable {
        val clone = DrawableUtils.clone(originalForeground, context)
        if (clone != null) {
            // No clean silhouette could be extracted: use a subdued/glyph-tinted
            // version of the foreground rather than a solid blob.
            clone.mutate()
            clone.colorFilter = android.graphics.ColorMatrixColorFilter(ColorMatrices.legacyTint(palette))
            return clone
        }
        return ColorDrawable(Color.TRANSPARENT)
    }

    private fun bitmapDrawable(bitmap: Bitmap, context: Context?): BitmapDrawable {
        return if (context != null) {
            BitmapDrawable(context.resources, bitmap)
        } else {
            BitmapDrawable(bitmap)
        }
    }

    // ---------------------------------------------------------------------
    // Bitmap fallback
    // ---------------------------------------------------------------------

    fun styleBitmap(
        context: Context?,
        source: Bitmap,
        componentKey: String,
        config: ThemeConfig
    ): Bitmap {
        val mark = Markers.bitmapMark(source)
        if (mark != null && mark.styleHash == config.styleHash) return source
        if (config.isDefault) return mark?.original ?: source

        var raw = source
        var rawMark = mark
        if (rawMark != null) {
            raw = rawMark.original ?: source
            rawMark = Markers.bitmapMark(raw)
        }
        // Unwrap at most a couple of layers of previously styled bitmaps.
        var guard = 0
        while (rawMark != null && guard++ < 4) {
            if (rawMark.styleHash == config.styleHash) return raw
            val next = rawMark.original ?: break
            raw = next
            rawMark = Markers.bitmapMark(raw)
        }
        if (raw.width <= 0 || raw.height <= 0) return source

        val palette = resolvePalette(context, config)
        val pixels = IntArray(raw.width * raw.height)
        raw.getPixels(pixels, 0, raw.width, 0, 0, raw.width, raw.height)
        val contentHash = SilhouetteExtractor.hashPixels(pixels)
        val cacheKey = "$contentHash:${raw.width}x${raw.height}:${config.styleHash}"

        val cached = bitmapCache.get(cacheKey)
        if (cached != null) {
            Markers.markBitmap(cached, raw, config.styleHash)
            return cached
        }

        val styled = try {
            BitmapThemeRenderer.render(raw, palette)
        } catch (_: Throwable) {
            return source
        }
        if (styled === raw) return source
        Markers.markBitmap(styled, raw, config.styleHash)
        bitmapCache.put(cacheKey, styled)
        return styled
    }

    // ---------------------------------------------------------------------
    // Wrapper helpers
    // ---------------------------------------------------------------------

    private fun getWrappedDrawable(drawable: Drawable): Drawable? {
        if (drawable is DrawableWrapper) {
            return drawable.drawable?.takeIf { it !== drawable }
        }
        val name = drawable.javaClass.name
        // Only inspect foreign wrappers heuristically to avoid stealing
        // children from unrelated drawables.
        val looksLikeWrapper = name.startsWith("androidx.core.graphics.drawable") ||
            name.contains("Wrapper", ignoreCase = true) ||
            name.contains("Badge", ignoreCase = true) ||
            name.contains("Decorated", ignoreCase = true)
        if (!looksLikeWrapper) return null
        val getter = findNoArgMethod(drawable.javaClass, "getWrappedDrawable")
            ?: findNoArgMethod(drawable.javaClass, "getDrawable")
            ?: return null
        return try {
            (getter.invoke(drawable) as? Drawable)?.takeIf { it !== drawable }
        } catch (_: Throwable) {
            null
        }
    }

    private fun wrapWithStyledChild(
        source: Drawable,
        styledInner: Drawable,
        context: Context?
    ): Drawable? {
        val bounds = Rect(source.bounds)
        val alpha = source.alpha
        val copy = DrawableUtils.clone(source, context)
        if (copy != null && copy !== styledInner) {
            if (setWrappedDrawable(copy, styledInner)) {
                copy.setBounds(bounds.left, bounds.top, bounds.right, bounds.bottom)
                copy.alpha = alpha
                return copy
            }
        }
        // Fallback: mutate the original wrapper in place (badge preserved).
        if (setWrappedDrawable(source, styledInner)) {
            source.setBounds(bounds.left, bounds.top, bounds.right, bounds.bottom)
            return source
        }
        return null
    }

    private fun setWrappedDrawable(target: Drawable, newInner: Drawable): Boolean {
        if (target is DrawableWrapper) {
            try {
                target.setDrawable(newInner)
                return target.drawable === newInner
            } catch (_: Throwable) {
                // Try reflection below.
            }
        }
        for (methodName in arrayOf("setWrappedDrawable", "setDrawable")) {
            try {
                val method: Method = findOneArgDrawableMethod(target.javaClass, methodName)
                method.invoke(target, newInner)
                return true
            } catch (_: Throwable) {
                // Try next candidate.
            }
        }
        return false
    }

    private fun findNoArgMethod(clazz: Class<*>, name: String): Method? {
        return try {
            val m = clazz.getMethod(name)
            m.isAccessible = true
            m
        } catch (_: Throwable) {
            null
        }
    }

    private fun findOneArgDrawableMethod(clazz: Class<*>, name: String): Method {
        return try {
            val m = clazz.getMethod(name, Drawable::class.java)
            m.isAccessible = true
            m
        } catch (_: Throwable) {
            val m = clazz.getDeclaredMethod(name, Drawable::class.java)
            m.isAccessible = true
            m
        }
    }
}

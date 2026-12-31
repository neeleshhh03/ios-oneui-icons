package com.iosoneui.icons.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import com.iosoneui.icons.config.ThemeConfig

/**
 * Public facade used by the Xposed hooks. Passing a DEFAULT config is always a
 * pass-through so Default mode leaves One UI Home completely untouched.
 */
object IconStyler {
    fun styleDrawable(
        context: Context?,
        drawable: Drawable?,
        componentKey: String,
        config: ThemeConfig
    ): Drawable? {
        if (drawable == null) return null
        return try {
            StyleEngine.styleDrawable(context, drawable, componentKey, config)
        } catch (_: Throwable) {
            drawable
        }
    }

    fun styleBitmap(
        context: Context?,
        bitmap: Bitmap?,
        componentKey: String,
        config: ThemeConfig
    ): Bitmap? {
        if (bitmap == null) return null
        return try {
            StyleEngine.styleBitmap(context, bitmap, componentKey, config)
        } catch (_: Throwable) {
            bitmap
        }
    }

    fun clearCaches() = StyleEngine.clearCaches()
}

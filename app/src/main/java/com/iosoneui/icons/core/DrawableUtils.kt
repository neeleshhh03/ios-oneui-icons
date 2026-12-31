package com.iosoneui.icons.core

import android.content.Context
import android.graphics.Rect
import android.graphics.drawable.Drawable

object DrawableUtils {
    /** Clones a drawable through its ConstantState, falling back to null. */
    fun clone(drawable: Drawable?, context: Context?): Drawable? {
        if (drawable == null) return null
        return try {
            val state = drawable.constantState ?: return null
            val resources = context?.resources
            val copy = if (resources != null) {
                state.newDrawable(resources, context.theme)
            } else {
                state.newDrawable()
            }
            copy?.mutate()
        } catch (_: Throwable) {
            null
        }
    }

    fun copyBounds(drawable: Drawable): Rect = Rect(drawable.bounds)

    fun applyBounds(drawable: Drawable, source: Drawable) {
        val b = source.bounds
        drawable.setBounds(b.left, b.top, b.right, b.bottom)
    }
}

package com.iosoneui.icons.core

import android.content.res.ColorStateList
import android.content.res.Resources
import android.graphics.BlendMode
import android.graphics.ColorFilter
import android.graphics.ColorMatrixColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.DrawableWrapper
import com.iosoneui.icons.config.StylePalette

/**
 * ColorMatrix/tint fallback for legacy (non-adaptive) icons. Wraps a private
 * clone of the original drawable, forwarding bounds, intrinsic size, state and
 * alpha untouched, and applying the themed color matrix through the child's
 * color filter.
 */
class LegacyTintDrawable(
    inner: Drawable,
    private val palette: StylePalette
) : DrawableWrapper(inner) {

    private val styleFilter = ColorMatrixColorFilter(ColorMatrices.legacyTint(palette))

    init {
        inner.mutate()
        inner.colorFilter = styleFilter
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        // External filters/tints must not replace our theme matrix.
        drawable?.colorFilter = styleFilter
        invalidateSelf()
    }

    override fun getColorFilter(): ColorFilter = styleFilter

    override fun setTintList(tint: ColorStateList?) {
        // Intentionally ignored; tinting is handled by the theme matrix.
    }

    override fun setTintBlendMode(blendMode: BlendMode?) {
        // Intentionally ignored.
    }

    override fun getConstantState(): ConstantState = State(drawable?.constantState, palette)

    override fun mutate(): Drawable {
        val child = drawable
        if (child != null) child.mutate()
        return super.mutate()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    private class State(
        private val childState: ConstantState?,
        private val palette: StylePalette
    ) : ConstantState() {
        override fun newDrawable(): Drawable {
            val child = childState?.newDrawable()
                ?: throw IllegalStateException("LegacyTintDrawable child state is unavailable")
            return LegacyTintDrawable(child, palette)
        }

        override fun newDrawable(res: Resources?, theme: Resources.Theme?): Drawable {
            val child = childState?.newDrawable(res, theme)
                ?: throw IllegalStateException("LegacyTintDrawable child state is unavailable")
            return LegacyTintDrawable(child, palette)
        }

        override fun getChangingConfigurations(): Int = childState?.changingConfigurations ?: 0
    }
}

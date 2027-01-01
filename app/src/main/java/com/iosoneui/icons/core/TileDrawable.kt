package com.iosoneui.icons.core

import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import com.iosoneui.icons.config.StylePalette

/**
 * Background layer for themed adaptive icons.
 *
 * Renders the iOS 26 Liquid Glass stack: a smooth 3-stop diagonal glass
 * gradient, a soft top-left radial specular wash (no visible cut-off line) and
 * a diagonal hairline rim fading from the top-left highlight through
 * transparent to a bottom-right bounce. The enclosing AdaptiveIconDrawable
 * clips this layer with the launcher's native mask, so icon shape, padding and
 * inset are untouched.
 */
class TileDrawable(private val palette: StylePalette) : Drawable() {
    private var selfAlpha: Int = 255
    private var colorFilter: ColorFilter? = null

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        isDither = true
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        isDither = true
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        LiquidGlass.drawTile(
            canvas = canvas,
            bounds = b,
            palette = palette,
            selfAlpha = selfAlpha,
            fillPaint = fillPaint,
            strokePaint = strokePaint,
            colorFilter = colorFilter
        )
    }

    override fun setAlpha(alpha: Int) {
        selfAlpha = alpha.coerceIn(0, 255)
        invalidateSelf()
    }

    override fun getAlpha(): Int = selfAlpha

    override fun setColorFilter(colorFilter: ColorFilter?) {
        this.colorFilter = colorFilter
        fillPaint.colorFilter = colorFilter
        strokePaint.colorFilter = colorFilter
        invalidateSelf()
    }

    override fun getColorFilter(): ColorFilter? = colorFilter

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    override fun setBounds(left: Int, top: Int, right: Int, bottom: Int) {
        if (left == bounds.left && top == bounds.top && right == bounds.right && bottom == bounds.bottom) return
        super.setBounds(left, top, right, bottom)
    }

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        invalidateSelf()
    }

    override fun getConstantState(): ConstantState = State(palette)

    override fun mutate(): Drawable = this

    private class State(private val palette: StylePalette) : ConstantState() {
        override fun newDrawable(): Drawable = TileDrawable(palette)
        override fun newDrawable(res: Resources?, theme: Resources.Theme?): Drawable = TileDrawable(palette)
        override fun getChangingConfigurations(): Int = 0
    }
}

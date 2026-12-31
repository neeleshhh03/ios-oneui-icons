package com.iosoneui.icons.core

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.content.res.Resources
import com.iosoneui.icons.config.StylePalette
import kotlin.math.max
import kotlin.math.min

/**
 * Background layer for themed adaptive icons. It renders a frosted glass style
 * tile with a soft vertical gradient, top sheen and a subtle inner rim. The
 * enclosing AdaptiveIconDrawable clips the tile with the launcher's native
 * mask, so the icon shape is never altered by this drawable.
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

        val w = b.width().toFloat()
        val h = b.height().toFloat()
        val left = b.left.toFloat()
        val top = b.top.toFloat()

        // 1. Frosted base: vertical gradient (lighter at the top).
        val topColor = scaled(palette.tileColorTop)
        val bottomColor = scaled(palette.tileColor)
        fillPaint.shader = LinearGradient(
            left, top, left, b.bottom.toFloat(),
            topColor, bottomColor, Shader.TileMode.CLAMP
        )
        fillPaint.colorFilter = colorFilter
        canvas.drawRect(b, fillPaint)

        // 2. Glass sheen on the upper part of the tile.
        val highlight = scaled(palette.highlightColor)
        if (Color.alpha(highlight) > 0) {
            val sheenBottom = top + h * 0.46f
            fillPaint.shader = LinearGradient(
                left, top, left, sheenBottom,
                highlight, Color.TRANSPARENT, Shader.TileMode.CLAMP
            )
            canvas.drawRect(left, top, b.right.toFloat(), sheenBottom, fillPaint)
        }
        fillPaint.shader = null

        // 3. Subtle rim, inset so the native adaptive mask can clip freely.
        val rim = scaled(palette.rimColor)
        if (Color.alpha(rim) > 0) {
            val strokeWidth = max(1f, min(w, h) * 0.018f)
            strokePaint.strokeWidth = strokeWidth
            strokePaint.color = rim
            strokePaint.colorFilter = colorFilter
            val inset = strokeWidth * 1.25f
            val radius = min(w, h) * 0.24f
            canvas.drawRoundRect(
                left + inset, top + inset, b.right - inset, b.bottom - inset,
                radius, radius, strokePaint
            )
        }
    }

    private fun scaled(color: Int): Int {
        val a = Color.alpha(color) * selfAlpha / 255
        return (a shl 24) or (color and 0x00FFFFFF)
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

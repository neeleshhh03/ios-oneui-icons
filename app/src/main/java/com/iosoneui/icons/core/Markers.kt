package com.iosoneui.icons.core

import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import java.util.Collections
import java.util.WeakHashMap

/**
 * Identity based bookkeeping of already themed drawables/bitmaps.
 *
 * Weak maps are used so we never keep launcher icons alive. Each marker keeps
 * the style hash (for idempotency + cheap restyling when the configuration
 * changes) and a reference to the untouched original so a different style can
 * be re-applied without compounding color filters.
 */
object Markers {
    data class DrawableMark(
        val styleHash: String,
        val original: Drawable?,
        val componentKey: String
    )

    data class BitmapMark(
        val styleHash: String,
        val original: Bitmap?
    )

    private val drawableMarks = Collections.synchronizedMap(WeakHashMap<Drawable, DrawableMark>())
    private val bitmapMarks = Collections.synchronizedMap(WeakHashMap<Bitmap, BitmapMark>())

    private val pendingRasterization = ThreadLocal<DrawableMark?>()

    fun markDrawable(styled: Drawable, original: Drawable?, styleHash: String, componentKey: String) {
        // `original` is null when a wrapper had to be mutated in place (marking
        // avoids a weak-map value -> key cycle in that case).
        if (styled === original) return
        drawableMarks[styled] = DrawableMark(styleHash, original, componentKey)
    }

    fun drawableMark(drawable: Drawable): DrawableMark? = drawableMarks[drawable]

    fun markBitmap(styled: Bitmap, original: Bitmap?, styleHash: String) {
        bitmapMarks[styled] = BitmapMark(styleHash, original)
    }

    fun bitmapMark(bitmap: Bitmap): BitmapMark? = bitmapMarks[bitmap]

    /**
     * Called from the `DrawableKt.toBitmap` hook before rasterization. If the
     * source drawable is already styled, the resulting bitmap must be marked so
     * the bitmap-level fallback never double-processes it.
     */
    fun beginRasterization(source: Drawable) {
        pendingRasterization.set(drawableMarks[source])
    }

    fun endRasterization(result: Any?) {
        val mark = pendingRasterization.get()
        pendingRasterization.remove()
        if (mark != null && result is Bitmap) {
            bitmapMarks[result] = BitmapMark(mark.styleHash, null)
        }
    }

    fun clear() {
        drawableMarks.clear()
        bitmapMarks.clear()
        pendingRasterization.remove()
    }
}

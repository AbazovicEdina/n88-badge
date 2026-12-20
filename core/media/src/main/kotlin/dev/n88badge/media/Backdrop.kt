package dev.n88badge.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect

/**
 * What fills the frame around a picture that was zoomed out below the frame size: either an opaque
 * colour or [BLUR], a strongly blurred, slightly dimmed copy of the picture itself. Both cost little
 * storage, because a calm backdrop compresses well.
 */
object Backdrop {
    /** Fill value for the blurred copy. Any other value is an opaque ARGB colour. */
    const val BLUR = 0

    private const val DIM = 0.82f

    /** Draws the backdrop over a [size] × [size] frame, taking the blur from [area] of [source]. */
    fun draw(canvas: Canvas, fill: Int, source: Bitmap, area: Rect, size: Int = PhotoFrames.SIZE) {
        if (fill != BLUR) {
            canvas.drawColor(fill or (0xFF shl 24))
            return
        }
        val soft = blurred(source, area)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setScale(DIM, DIM, DIM, 1f) })
        }
        canvas.drawBitmap(soft, null, Rect(0, 0, size, size), paint)
        soft.recycle()
    }

    /** The middle square of [area] inside a [width] × [height] picture: what fills the frame at zoom 1. */
    fun cover(width: Int, height: Int, area: Rect): Rect {
        val a = Rect(area).apply { if (!intersect(0, 0, width, height)) set(0, 0, width, height) }
        val side = minOf(a.width(), a.height()).coerceAtLeast(1)
        val left = a.centerX() - side / 2
        val top = a.centerY() - side / 2
        return Rect(left, top, left + side, top + side)
    }

    /**
     * A small, very soft picture of [area]: halved step by step (so every pixel counts), shrunk to 12 px
     * and enlarged again in two steps, which leaves smooth colour fields without blocks.
     */
    private fun blurred(source: Bitmap, area: Rect): Bitmap {
        var cur = Bitmap.createBitmap(source, area.left, area.top, area.width(), area.height())
        var owned = cur !== source
        while (cur.width > 48 && cur.height > 48) {
            val next = Bitmap.createScaledBitmap(cur, cur.width / 2, cur.height / 2, true)
            if (owned) cur.recycle()
            cur = next
            owned = true
        }
        val tiny = Bitmap.createScaledBitmap(cur, 12, 12, true)
        if (owned && cur !== tiny) cur.recycle()
        val mid = Bitmap.createScaledBitmap(tiny, 48, 48, true)
        if (mid !== tiny) tiny.recycle()
        return mid
    }
}

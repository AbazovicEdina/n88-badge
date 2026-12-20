package dev.n88badge.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Movie
import kotlin.math.ceil

/**
 * Animated GIFs: the platform's GIF player draws the picture at any time, including frame disposal
 * and transparency, so frames can be taken on the clip's fixed time grid like for videos. The
 * player is deprecated in favour of a drawable that can only play in real time, which is of no use
 * here; it is still part of the platform.
 */
@Suppress("DEPRECATION")
class GifFrames private constructor(private val movie: Movie) {
    val width get() = movie.width()
    val height get() = movie.height()

    /** Length of one run of the animation; 0 for a still GIF. */
    val durationMs get() = movie.duration()

    private val canvasBitmap = Bitmap.createBitmap(width.coerceAtLeast(1), height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)

    /**
     * The picture at [ms] (wrapped around the length). Transparent parts get [background]. The returned
     * bitmap is reused by the next call.
     */
    fun frameAt(ms: Long, background: Int = Color.WHITE): Bitmap {
        val d = durationMs
        movie.setTime(if (d > 0) (ms % d).toInt() else 0)
        val canvas = Canvas(canvasBitmap)
        canvas.drawColor(background or (0xFF shl 24))
        movie.draw(canvas, 0f, 0f)
        return canvasBitmap
    }

    // one is on the screen, one may still be drawn, one is free for the next picture
    private val shown = arrayOfNulls<Bitmap>(3)
    private var next = 0

    /** Like [frameAt], to show on a screen: the bitmap stays as it is until two more were asked for. */
    fun pictureAt(ms: Long): Bitmap {
        val picture = frameAt(ms)
        val out = shown[next] ?: Bitmap.createBitmap(picture.width, picture.height, Bitmap.Config.ARGB_8888).also { shown[next] = it }
        next = (next + 1) % shown.size
        Canvas(out).drawBitmap(picture, 0f, 0f, null)
        return out
    }

    /**
     * Turns the part from [VideoSpec.startUs] to [VideoSpec.endUs] into badge frames at the clip's frame
     * rate. Calls [onFrame] with each encoded frame and the number of output slots it fills.
     */
    fun convert(spec: VideoSpec, onFrame: (jpeg: ByteArray, slots: Int) -> Unit): Int {
        val startMs = spec.startUs / 1000
        val durationMs = (spec.endUs - spec.startUs) / 1000
        require(durationMs > 0) { "empty time range" }
        val slots = ceil(durationMs * spec.fps / 1000.0).toInt()
        val background = backgroundFor(spec.crop)
        val out = Bitmap.createBitmap(PhotoFrames.SIZE, PhotoFrames.SIZE, Bitmap.Config.ARGB_8888)
        val previous = Bitmap.createBitmap(canvasBitmap.width, canvasBitmap.height, Bitmap.Config.ARGB_8888)
        var last: ByteArray? = null
        var pending = 0
        for (i in 0 until slots) {
            val picture = frameAt(startMs + i * 1000L / spec.fps, background)
            // a GIF often changes less often than the clip: the same picture fills the next slot too
            if (last != null && picture.sameAs(previous)) { pending++; continue }
            if (last != null) onFrame(last, pending)
            Canvas(previous).drawBitmap(picture, 0f, 0f, null)
            PhotoFrames.drawFramed(picture, spec.crop, out)
            last = PhotoFrames.encode(out, spec.quality)
            pending = 1
        }
        if (last != null) onFrame(last, pending)
        out.recycle()
        previous.recycle()
        return slots
    }

    /** Behind transparent parts: the chosen edge colour, or white with a blurred edge. */
    fun backgroundFor(crop: Crop): Int = if (crop.fill == Backdrop.BLUR) Color.WHITE else crop.fill

    fun release() = canvasBitmap.recycle()

    companion object {
        /** GIFs larger than this are not read (they would not fit on the badge anyway). */
        const val MAX_BYTES = 40 * 1024 * 1024

        /** Reads a GIF; null when it cannot be played. */
        fun open(bytes: ByteArray): GifFrames? {
            val movie = Movie.decodeByteArray(bytes, 0, bytes.size) ?: return null
            if (movie.width() <= 0 || movie.height() <= 0) return null
            return GifFrames(movie)
        }
    }
}

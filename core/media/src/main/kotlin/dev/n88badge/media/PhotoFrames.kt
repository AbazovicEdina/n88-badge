package dev.n88badge.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.roundToInt

/**
 * Which part of a photo goes onto the badge: a square around ([centerX], [centerY]) in relative
 * coordinates. [zoom] 1 is the largest square that fits; 2 shows half of that side length. Below 1 the
 * square reaches past the picture and [fill] shows around it (see [Backdrop]).
 */
data class Crop(
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f,
    val zoom: Float = 1f,
    val fill: Int = Backdrop.BLUR,
) {
    init { require(zoom >= MIN_ZOOM) { "zoom must be at least $MIN_ZOOM" } }

    /**
     * The crop square in pixels of a [width] × [height] image. Where it fits, it is moved inside the
     * image; where it is larger than the image, the image stays inside the square.
     */
    fun square(width: Int, height: Int): Rect {
        val (left, top, side) = squareOf(width, height)
        return Rect(left, top, left + side, top + side)
    }

    /** Left, top and side of [square], without Android types. */
    fun squareOf(width: Int, height: Int): Triple<Int, Int, Int> {
        val side = (minOf(width, height) / zoom).roundToInt().coerceAtLeast(1)
        return Triple(place(centerX * width - side / 2f, width, side), place(centerY * height - side / 2f, height, side), side)
    }

    /** True when the square reaches past the picture of a [width] × [height] image. */
    fun leavesEdge(width: Int, height: Int): Boolean {
        val (left, top, side) = squareOf(width, height)
        return left < 0 || top < 0 || left + side > width || top + side > height
    }

    private fun place(start: Float, length: Int, side: Int): Int =
        start.roundToInt().coerceIn(minOf(0, length - side), maxOf(0, length - side))

    companion object {
        /** Zooming out to half: the whole picture fits with room around it. */
        const val MIN_ZOOM = 0.5f
    }
}

object PhotoFrames {
    const val SIZE = 368

    /**
     * Default JPEG quality for Android's encoder. Calibrated against the FFmpeg setting the user picked
     * for photos (`q:v` 2); see the calibration step of the clip test.
     */
    const val DEFAULT_QUALITY = 90

    /**
     * Largest frame that goes into a clip. Frames up to 36 KB have played correctly on the badge; a clip
     * with frames up to 47 KB showed a picture fault in the middle, although its frames and the transfer
     * were fine, so the player most likely has a fixed frame buffer. This stays clearly below.
     */
    const val MAX_FRAME_BYTES = 32_000

    /** A frame that is too large is encoded again this much lower in quality, down to [MIN_QUALITY]. */
    private const val QUALITY_STEP = 3
    private const val MIN_QUALITY = 30

    /**
     * Decodes [source] straight to a [SIZE] × [SIZE] sRGB bitmap of the chosen [crop]. The decoder scales
     * first and crops after, so a 4K photo is never held in memory at full size. EXIF rotation is applied
     * by the decoder.
     */
    fun render(source: ImageDecoder.Source, crop: Crop): Bitmap {
        var square: Rect? = null
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val w = info.size.width
            val h = info.size.height
            val sq = crop.square(w, h)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.isMutableRequired = true  // so the corners can be softened in place
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            if (crop.leavesEdge(w, h)) {
                // zoomed out: decode the whole picture at its size in the frame, the backdrop goes around it
                val s = SIZE.toDouble() / sq.width()
                decoder.setTargetSize(maxOf(1, (w * s).roundToInt()), maxOf(1, (h * s).roundToInt()))
                square = sq
                return@decodeBitmap
            }
            val s = SIZE.toDouble() / sq.width()
            val tw = maxOf(SIZE, (w * s).roundToInt())
            val th = maxOf(SIZE, (h * s).roundToInt())
            val left = (sq.left * s).roundToInt().coerceIn(0, tw - SIZE)
            val top = (sq.top * s).roundToInt().coerceIn(0, th - SIZE)
            decoder.setTargetSize(tw, th)
            decoder.crop = Rect(left, top, left + SIZE, top + SIZE)
            decoder.memorySizePolicy = ImageDecoder.MEMORY_POLICY_DEFAULT
        }
        val sq = square ?: return bitmap
        val scaled = bitmap
        val s = SIZE.toFloat() / sq.width()
        val frame = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(frame)
        Backdrop.draw(canvas, crop.fill, scaled, Backdrop.cover(scaled.width, scaled.height, Rect(0, 0, scaled.width, scaled.height)))
        canvas.drawBitmap(scaled, -sq.left * s, -sq.top * s, Paint(Paint.FILTER_BITMAP_FLAG))
        scaled.recycle()
        return frame
    }

    /**
     * Draws a picture that is already in memory (a video or GIF frame) into the [SIZE] × [SIZE] frame
     * [out] as framed by [crop], with the backdrop where the picture ends.
     */
    fun drawFramed(source: Bitmap, crop: Crop, out: Bitmap) {
        val w = source.width
        val h = source.height
        val sq = crop.square(w, h)
        val canvas = Canvas(out)
        if (crop.leavesEdge(w, h)) Backdrop.draw(canvas, crop.fill, source, Backdrop.cover(w, h, Rect(0, 0, w, h)))
        val k = SIZE.toFloat() / sq.width()
        val m = android.graphics.Matrix().apply { setScale(k, k); postTranslate(-sq.left * k, -sq.top * k) }
        canvas.drawBitmap(source, m, Paint(Paint.FILTER_BITMAP_FLAG))
    }

    /** Like [drawFramed], into a new frame. */
    fun framed(source: Bitmap, crop: Crop): Bitmap =
        Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888).also { drawFramed(source, crop, it) }

    /**
     * Encodes a frame and makes sure the badge can show it: not larger than [MAX_FRAME_BYTES] (a very
     * detailed picture gets a lower quality than asked for), baseline, 4:2:0. Throws when the encoder
     * output is not usable. With [softCorners] the invisible corners are softened first (see
     * [softenCorners]).
     */
    fun encode(bitmap: Bitmap, quality: Int = DEFAULT_QUALITY, softCorners: Boolean = true): ByteArray {
        require(bitmap.width == SIZE && bitmap.height == SIZE) { "frame must be ${SIZE}x$SIZE" }
        val frame = if (softCorners) softenCorners(bitmap) else bitmap
        val out = ByteArrayOutputStream(64 * 1024)
        var q = quality
        while (true) {
            out.reset()
            check(frame.compress(Bitmap.CompressFormat.JPEG, q, out)) { "JPEG encoder failed" }
            if (out.size() <= MAX_FRAME_BYTES || q <= MIN_QUALITY) break
            q = maxOf(MIN_QUALITY, q - QUALITY_STEP)
        }
        if (frame !== bitmap) frame.recycle()
        val jpeg = JpegCheck.normalizeLayout(out.toByteArray())
        JpegCheck.badgeProblem(jpeg)?.let { error("frame not usable on the badge: $it") }
        return jpeg
    }

    /** Radius of the round screen in frame pixels: the circle that touches the frame's edges. */
    private const val ROUND_RADIUS = 184f

    /** The blurred corners are fully blended in from this radius on. */
    private const val FADE_END_RADIUS = 196f

    /**
     * The badge's screen is round, so the corners of the square frame are never seen. Outside the round
     * area this blends in a strongly blurred copy of the frame, with a soft edge: fine detail there
     * costs JPEG bytes for nothing. A hard black edge would cost more than it saves on calm pictures.
     * Saves about 5 to 15 % per frame. Draws into [bitmap] when it is mutable, else into a copy.
     */
    fun softenCorners(bitmap: Bitmap): Bitmap {
        val target = if (bitmap.isMutable) bitmap else bitmap.copy(Bitmap.Config.ARGB_8888, true)
        val small = Bitmap.createScaledBitmap(target, 23, 23, true)
        val blurred = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val filter = Paint(Paint.FILTER_BITMAP_FLAG)
        Canvas(blurred).apply {
            drawBitmap(small, null, Rect(0, 0, SIZE, SIZE), filter)
            val c = SIZE / 2f
            val mask = Paint().apply {
                shader = RadialGradient(
                    c, c, FADE_END_RADIUS, intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.BLACK),
                    floatArrayOf(0f, ROUND_RADIUS / FADE_END_RADIUS, 1f), Shader.TileMode.CLAMP,
                )
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            }
            drawRect(0f, 0f, SIZE.toFloat(), SIZE.toFloat(), mask)
        }
        if (small !== target) small.recycle()
        Canvas(target).drawBitmap(blurred, 0f, 0f, filter)
        blurred.recycle()
        return target
    }

    data class Item(val frame: ByteArray, val seconds: Int)

    /** Two, because a clip of only one frame has not been tried on the badge. */
    const val STILL_FRAMES = 2
    private const val STILL_SECONDS = 10

    data class ClipResult(val frames: Int, val bytes: Long, val rate: Int, val scale: Int)

    /**
     * Writes a looping photo clip. The frame rate is one frame per g seconds, where g is the greatest
     * common divisor of all display times, so each photo is stored as few times as possible (the badge
     * plays `movi` in order and cannot repeat a frame by index). A single photo just stays on the screen,
     * so its display time does not matter: it is stored [STILL_FRAMES] times at a rate known to play.
     */
    fun writePhotoClip(items: List<Item>, file: File): ClipResult {
        require(items.isNotEmpty()) { "no photos" }
        require(items.all { it.seconds >= 1 }) { "display time must be at least 1 s" }
        val still = items.size == 1
        val g = if (still) STILL_SECONDS else items.map { it.seconds }.reduce(::gcd)
        val writer = AviMjpegWriter(file, rate = 1, scale = g)
        writer.use {
            for (item in items) repeat(if (still) STILL_FRAMES else item.seconds / g) { writer.addFrame(item.frame) }
            val bytes = writer.finish()
            return ClipResult(writer.frameCount, bytes, 1, g)
        }
    }

    private tailrec fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)
}

package dev.n88badge.media

import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Rect
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.roundToInt

/**
 * Which part of a photo goes onto the badge: a square around ([centerX], [centerY]) in relative
 * coordinates. [zoom] 1 is the largest square that fits; 2 shows half of that side length.
 */
data class Crop(val centerX: Float = 0.5f, val centerY: Float = 0.5f, val zoom: Float = 1f) {
    init { require(zoom >= 1f) { "zoom must be at least 1" } }

    /** The crop square in pixels of a [width] × [height] image, moved inside the image if needed. */
    fun square(width: Int, height: Int): Rect {
        val side = (minOf(width, height) / zoom).roundToInt().coerceIn(1, minOf(width, height))
        val left = (centerX * width - side / 2f).roundToInt().coerceIn(0, width - side)
        val top = (centerY * height - side / 2f).roundToInt().coerceIn(0, height - side)
        return Rect(left, top, left + side, top + side)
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
     * Decodes [source] straight to a [SIZE] × [SIZE] sRGB bitmap of the chosen [crop]. The decoder scales
     * first and crops after, so a 4K photo is never held in memory at full size. EXIF rotation is applied
     * by the decoder.
     */
    fun render(source: ImageDecoder.Source, crop: Crop): Bitmap =
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val w = info.size.width
            val h = info.size.height
            val square = crop.square(w, h)
            val s = SIZE.toDouble() / square.width()
            val tw = maxOf(SIZE, (w * s).roundToInt())
            val th = maxOf(SIZE, (h * s).roundToInt())
            val left = (square.left * s).roundToInt().coerceIn(0, tw - SIZE)
            val top = (square.top * s).roundToInt().coerceIn(0, th - SIZE)
            decoder.setTargetSize(tw, th)
            decoder.crop = Rect(left, top, left + SIZE, top + SIZE)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            decoder.memorySizePolicy = ImageDecoder.MEMORY_POLICY_DEFAULT
        }

    /** Encodes a frame and makes sure the badge can show it. Throws when the encoder output is not usable. */
    fun encode(bitmap: Bitmap, quality: Int = DEFAULT_QUALITY): ByteArray {
        require(bitmap.width == SIZE && bitmap.height == SIZE) { "frame must be ${SIZE}x$SIZE" }
        val out = ByteArrayOutputStream(64 * 1024)
        check(bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)) { "JPEG encoder failed" }
        val jpeg = JpegCheck.normalizeLayout(out.toByteArray())
        JpegCheck.badgeProblem(jpeg)?.let { error("frame not usable on the badge: $it") }
        return jpeg
    }

    data class Item(val frame: ByteArray, val seconds: Int)

    data class ClipResult(val frames: Int, val bytes: Long, val rate: Int, val scale: Int)

    /**
     * Writes a looping photo clip. The frame rate is one frame per g seconds, where g is the greatest
     * common divisor of all display times, so each photo is stored as few times as possible (the badge
     * plays `movi` in order and cannot repeat a frame by index).
     */
    fun writePhotoClip(items: List<Item>, file: File): ClipResult {
        require(items.isNotEmpty()) { "no photos" }
        require(items.all { it.seconds >= 1 }) { "display time must be at least 1 s" }
        val g = items.map { it.seconds }.reduce(::gcd)
        val writer = AviMjpegWriter(file, rate = 1, scale = g)
        writer.use {
            for (item in items) repeat(item.seconds / g) { writer.addFrame(item.frame) }
            val bytes = writer.finish()
            return ClipResult(writer.frameCount, bytes, 1, g)
        }
    }

    private tailrec fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)
}

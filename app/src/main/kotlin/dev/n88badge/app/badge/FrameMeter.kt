package dev.n88badge.app.badge

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import androidx.core.net.toUri
import dev.n88badge.app.data.FrameSize
import dev.n88badge.app.data.ItemEntity
import dev.n88badge.app.data.MediaKind
import dev.n88badge.app.data.PlaylistRepository
import dev.n88badge.app.data.readGif
import dev.n88badge.media.GifFrames
import dev.n88badge.media.Motion
import dev.n88badge.media.PhotoFrames
import dev.n88badge.media.VideoFrames
import dev.n88badge.media.VideoSpec
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext

/**
 * Finds out how much room a photo or video takes: makes a few frames of it exactly like the clip does
 * and notes their size for every motion setting. Guessing is not enough, because a detailed video
 * needs twice as much as a calm one.
 */
class FrameMeter(private val context: Context, private val playlists: PlaylistRepository, private val log: (String) -> Unit) {
    /** Measures, one after the other, whatever was added or changed. Runs as long as the app does. */
    suspend fun run() {
        val tried = mutableSetOf<String>()
        playlists.playlists.conflate().collect { all ->
            for (p in all) for (item in p.items) {
                if (item.frameKey in p.sizes || !tried.add(item.frameKey)) continue
                try {
                    playlists.saveFrameSize(measure(item))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // e.g. deleted from the gallery; the usual size stays in use
                    log("size not measured: ${e.javaClass.simpleName}")
                }
            }
        }
    }

    suspend fun measure(item: ItemEntity): FrameSize = withContext(Dispatchers.Default) {
        val sizes = ArrayList<IntArray>()
        val note: (Bitmap) -> Unit = { frame -> sizes += QUALITIES.map { PhotoFrames.encode(frame, it).size }.toIntArray() }
        val uri = item.uri.toUri()
        when (item.kind) {
            MediaKind.PHOTO -> {
                val bitmap = PhotoFrames.render(ImageDecoder.createSource(context.contentResolver, uri), item.crop)
                note(bitmap)
                bitmap.recycle()
            }
            MediaKind.GIF -> {
                val gif = checkNotNull(readGif(context, uri)?.let { GifFrames.open(it) }) { "GIF not playable" }
                try {
                    val out = Bitmap.createBitmap(PhotoFrames.SIZE, PhotoFrames.SIZE, Bitmap.Config.ARGB_8888)
                    moments(item).forEach { ms -> PhotoFrames.drawFramed(gif.frameAt(ms, gif.backgroundFor(item.crop)), item.crop, out); note(out) }
                    out.recycle()
                } finally {
                    gif.release()
                }
            }
            MediaKind.VIDEO -> moments(item).forEach { ms ->
                // a part of one microsecond is exactly one frame
                VideoFrames.convert({ it.setDataSource(context, uri, null) }, VideoSpec(1, 50, item.crop, ms * 1000, ms * 1000 + 1), overlay = note) { _, _ -> }
            }
        }
        // samples of a video miss by a few percent; a little on top makes "fits" more likely to be true
        val margin = if (item.kind.moves) MARGIN else 1.0
        val mean = QUALITIES.indices.map { q -> (sizes.sumOf { it[q] } * margin / sizes.size).toInt() }
        FrameSize(item.frameKey, still = mean[0], calm = mean[1], normal = mean[2], fast = mean[3])
    }

    /** Evenly spread over the chosen part. */
    private fun moments(item: ItemEntity): List<Long> {
        val n = (item.usedMs / 500).coerceIn(MIN_SAMPLES, MAX_SAMPLES)
        return (0 until n).map { item.startMs + item.usedMs * (2 * it + 1) / (2 * n) }
    }

    private companion object {
        val QUALITIES = listOf(PhotoFrames.DEFAULT_QUALITY, Motion.CALM.quality, Motion.NORMAL.quality, Motion.FAST.quality)
        const val MIN_SAMPLES = 8L
        const val MAX_SAMPLES = 24L
        const val MARGIN = 1.03
    }
}

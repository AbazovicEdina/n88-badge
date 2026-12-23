package dev.n88badge.app.badge

import android.content.Context
import android.graphics.ImageDecoder
import android.media.MediaExtractor
import androidx.core.net.toUri
import dev.n88badge.app.data.GiftClips
import dev.n88badge.app.data.MediaKind
import dev.n88badge.app.data.Playlist
import dev.n88badge.app.data.readGif
import dev.n88badge.media.AviMjpegReader
import dev.n88badge.media.AviMjpegWriter
import dev.n88badge.media.GifFrames
import dev.n88badge.media.PhotoFrames
import dev.n88badge.media.VideoFrames
import dev.n88badge.media.VideoSpec
import java.io.File
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext

/** Turns a playlist into one looping clip file for the badge. */
class ClipRenderer(private val context: Context) {
    /** [largest]: bytes of the largest frame. */
    data class Result(val file: File, val frames: Int, val bytes: Long, val largest: Int)

    /** Writes the clip to [file]. [onProgress] gets the share that is done, 0 to 100. */
    suspend fun render(playlist: Playlist, file: File = uploadFile(playlist), onProgress: (Int) -> Unit): Result = withContext(Dispatchers.Default) {
        file.parentFile?.mkdirs()
        if (playlist.isGift) return@withContext giftClip(playlist, file)
        require(playlist.items.isNotEmpty()) { "empty playlist" }
        if (!playlist.hasVideos) renderPhotos(playlist, file, onProgress) else renderMixed(playlist, file, onProgress)
    }

    /** A gift brings its finished clip; it was checked when it arrived. */
    private fun giftClip(playlist: Playlist, file: File): Result {
        GiftClips(context).file(playlist.id).copyTo(file, overwrite = true)
        val reader = AviMjpegReader(file)
        return Result(file, reader.frameCount, file.length(), reader.largestFrame)
    }

    private fun uploadFile(playlist: Playlist) = File(File(context.cacheDir, "clips"), "playlist_${playlist.id}.avi")

    /** Photos only: one frame per g seconds (g = greatest common divisor of the display times). */
    private suspend fun renderPhotos(playlist: Playlist, file: File, onProgress: (Int) -> Unit): Result {
        val items = playlist.items.mapIndexed { i, item ->
            coroutineContext.ensureActive()
            val bitmap = PhotoFrames.render(ImageDecoder.createSource(context.contentResolver, item.uri.toUri()), item.crop)
            val frame = PhotoFrames.encode(bitmap)
            bitmap.recycle()
            onProgress(100 * (i + 1) / playlist.items.size)
            PhotoFrames.Item(frame, item.seconds)
        }
        val r = PhotoFrames.writePhotoClip(items, file)
        return Result(file, r.frames, r.bytes, items.maxOf { it.frame.size })
    }

    /** With videos the whole clip runs at the motion frame rate; a photo then fills every frame of its time. */
    private suspend fun renderMixed(playlist: Playlist, file: File, onProgress: (Int) -> Unit): Result {
        val motion = playlist.entity.motion
        val expected = (playlist.totalMs * motion.fps / 1000).coerceAtLeast(1)
        val job = coroutineContext.job
        AviMjpegWriter(file, rate = motion.fps, scale = 1).use { writer ->
            // also called while a long video is converted, so leaving does not keep the phone busy
            val add: (ByteArray, Int) -> Unit = { jpeg, slots ->
                job.ensureActive()
                repeat(slots) { writer.addFrame(jpeg) }
                onProgress((100 * writer.frameCount / expected).toInt().coerceAtMost(100))
            }
            playlist.items.forEach { item ->
                val uri = item.uri.toUri()
                if (item.kind == MediaKind.PHOTO) {
                    val bitmap = PhotoFrames.render(ImageDecoder.createSource(context.contentResolver, uri), item.crop)
                    val frame = PhotoFrames.encode(bitmap, motion.quality)
                    bitmap.recycle()
                    add(frame, item.seconds * motion.fps)
                } else if (item.kind == MediaKind.GIF) {
                    val gif = checkNotNull(readGif(context, uri)?.let { GifFrames.open(it) }) { "GIF not playable" }
                    val spec = VideoSpec(motion.fps, motion.quality, item.crop, item.startMs * 1000, item.endMs * 1000)
                    try {
                        gif.convert(spec, add)
                    } finally {
                        gif.release()
                    }
                } else {
                    val open: (MediaExtractor) -> Unit = { it.setDataSource(context, uri, null) }
                    val spec = VideoSpec(motion.fps, motion.quality, item.crop, item.startMs * 1000, item.endMs * 1000)
                    VideoFrames.convert(open, spec, onFrame = add)
                }
            }
            val bytes = writer.finish()
            return Result(file, writer.frameCount, bytes, writer.maxFrame)
        }
    }
}

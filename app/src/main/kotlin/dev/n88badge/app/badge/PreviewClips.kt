package dev.n88badge.app.badge

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.n88badge.app.data.Playlist
import dev.n88badge.media.AviMjpegReader
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Clips to watch on the phone. They are made like the ones for the badge, so the preview shows the real
 * frame rate, sharpness and edges. The last few are kept, so going back to another motion setting does
 * not make the clip again.
 */
class PreviewClips(context: Context, private val renderer: ClipRenderer) {
    private val dir = File(context.cacheDir, "previews")
    private val one = Mutex()

    /** The clip of [p] as it is now. [onProgress] gets the share that is done, 0 to 100. */
    suspend fun clip(p: Playlist, onProgress: (Int) -> Unit): PreviewClip = one.withLock {
        withContext(Dispatchers.IO) {
            val file = File(dir, "${p.fingerprint}.avi")
            if (file.exists()) {
                file.setLastModified(System.currentTimeMillis())
            } else {
                // under another name until it is complete
                val part = File(dir, "part")
                renderer.render(p, part, onProgress)
                check(part.renameTo(file)) { "clip not saved" }
                dir.listFiles().orEmpty().sortedByDescending { it.lastModified() }.drop(KEPT).forEach { it.delete() }
            }
            PreviewClip(file)
        }
    }

    /** At the start of the app: a newer version may make clips differently. */
    suspend fun clear() = one.withLock { withContext(Dispatchers.IO) { dir.deleteRecursively() } }

    private companion object {
        const val KEPT = 4
    }
}

/** A finished clip and its pictures. One picture at a time. */
class PreviewClip(file: File) {
    private val reader = AviMjpegReader(file)
    val bytes: Long = file.length()
    val lengthMs: Long get() = reader.lengthMs

    // one is on the screen, one may still be drawn, one is free for the next picture
    private val buffers = arrayOfNulls<Bitmap>(3)
    private var next = 0

    fun frameAt(ms: Long): Int = reader.frameAt(ms)

    /** Frame [i], or null when it cannot be read. Valid until two more pictures were asked for. */
    suspend fun picture(i: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val jpeg = reader.frame(i)
            val options = BitmapFactory.Options().apply { inMutable = true; inBitmap = buffers[next] }
            BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, options)?.also { buffers[next] = it; next = (next + 1) % buffers.size }
        }.getOrNull()?.asImageBitmap()
    }
}

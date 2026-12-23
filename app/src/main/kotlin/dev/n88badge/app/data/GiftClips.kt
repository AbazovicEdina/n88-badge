package dev.n88badge.app.data

import android.content.Context
import java.io.File

/**
 * The finished clips of playlists that came as a gift, in the app's own files. They stay until the playlist
 * is deleted for good, and they leave the phone only to the badge or in a gift the user sends on.
 */
class GiftClips(context: Context) {
    private val dir = File(context.filesDir, "gifts")

    fun file(playlistId: Long) = File(dir, "$playlistId.avi")

    /** Moves an already checked clip into place. */
    fun store(playlistId: Long, clip: File) {
        dir.mkdirs()
        val target = file(playlistId)
        if (!clip.renameTo(target)) {
            clip.copyTo(target, overwrite = true)
            clip.delete()
        }
    }

    fun delete(playlistId: Long) {
        file(playlistId).delete()
    }

    /** Clips whose playlist is gone, e.g. when the app was closed before "Rückgängig" ran out. */
    fun deleteAllBut(playlistIds: Set<Long>) {
        dir.listFiles()?.filter { it.nameWithoutExtension.toLongOrNull() !in playlistIds }?.forEach { it.delete() }
    }
}

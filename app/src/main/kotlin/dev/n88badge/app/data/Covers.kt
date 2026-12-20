package dev.n88badge.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.graphics.scale
import java.io.File

/**
 * Cover pictures of playlists and the own picture of the badge, stored as small copies in the app's own files: they stay even when
 * the original is removed from the gallery, and they never leave the phone.
 */
class Covers(context: Context) {
    private val dir = File(context.filesDir, "covers")

    fun file(playlistId: Long) = File(dir, "$playlistId.jpg")

    /** Saves [picture] (any size, square) as the cover of [playlistId]. */
    fun save(playlistId: Long, picture: Bitmap) {
        dir.mkdirs()
        val small = if (picture.width > SIDE) picture.scale(SIDE, SIDE) else picture
        val tmp = File(dir, "$playlistId.tmp")
        tmp.outputStream().use { check(small.compress(Bitmap.CompressFormat.JPEG, 90, it)) { "cover not written" } }
        if (small !== picture) small.recycle()
        check(tmp.renameTo(file(playlistId)) || (file(playlistId).delete() && tmp.renameTo(file(playlistId)))) { "cover not stored" }
    }

    /** Stores an already encoded cover, e.g. when a removed playlist comes back. */
    fun write(playlistId: Long, jpeg: ByteArray) {
        dir.mkdirs()
        file(playlistId).writeBytes(jpeg)
    }

    fun load(playlistId: Long): Bitmap? = file(playlistId).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }

    fun delete(playlistId: Long) {
        file(playlistId).delete()
    }

    companion object {
        /** Stands in for a playlist's id: the own picture of the badge. Ids of playlists start at 1. */
        const val BADGE = 0L

        /** Large enough for the ticket on any screen density. */
        private const val SIDE = 256
    }
}

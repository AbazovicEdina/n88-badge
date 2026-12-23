package dev.n88badge.app.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.RoomWarnings
import dev.n88badge.media.Crop
import dev.n88badge.media.Motion

/** [GIF] is an animated GIF; it is cut and framed like a video. A still GIF is a [PHOTO]. */
enum class MediaKind {
    PHOTO, VIDEO, GIF;

    /** Takes a part of a timeline (start and end) instead of a display time. */
    val moves get() = this != PHOTO
}

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val motion: Motion = Motion.NORMAL,
    val createdAt: Long,
    /** File name of the uploaded clip on the badge, if any. */
    val badgeFileName: String? = null,
    val uploadedAt: Long? = null,
    /** Size of that clip, to show how much space it takes and frees. */
    val clipBytes: Long? = null,
    /** [Playlist.fingerprint] of what that clip was made from, to tell when the playlist changed since. */
    val clipFingerprint: String? = null,
    /** Motion setting of that clip; its photos and videos are the [SentItem]s. Null when the app does not know them. */
    val sentMotion: Motion? = null,
    /**
     * The older clip is to stay on the badge although the playlist changed: [Playlist.fingerprint] of the
     * changed playlist this was chosen for. Another change makes it a new question.
     */
    val keepClipFor: String? = null,
    /**
     * When the own cover picture was saved (see [Covers]); null shows the first item instead. Also
     * tells the screens to load the picture again.
     */
    val coverAt: Long? = null,
    /** Colour of the ticket stub: a position in the stub colours (0 = kraft paper), or a mixed colour (see [isOwnColor]). */
    @ColumnInfo(defaultValue = "0") val color: Int = 0,
    /** The [FolderEntity] it belongs to; null = in no folder. */
    val folderId: Long? = null,
    /**
     * Set when the playlist came as a gift: the gift's id and the playlist's place in it. A gift holds a finished
     * clip (see [dev.n88badge.app.gift.Gifts]) instead of photos and videos.
     */
    val giftKey: String? = null,
    /** The gift's real name; [name] says "Überraschung 1" while it is [wrapped]. */
    val giftName: String? = null,
    /** Who sent the gift and their note, as they wrote them; both may be empty. */
    val giftFrom: String? = null,
    val giftNote: String? = null,
    /** Name and picture stay hidden until the gift is on the badge or unwrapped in the app. */
    @ColumnInfo(defaultValue = "0") val wrapped: Boolean = false,
    /** Size and length of the gift's clip. */
    val giftBytes: Long? = null,
    val giftMs: Long? = null,
)

/**
 * Measured size of one frame of a photo or video in bytes: as a photo in a playlist of photos only
 * ([still]) and next to videos for each motion setting. Belongs to what [ItemEntity.frameKey] names, so a
 * changed framing or part is measured again.
 */
@Entity(tableName = "frame_sizes")
data class FrameSize(
    @PrimaryKey val frameKey: String,
    val still: Int,
    val calm: Int,
    val normal: Int,
    val fast: Int,
) {
    fun bytes(motion: Motion): Long = when (motion) {
        Motion.CALM -> calm
        Motion.NORMAL -> normal
        Motion.FAST -> fast
    }.toLong()
}

/** A folder that groups playlists on the start screen. Only the app knows it; it never goes to the badge. */
@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
)

@Entity(
    tableName = "items",
    foreignKeys = [ForeignKey(PlaylistEntity::class, ["id"], ["playlistId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("playlistId")],
)
data class ItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val playlistId: Long,
    val position: Int,
    /** Content URI from the photo picker; read access is kept with a persisted permission. */
    val uri: String,
    val kind: MediaKind,
    /** Photos: display time. */
    val seconds: Int = DEFAULT_PHOTO_SECONDS,
    val cropX: Float = 0.5f,
    val cropY: Float = 0.5f,
    val zoom: Float = 1f,
    /** What fills the edge when zoomed out below 1: [dev.n88badge.media.Backdrop.BLUR] or a colour. */
    @ColumnInfo(defaultValue = "0") val fill: Int = 0,
    /** Videos: the part that is used, and the full length. */
    val startMs: Long = 0,
    val endMs: Long = 0,
    val durationMs: Long = 0,
) {
    val crop: Crop get() = Crop(cropX, cropY, zoom.coerceAtLeast(Crop.MIN_ZOOM), fill)
    val usedMs: Long get() = if (kind.moves) (endMs - startMs).coerceAtLeast(0) else seconds * 1000L

    /** What its frames look like: the file, the part and the framing. Finds its [FrameSize]. */
    val frameKey: String get() = listOf(uri, kind.name, cropX, cropY, zoom, fill, startMs, endMs).joinToString(" ")

    companion object {
        const val DEFAULT_PHOTO_SECONDS = 10
        /**
         * Next to videos every second of a photo is stored as many frames, so photos start shorter
         * there.
         */
        const val MIXED_PHOTO_SECONDS = 3
        /** Videos start with their first seconds only, because they take a lot of space on the badge. */
        const val DEFAULT_VIDEO_MS = 5_000L
    }
}

/**
 * An item as it was when the clip on the badge was made, so that later changes of the playlist can be
 * discarded. The id it had then means nothing any more.
 */
@Suppress(RoomWarnings.PRIMARY_KEY_FROM_EMBEDDED_IS_DROPPED, RoomWarnings.INDEX_FROM_EMBEDDED_ENTITY_IS_DROPPED)
@Entity(
    tableName = "sent_items",
    primaryKeys = ["playlistId", "position"],
    foreignKeys = [ForeignKey(PlaylistEntity::class, ["id"], ["playlistId"], onDelete = ForeignKey.CASCADE)],
)
data class SentItem(@Embedded val item: ItemEntity)

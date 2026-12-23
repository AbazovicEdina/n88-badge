package dev.n88badge.app.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.core.net.toUri
import dev.n88badge.media.ClipEstimate
import dev.n88badge.media.GifFrames
import dev.n88badge.media.Motion
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.withContext

/**
 * A playlist with its items in order, plus what the UI shows about it. [sizes]: measured frame sizes by
 * [ItemEntity.frameKey], as far as known.
 */
data class Playlist(val entity: PlaylistEntity, val items: List<ItemEntity>, val sizes: Map<String, FrameSize> = emptyMap()) {
    val id get() = entity.id
    val name get() = entity.name
    /** Came as a gift: a finished clip instead of photos and videos. */
    val isGift get() = entity.giftKey != null
    /** Has something that can go on the badge. */
    val hasContent get() = items.isNotEmpty() || isGift
    val photos get() = items.count { it.kind == MediaKind.PHOTO }
    /** Videos and animated GIFs. */
    val videos get() = items.count { it.kind.moves }
    val hasVideos get() = videos > 0
    val totalMs get() = if (isGift) entity.giftMs ?: 0 else items.sumOf { it.usedMs }
    /** A single photo: it just stays on the screen, so it has no display time to speak of. */
    val isStill get() = items.size == 1 && !hasVideos
    /** Shown on the ticket while there is no own cover picture. */
    val firstItem get() = items.firstOrNull()
    /** Size of the clip with everything in it. */
    val estimatedBytes: Long get() = if (isGift) entity.giftBytes ?: 0 else ClipEstimate.bytes(items.map { part(it) }, entity.motion)

    private fun part(item: ItemEntity): ClipEstimate.Part {
        val size = sizes[item.frameKey]
        val bytes = if (hasVideos) size?.bytes(entity.motion) else size?.still?.toLong()
        return if (item.kind == MediaKind.PHOTO) ClipEstimate.Part.Photo(item.seconds, bytes) else ClipEstimate.Part.Video(item.usedMs, bytes)
    }

    /**
     * What one item takes up in a clip with videos, also for another length than the saved one (while
     * editing). In a playlist of photos only a photo is stored once, however long it shows.
     */
    fun bytesOf(item: ItemEntity, ms: Long = item.usedMs): Long {
        val frame = sizes[item.frameKey]?.bytes(entity.motion) ?: ClipEstimate.videoFrameBytes(entity.motion)
        return ClipEstimate.frames(listOf(ClipEstimate.Part.Video(ms)), entity.motion) * (frame + ClipEstimate.FRAME_OVERHEAD_BYTES)
    }

    /**
     * Everything the clip is made of: the motion setting and each item with its framing and timing,
     * in order. Name, colour and cover are not part of it, because they do not change the clip.
     */
    val fingerprint: String
        get() {
            // a gift's clip never changes
            val text = if (isGift) "gift " + entity.giftKey else buildString {
                append(entity.motion.name)
                items.forEach { i ->
                    append('\n').append(i.uri).append(' ').append(i.kind.name).append(' ').append(i.seconds)
                    append(' ').append(i.cropX).append(' ').append(i.cropY).append(' ').append(i.zoom).append(' ').append(i.fill)
                    append(' ').append(i.startMs).append(' ').append(i.endMs)
                }
            }
            val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
            return digest.take(12).joinToString("") { "%02x".format(it) }
        }

    /** Whether the clip on the badge shows this playlist as it is now. */
    val onBadge: OnBadge
        get() = when {
            entity.badgeFileName == null -> OnBadge.NO
            entity.clipFingerprint == fingerprint -> OnBadge.CURRENT
            else -> OnBadge.CHANGED
        }

    /**
     * The older clip stays on the badge although the playlist changed, because the user said so or because
     * there is nothing left in it to send.
     */
    val keepsClip: Boolean get() = onBadge == OnBadge.CHANGED && (!hasContent || entity.keepClipFor == fingerprint)

    /** Changed since it was sent, and the app knows what it was like then. */
    val canDiscard: Boolean get() = onBadge == OnBadge.CHANGED && entity.sentMotion != null
}

/** [CHANGED]: a clip is on the badge, but the playlist was changed after it was sent (or before the app knew). */
enum class OnBadge { NO, CURRENT, CHANGED }

/**
 * Something removed that can still be brought back with [PlaylistRepository.restore]. Access to the
 * photos and videos is kept until [PlaylistRepository.forget].
 */
class Removed internal constructor(
    internal val playlists: List<PlaylistEntity>,
    internal val items: List<ItemEntity>,
    internal val covers: Map<Long, ByteArray>,
    internal val sent: List<SentItem> = emptyList(),
)

/** What a playlist was like before [PlaylistRepository.discardChanges]. */
class Discarded internal constructor(internal val playlistId: Long, internal val motion: Motion, internal val items: List<ItemEntity>)

class PlaylistRepository(private val context: Context, private val dao: PlaylistDao) {
    val covers = Covers(context)
    val giftClips = GiftClips(context)

    private val sizes: Flow<Map<String, FrameSize>> = dao.frameSizes().map { all -> all.associateBy { it.frameKey } }

    val playlists: Flow<List<Playlist>> = combine(dao.playlists(), dao.allItems(), sizes) { lists, items, sizes ->
        val byList = items.groupBy { it.playlistId }
        lists.map { Playlist(it, byList[it.id].orEmpty(), sizes) }
    }

    fun playlist(id: Long): Flow<Playlist?> =
        combine(dao.playlist(id), dao.items(id), sizes) { p, items, sizes -> p?.let { Playlist(it, items, sizes) } }
            .onEach { if (it != null) lastSeen = it }

    @Volatile private var lastSeen: Playlist? = null

    /** The playlist as it was last shown, so a screen about it is not empty until the database answers. */
    fun lastSeen(id: Long): Playlist? = lastSeen?.takeIf { it.id == id }

    suspend fun saveFrameSize(size: FrameSize) = dao.saveFrameSize(size)

    fun item(id: Long): Flow<ItemEntity?> = dao.item(id)

    /** Folders for the start screen, by name. */
    val folders: Flow<List<FolderEntity>> = dao.folders()

    suspend fun createFolder(name: String): Long = dao.insertFolder(FolderEntity(name = name.trim(), createdAt = System.currentTimeMillis()))

    suspend fun renameFolder(folder: FolderEntity, name: String) = dao.updateFolder(folder.copy(name = name.trim().ifEmpty { folder.name }))

    /** The folder goes; its playlists stay, in no folder. */
    suspend fun deleteFolder(id: Long) = dao.deleteFolder(id)

    /** Moves a playlist into a folder; null takes it out of any folder. */
    suspend fun setFolder(playlistId: Long, folderId: Long?) = dao.setFolder(playlistId, folderId)

    /** Clips this app uploaded, by their file name on the badge. */
    val badgeClips: Flow<Map<String, PlaylistEntity>> = dao.playlists().map { list ->
        list.mapNotNull { p -> p.badgeFileName?.let { it to p } }.toMap()
    }

    /** After reading the badge: playlists whose clip is gone are no longer marked. Null = unknown. */
    suspend fun forgetMissing(names: Set<String>?) {
        if (names != null) dao.forgetMissing(names.toList())
    }

    /** A new, empty playlist, in [folderId] when given. */
    suspend fun create(name: String, folderId: Long? = null): Long =
        dao.insert(PlaylistEntity(name = name, createdAt = System.currentTimeMillis(), folderId = folderId))

    suspend fun rename(playlist: PlaylistEntity, name: String) = dao.update(playlist.copy(name = name.trim().ifEmpty { playlist.name }))

    suspend fun setMotion(playlist: PlaylistEntity, motion: Motion) = dao.update(playlist.copy(motion = motion))

    suspend fun setColor(playlist: PlaylistEntity, color: Int) = dao.update(playlist.copy(color = color))

    /** Stores [picture] as the playlist's own cover; null goes back to the first item. */
    suspend fun setCover(playlistId: Long, picture: Bitmap?) = withContext(Dispatchers.IO) {
        if (picture == null) covers.delete(playlistId) else covers.save(playlistId, picture)
        val p = dao.playlistNow(playlistId) ?: return@withContext
        dao.update(p.copy(coverAt = if (picture == null) null else System.currentTimeMillis()))
    }

    /** [sent]: the playlist as the clip was made from it; it may have changed since. */
    suspend fun markUploaded(sent: Playlist, badgeFileName: String, bytes: Long) =
        dao.markSent(sent.id, sent.entity.motion, sent.items) {
            it.copy(
                badgeFileName = badgeFileName, uploadedAt = System.currentTimeMillis(), clipBytes = bytes,
                clipFingerprint = sent.fingerprint, keepClipFor = null,
            ).let { p -> if (p.wrapped) unwrapped(p) else p }
        }

    // ------------------------------------------------------------------ gifts

    /** A gift that arrived: [clip] is checked already and moves into the app's files. */
    suspend fun addGift(entity: PlaylistEntity, clip: File, cover: Bitmap?): Long = withContext(Dispatchers.IO) {
        val id = dao.insert(entity)
        giftClips.store(id, clip)
        // kept aside until the gift is unwrapped (see [unwrapped])
        if (cover != null) covers.save(id, cover)
        id
    }

    /** The playlists of the gift with id [giftId], in the order they came. */
    suspend fun giftPlaylists(giftId: String): List<PlaylistEntity> = dao.giftPlaylists("$giftId/%")

    /** How many gifts arrived so far that are still here, to number the wrapped ones. */
    suspend fun giftCount(): Int = dao.giftCount()

    /** Id of the folder with that name; made when there is none. */
    suspend fun folderNamed(name: String): Long = dao.folderNamed(name)?.id ?: createFolder(name)

    /** Shows a gift's name and picture. */
    suspend fun unwrap(playlistId: Long) = withContext(Dispatchers.IO) {
        val p = dao.playlistNow(playlistId) ?: return@withContext
        if (p.wrapped) dao.update(unwrapped(p))
    }

    private fun unwrapped(p: PlaylistEntity) = p.copy(
        name = p.giftName?.takeIf { it.isNotBlank() } ?: p.name, wrapped = false,
        coverAt = if (covers.file(p.id).exists()) System.currentTimeMillis() else p.coverAt,
    )

    /**
     * For clips sent before the app kept what they were made from: a playlist that did not change since
     * still tells.
     */
    suspend fun completeSent() = withContext(Dispatchers.IO) {
        playlists.first().filter { it.entity.sentMotion == null && it.onBadge == OnBadge.CURRENT }
            .forEach { dao.saveSent(it.id, it.entity.motion, it.items) }
    }

    /** Whether the older clip stays on the badge, until [playlist] changes again (see [Playlist.keepsClip]). */
    suspend fun keepClip(playlist: Playlist, keep: Boolean) = dao.setKeepClip(playlist.id, if (keep) playlist.fingerprint else null)

    /**
     * Takes a changed playlist back to what is on the badge: order, framing, parts, times and motion. Name,
     * colour, cover and folder stay, because they are not on the badge. Can be taken back with
     * [undoDiscard] until [forget]; null when there is nothing to go back to.
     */
    suspend fun discardChanges(playlistId: Long): Discarded? = withContext(Dispatchers.IO) {
        val now = dao.playlistNow(playlistId) ?: return@withContext null
        val motion = now.sentMotion ?: return@withContext null
        val before = Discarded(playlistId, now.motion, dao.itemsNow(playlistId))
        dao.replaceContent(playlistId, motion, dao.sentItemsNow(playlistId).map { it.item.copy(id = 0) })
        before
    }

    suspend fun undoDiscard(before: Discarded) = withContext(Dispatchers.IO) {
        dao.replaceContent(before.playlistId, before.motion, before.items)
    }

    /** The changes stay discarded: access to photos and videos only they used ends. */
    suspend fun forget(before: Discarded) = release(before.items)

    /** Deletes a playlist; it can be brought back with [restore] until [forget]. */
    suspend fun delete(playlist: Playlist): Removed = withContext(Dispatchers.IO) {
        val cover = covers.file(playlist.id).takeIf { it.exists() }?.readBytes()
        val sent = dao.sentItemsNow(playlist.id)
        dao.deletePlaylist(playlist.id)
        covers.delete(playlist.id)
        Removed(listOf(playlist.entity), playlist.items, listOfNotNull(cover?.let { playlist.id to it }).toMap(), sent)
    }

    /** Brings back what was removed, at the places it had. */
    suspend fun restore(removed: Removed) = withContext(Dispatchers.IO) {
        removed.playlists.forEach { dao.insert(it) }
        dao.insertSentItems(removed.sent)
        removed.covers.forEach { (id, bytes) -> covers.write(id, bytes) }
        removed.items.groupBy { it.playlistId }.forEach { (playlistId, back) ->
            val order = dao.itemsNow(playlistId).toMutableList()
            dao.insertItems(back)
            back.sortedBy { it.position }.forEach { order.add(it.position.coerceAtMost(order.size), it) }
            dao.reorder(order)
        }
    }

    /** What was removed stays removed: access to photos and videos no playlist uses any more ends, clips of gifts go. */
    suspend fun forget(removed: Removed) {
        removed.playlists.filter { it.giftKey != null && dao.playlistNow(it.id) == null }.forEach { giftClips.delete(it.id) }
        release(removed.items + removed.sent.map { it.item })
    }

    private suspend fun release(items: List<ItemEntity>) = items.map { it.uri }.distinct().forEach { releaseIfUnused(it) }

    /**
     * Ends access to photos and videos that no playlist uses, e.g. left over when the app was closed early,
     * and forgets the sizes measured for them.
     */
    suspend fun releaseUnused() = withContext(Dispatchers.IO) {
        context.contentResolver.persistedUriPermissions.forEach { releaseIfUnused(it.uri.toString()) }
        val used = (dao.allItems().first() + dao.allSentItemsNow().map { it.item }).map { it.frameKey }.toSet()
        dao.frameKeysNow().filterNot { it in used }.forEach { dao.deleteFrameSize(it) }
        giftClips.deleteAllBut(dao.idsNow().toSet())
    }

    /** A copy with the same items, framing and look, named [name]; it is not on the badge yet. */
    suspend fun duplicate(playlist: Playlist, name: String): Long = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val hasCover = playlist.entity.coverAt != null && covers.file(playlist.id).exists()
        val id = dao.insert(
            playlist.entity.copy(
                id = 0, name = name, createdAt = now, badgeFileName = null, uploadedAt = null, clipBytes = null,
                clipFingerprint = null, sentMotion = null, keepClipFor = null, coverAt = if (hasCover) now else null,
            ),
        )
        dao.insertItems(playlist.items.map { it.copy(id = 0, playlistId = id) })
        if (hasCover) covers.write(id, covers.file(playlist.id).readBytes())
        id
    }

    /** Ids of items whose photo or video cannot be opened any more (deleted from the gallery, or access lost). */
    suspend fun missing(items: List<ItemEntity>): Set<Long> = withContext(Dispatchers.IO) {
        val gone = items.map { it.uri }.distinct().filterNot { canOpen(it) }.toSet()
        items.filter { it.uri in gone }.map { it.id }.toSet()
    }

    private fun canOpen(uri: String): Boolean =
        runCatching { context.contentResolver.openFileDescriptor(uri.toUri(), "r")?.use { true } ?: false }.getOrDefault(false)

    /** Adds picked photos and videos at the end. Keeps read access to them across restarts. */
    suspend fun addMedia(playlistId: Long, uris: List<Uri>) = withContext(Dispatchers.IO) {
        val existing = dao.itemsNow(playlistId)
        val start = existing.size
        val types = uris.associateWith { context.contentResolver.getType(it) }
        // animated GIFs move like videos; a still GIF is a photo
        val gifMs = types.filterValues { it == "image/gif" }.keys.associateWith { gifDurationMs(it) }
        val mixed = existing.any { it.kind.moves } || types.values.any { it?.startsWith("video/") == true } ||
            gifMs.values.any { it > 0 }
        val items = uris.mapIndexedNotNull { i, uri ->
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val isVideo = types[uri]?.startsWith("video/") == true
            val gif = gifMs[uri] ?: 0
            if (isVideo) {
                val duration = videoDurationMs(uri) ?: return@mapIndexedNotNull null
                ItemEntity(
                    playlistId = playlistId, position = start + i, uri = uri.toString(), kind = MediaKind.VIDEO,
                    endMs = minOf(duration, ItemEntity.DEFAULT_VIDEO_MS), durationMs = duration,
                )
            } else if (gif > 0) {
                ItemEntity(
                    playlistId = playlistId, position = start + i, uri = uri.toString(), kind = MediaKind.GIF,
                    endMs = minOf(gif, ItemEntity.DEFAULT_VIDEO_MS), durationMs = gif,
                )
            } else {
                ItemEntity(
                    playlistId = playlistId, position = start + i, uri = uri.toString(), kind = MediaKind.PHOTO,
                    seconds = if (mixed) ItemEntity.MIXED_PHOTO_SECONDS else ItemEntity.DEFAULT_PHOTO_SECONDS,
                )
            }
        }
        dao.insertItems(items)
        items.size
    }

    /** Length of an animated GIF, 0 for a still or unreadable one. */
    private fun gifDurationMs(uri: Uri): Long = runCatching {
        val bytes = readGif(context, uri) ?: return 0
        val gif = GifFrames.open(bytes) ?: return 0
        gif.durationMs.toLong().also { gif.release() }
    }.getOrDefault(0)

    suspend fun updateItem(item: ItemEntity) = dao.updateItems(listOf(item))

    /** Makes every photo of a playlist show at most [seconds] long; returns how many changed. */
    suspend fun shortenPhotos(playlistId: Long, seconds: Int): Int {
        val changed = dao.itemsNow(playlistId).filter { it.kind == MediaKind.PHOTO && it.seconds > seconds }.map { it.copy(seconds = seconds) }
        dao.updateItems(changed)
        return changed.size
    }

    suspend fun reorder(items: List<ItemEntity>) = dao.reorder(items)

    /**
     * Removes items from their playlists; the photos and videos themselves stay in the gallery. They can
     * be brought back with [restore] until [forget].
     */
    suspend fun removeItems(items: List<ItemEntity>): Removed {
        items.forEach { dao.deleteItem(it.id) }
        items.map { it.playlistId }.distinct().forEach { dao.reorder(dao.itemsNow(it)) }
        return Removed(emptyList(), items, emptyMap())
    }

    private suspend fun releaseIfUnused(uri: String) {
        if (dao.usesOf(uri) > 0) return
        runCatching { context.contentResolver.releasePersistableUriPermission(uri.toUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    private fun videoDurationMs(uri: Uri): Long? = runCatching {
        MediaMetadataRetriever().use { r ->
            r.setDataSource(context, uri)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        }
    }.getOrNull()?.takeIf { it > 0 }
}

/** Reads a GIF file whole; null when it is too large or cannot be read. */
fun readGif(context: Context, uri: Uri): ByteArray? = runCatching {
    context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { file ->
        val size = file.length
        if (size > GifFrames.MAX_BYTES) return@use null
        file.createInputStream().use { input ->
            if (size > 0) {
                // straight into an array of the right size: one that grows needs four times the memory
                val bytes = ByteArray(size.toInt())
                val read = input.readNBytes(bytes, 0, bytes.size)
                if (read == bytes.size) bytes else bytes.copyOf(read)
            } else {
                input.readNBytes(GifFrames.MAX_BYTES + 1).takeIf { it.size <= GifFrames.MAX_BYTES }
            }
        }
    }
}.getOrNull()

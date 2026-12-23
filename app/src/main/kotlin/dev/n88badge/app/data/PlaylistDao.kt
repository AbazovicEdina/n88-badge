package dev.n88badge.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import dev.n88badge.media.Motion
import kotlinx.coroutines.flow.Flow

@Dao
abstract class PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    abstract fun playlists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM items ORDER BY playlistId, position")
    abstract fun allItems(): Flow<List<ItemEntity>>

    @Query("SELECT * FROM playlists WHERE id = :id")
    abstract fun playlist(id: Long): Flow<PlaylistEntity?>

    @Query("SELECT * FROM playlists WHERE id = :id")
    abstract suspend fun playlistNow(id: Long): PlaylistEntity?

    @Query("SELECT * FROM items WHERE playlistId = :playlistId ORDER BY position")
    abstract fun items(playlistId: Long): Flow<List<ItemEntity>>

    @Query("SELECT * FROM items WHERE playlistId = :playlistId ORDER BY position")
    abstract suspend fun itemsNow(playlistId: Long): List<ItemEntity>

    @Query("SELECT * FROM items WHERE id = :id")
    abstract fun item(id: Long): Flow<ItemEntity?>

    /** How often a photo or video is used, now or in what was sent to the badge. */
    @Query("SELECT (SELECT COUNT(*) FROM items WHERE uri = :uri) + (SELECT COUNT(*) FROM sent_items WHERE uri = :uri)")
    abstract suspend fun usesOf(uri: String): Int

    @Insert
    abstract suspend fun insert(playlist: PlaylistEntity): Long

    @Insert
    abstract suspend fun insertItems(items: List<ItemEntity>)

    @Update
    abstract suspend fun update(playlist: PlaylistEntity)

    @Update
    abstract suspend fun updateItems(items: List<ItemEntity>)

    @Query("DELETE FROM items WHERE id = :id")
    abstract suspend fun deleteItem(id: Long)

    @Query("UPDATE playlists SET badgeFileName = NULL, uploadedAt = NULL, clipBytes = NULL, clipFingerprint = NULL, sentMotion = NULL, keepClipFor = NULL WHERE badgeFileName IS NOT NULL AND badgeFileName NOT IN (:names)")
    protected abstract suspend fun clearMarks(names: List<String>)

    @Query("DELETE FROM sent_items WHERE playlistId IN (SELECT id FROM playlists WHERE badgeFileName IS NULL)")
    protected abstract suspend fun deleteSentOfUnmarked()

    /** Clears the "on the badge" mark of playlists whose clip is no longer in [names]. */
    @Transaction
    open suspend fun forgetMissing(names: List<String>) {
        clearMarks(names)
        deleteSentOfUnmarked()
    }

    @Query("SELECT * FROM sent_items WHERE playlistId = :playlistId ORDER BY position")
    abstract suspend fun sentItemsNow(playlistId: Long): List<SentItem>

    @Query("SELECT * FROM sent_items")
    abstract suspend fun allSentItemsNow(): List<SentItem>

    @Insert
    abstract suspend fun insertSentItems(items: List<SentItem>)

    @Query("DELETE FROM sent_items WHERE playlistId = :playlistId")
    protected abstract suspend fun deleteSentItems(playlistId: Long)

    @Query("UPDATE playlists SET sentMotion = :motion WHERE id = :id")
    protected abstract suspend fun setSentMotion(id: Long, motion: Motion)

    /** Keeps what the clip on the badge was made from. */
    @Transaction
    open suspend fun saveSent(playlistId: Long, motion: Motion, items: List<ItemEntity>) {
        if (playlistNow(playlistId) == null) return
        deleteSentItems(playlistId)
        insertSentItems(items.mapIndexed { i, item -> SentItem(item.copy(position = i)) })
        setSentMotion(playlistId, motion)
    }

    /** A clip made from [items] is on the badge now; [mark] writes its name and size into the playlist. */
    @Transaction
    open suspend fun markSent(playlistId: Long, motion: Motion, items: List<ItemEntity>, mark: (PlaylistEntity) -> PlaylistEntity) {
        update(mark(playlistNow(playlistId) ?: return))
        saveSent(playlistId, motion, items)
    }

    @Query("UPDATE playlists SET keepClipFor = :fingerprint WHERE id = :id")
    abstract suspend fun setKeepClip(id: Long, fingerprint: String?)

    @Query("UPDATE playlists SET motion = :motion WHERE id = :id")
    protected abstract suspend fun setMotion(id: Long, motion: Motion)

    @Query("DELETE FROM items WHERE playlistId = :playlistId")
    protected abstract suspend fun deleteItems(playlistId: Long)

    /** Puts [items] and [motion] in the place of what the playlist has now. */
    @Transaction
    open suspend fun replaceContent(playlistId: Long, motion: Motion, items: List<ItemEntity>) {
        if (playlistNow(playlistId) == null) return
        setMotion(playlistId, motion)
        deleteItems(playlistId)
        insertItems(items)
    }

    @Query("DELETE FROM playlists WHERE id = :id")
    abstract suspend fun deletePlaylist(id: Long)

    @Query("SELECT * FROM frame_sizes")
    abstract fun frameSizes(): Flow<List<FrameSize>>

    @Query("SELECT frameKey FROM frame_sizes")
    abstract suspend fun frameKeysNow(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun saveFrameSize(size: FrameSize)

    @Query("DELETE FROM frame_sizes WHERE frameKey = :frameKey")
    abstract suspend fun deleteFrameSize(frameKey: String)

    @Query("SELECT * FROM folders ORDER BY name COLLATE NOCASE")
    abstract fun folders(): Flow<List<FolderEntity>>

    @Insert
    abstract suspend fun insertFolder(folder: FolderEntity): Long

    @Query("SELECT * FROM folders WHERE name = :name ORDER BY createdAt LIMIT 1")
    abstract suspend fun folderNamed(name: String): FolderEntity?

    /** Playlists of one gift; [prefix] is the gift's id followed by "/%". */
    @Query("SELECT * FROM playlists WHERE giftKey LIKE :prefix ORDER BY id")
    abstract suspend fun giftPlaylists(prefix: String): List<PlaylistEntity>

    @Query("SELECT COUNT(*) FROM playlists WHERE giftKey IS NOT NULL")
    abstract suspend fun giftCount(): Int

    @Query("SELECT id FROM playlists")
    abstract suspend fun idsNow(): List<Long>

    @Update
    abstract suspend fun updateFolder(folder: FolderEntity)

    @Query("UPDATE playlists SET folderId = :folderId WHERE id = :playlistId")
    abstract suspend fun setFolder(playlistId: Long, folderId: Long?)

    @Query("UPDATE playlists SET folderId = NULL WHERE folderId = :id")
    protected abstract suspend fun emptyFolder(id: Long)

    @Query("DELETE FROM folders WHERE id = :id")
    protected abstract suspend fun deleteFolderRow(id: Long)

    /** Deletes a folder; its playlists stay and are then in no folder. */
    @Transaction
    open suspend fun deleteFolder(id: Long) {
        emptyFolder(id)
        deleteFolderRow(id)
    }

    /** Writes the given order as positions 0, 1, 2 and so on. */
    @Transaction
    open suspend fun reorder(items: List<ItemEntity>) {
        updateItems(items.mapIndexed { i, item -> item.copy(position = i) })
    }
}

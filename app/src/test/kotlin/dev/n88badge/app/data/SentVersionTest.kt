package dev.n88badge.app.data

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.n88badge.media.Motion
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What the app remembers about the clip on the badge, and going back to it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SentVersionTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
    private val dao = database.playlists()
    private val repo = PlaylistRepository(context, dao)

    @After
    fun close() = database.close()

    private suspend fun now(id: Long) = repo.playlist(id).first()!!

    /** Two videos and a photo, sent as "v_1.avi". */
    private suspend fun sent(): Long {
        val id = repo.create("Herbst")
        dao.insertItems(
            listOf(
                ItemEntity(playlistId = id, position = 0, uri = "content://a", kind = MediaKind.VIDEO, startMs = 500, endMs = 6_500, durationMs = 9_000, zoom = 0.6f, fill = 1),
                ItemEntity(playlistId = id, position = 1, uri = "content://b", kind = MediaKind.PHOTO, seconds = 3, cropX = 0.2f),
                ItemEntity(playlistId = id, position = 2, uri = "content://c", kind = MediaKind.VIDEO, endMs = 5_000, durationMs = 5_000),
            ),
        )
        repo.markUploaded(now(id), "v_1.avi", 900_000)
        return id
    }

    /** Another order, part, framing and motion; the photo is gone and a new one is there. */
    private suspend fun change(id: Long) {
        val (a, b, c) = now(id).items
        repo.removeItems(listOf(b))
        repo.reorder(listOf(c, a))
        repo.updateItem(now(id).items.first { it.id == a.id }.copy(endMs = 7_500, zoom = 1.4f))
        dao.insertItems(listOf(ItemEntity(playlistId = id, position = 2, uri = "content://new", kind = MediaKind.PHOTO)))
        repo.setMotion(now(id).entity, Motion.FAST)
    }

    @Test
    fun `discarding brings back what is on the badge, and undo what was there before`() = runBlocking {
        val id = sent()
        val original = now(id)
        assertFalse(original.canDiscard)
        change(id)
        repo.rename(now(id).entity, "Winter")
        repo.setColor(now(id).entity, 2)
        val changed = now(id)
        assertEquals(OnBadge.CHANGED, changed.onBadge)
        assertTrue(changed.canDiscard)

        val before = repo.discardChanges(id)
        assertNotNull(before)
        val back = now(id)
        assertEquals(OnBadge.CURRENT, back.onBadge)
        assertEquals(original.items.map { it.copy(id = 0) }, back.items.map { it.copy(id = 0) })
        assertEquals(Motion.NORMAL, back.entity.motion)
        // these are not on the badge, so they stay as they are now
        assertEquals("Winter", back.name)
        assertEquals(2, back.entity.color)
        assertFalse(back.canDiscard)

        repo.undoDiscard(before!!)
        assertEquals(changed.entity, now(id).entity)
        assertEquals(changed.items, now(id).items)
        assertTrue(now(id).canDiscard)
    }

    @Test
    fun `an emptied playlist can be brought back too, and its clip stays until it is unchecked`() = runBlocking {
        val id = sent()
        repo.removeItems(now(id).items)
        assertTrue(now(id).keepsClip)
        assertTrue(now(id).canDiscard)
        repo.discardChanges(id)
        assertEquals(3, now(id).items.size)
        assertEquals(OnBadge.CURRENT, now(id).onBadge)
    }

    @Test
    fun `keeping the older clip holds until the playlist changes again or is sent`() = runBlocking {
        val id = sent()
        change(id)
        assertFalse(now(id).keepsClip)
        repo.keepClip(now(id), true)
        assertTrue(now(id).keepsClip)
        repo.rename(now(id).entity, "Winter")
        assertTrue("a new name does not change the clip", now(id).keepsClip)

        repo.setMotion(now(id).entity, Motion.CALM)
        assertFalse(now(id).keepsClip)
        repo.keepClip(now(id), true)
        repo.keepClip(now(id), false)
        assertFalse(now(id).keepsClip)

        repo.keepClip(now(id), true)
        repo.markUploaded(now(id), "v_2.avi", 800_000)
        assertEquals(OnBadge.CURRENT, now(id).onBadge)
        assertNull(now(id).entity.keepClipFor)
    }

    @Test
    fun `changes made while it is sent count against what was sent`() = runBlocking {
        val id = sent()
        val sending = now(id)
        change(id)
        repo.markUploaded(sending, "v_2.avi", 900_000)
        assertEquals(OnBadge.CHANGED, now(id).onBadge)
        repo.discardChanges(id)
        assertEquals(sending.fingerprint, now(id).fingerprint)
    }

    @Test
    fun `photos only the sent version uses stay readable, until the clip is gone`() = runBlocking {
        val id = sent()
        change(id)
        assertEquals(1, dao.usesOf("content://b"))
        repo.forgetMissing(setOf("other.avi"))
        assertEquals(OnBadge.NO, now(id).onBadge)
        assertFalse(now(id).canDiscard)
        assertNull(now(id).entity.sentMotion)
        assertEquals(0, dao.usesOf("content://b"))
        assertNull(repo.discardChanges(id))
        assertEquals("nothing is lost without a version to go back to", 3, now(id).items.size)
    }

    @Test
    fun `deleting and bringing back a playlist keeps the sent version, a copy has none`() = runBlocking {
        val id = sent()
        change(id)
        val copy = repo.duplicate(now(id), "Kopie")
        assertEquals(OnBadge.NO, now(copy).onBadge)
        assertTrue(dao.sentItemsNow(copy).isEmpty())
        assertNull(now(copy).entity.sentMotion)

        val removed = repo.delete(now(id))
        assertTrue(dao.sentItemsNow(id).isEmpty())
        repo.restore(removed)
        assertTrue(now(id).canDiscard)
        repo.discardChanges(id)
        assertEquals(OnBadge.CURRENT, now(id).onBadge)
    }

    @Test
    fun `clips sent by an older version are completed as long as the playlist did not change`() = runBlocking {
        val same = repo.create("Gleich")
        val other = repo.create("Anders")
        for (id in listOf(same, other)) {
            dao.insertItems(listOf(ItemEntity(playlistId = id, position = 0, uri = "content://$id", kind = MediaKind.PHOTO)))
            dao.update(now(id).entity.copy(badgeFileName = "v_$id.avi", clipFingerprint = now(id).fingerprint))
        }
        repo.setMotion(now(other).entity, Motion.CALM)
        repo.completeSent()
        repo.setMotion(now(same).entity, Motion.CALM)
        assertTrue(now(same).canDiscard)
        assertFalse(now(other).canDiscard)
    }
}

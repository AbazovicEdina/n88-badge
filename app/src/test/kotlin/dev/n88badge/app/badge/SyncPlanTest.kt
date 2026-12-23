package dev.n88badge.app.badge

import dev.n88badge.app.data.FrameSize
import dev.n88badge.app.data.ItemEntity
import dev.n88badge.app.data.MediaKind
import dev.n88badge.app.data.Playlist
import dev.n88badge.app.data.PlaylistEntity
import dev.n88badge.media.ClipEstimate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncPlanTest {
    private fun playlist(id: Long, file: String? = null, bytes: Long? = null, current: Boolean = true, items: Int = 2): Playlist {
        val list = (0 until items).map { ItemEntity(id = id * 10 + it, playlistId = id, position = it, uri = "content://$id/$it", kind = MediaKind.PHOTO) }
        val entity = PlaylistEntity(id = id, name = "P$id", createdAt = 0, badgeFileName = file, clipBytes = bytes)
        val fingerprint = if (current) Playlist(entity, list).fingerprint else "older"
        return Playlist(entity.copy(clipFingerprint = file?.let { fingerprint }), list)
    }

    private val current = playlist(1, "a.avi", 400_000)
    private val changed = playlist(2, "b.avi", 900_000, current = false)
    private val fresh = playlist(3)
    private val empty = playlist(4, items = 0)
    private val all = listOf(current, changed, fresh, empty)
    private val files = listOf("a.avi", "b.avi", "z.avi")

    @Test
    fun `what is on the badge starts checked and only the changed one goes again`() {
        val wanted = SyncPlan.onBadgeNow(all)
        assertEquals(setOf(1L, 2L), wanted)
        val plan = SyncPlan.of(all, wanted, files, keep = setOf("z.avi"))
        assertEquals(listOf(2L), plan.send.map { it.id })
        assertTrue(plan.remove.isEmpty())
        assertEquals(0, plan.added)
        assertEquals(1, plan.updated)
        // the changed playlist gives back the space of its older clip
        assertEquals(900_000L, plan.freedBytes)
        assertFalse(plan.freesUnknown)
    }

    @Test
    fun `a changed playlist whose older clip stays is neither sent nor deleted, unless unchecked`() {
        val keeps = Playlist(changed.entity.copy(keepClipFor = changed.fingerprint), changed.items)
        val emptied = playlist(5, "e.avi", 100_000, current = false, items = 0)
        val list = listOf(keeps, emptied)
        val names = listOf("b.avi", "e.avi")
        val plan = SyncPlan.of(list, SyncPlan.onBadgeNow(list), names, keep = emptySet())
        assertTrue(plan.isEmpty)
        assertEquals(900_000L + 100_000, plan.keptBytes)
        assertEquals(0L, plan.freedBytes)
        assertEquals(names, SyncPlan.of(list, emptySet(), names, keep = emptySet()).remove)
        // kept for an earlier change, but changed again since
        val again = Playlist(changed.entity.copy(keepClipFor = "earlier"), changed.items)
        assertEquals(1, SyncPlan.of(listOf(again), setOf(2L), names, keep = setOf("e.avi")).updated)
    }

    @Test
    fun `unchecking takes clips off, checking puts new ones on`() {
        val plan = SyncPlan.of(all, wanted = setOf(2L, 3L), files, keep = emptySet())
        assertEquals(listOf(2L, 3L), plan.send.map { it.id })
        assertEquals(listOf("a.avi", "z.avi"), plan.remove)
        assertEquals(1, plan.added)
        assertEquals(1, plan.removedOthers)
        assertTrue(plan.freesUnknown)
        assertEquals(400_000L + 900_000L, plan.freedBytes)
    }

    @Test
    fun `nothing changed means nothing to do, and empty playlists are never sent`() {
        val wanted = SyncPlan.onBadgeNow(all) + empty.id
        val plan = SyncPlan.of(listOf(current, empty), wanted, listOf("a.avi"), keep = emptySet())
        assertTrue(plan.isEmpty)
    }

    @Test
    fun `free space after counts what goes and what comes`() {
        val plan = SyncPlan.of(all, wanted = setOf(3L), files, keep = setOf("z.avi"))
        val expected = 1_000L * 1024 + 400_000 + 900_000 - fresh.estimatedBytes - BadgeManager.RESERVE_KIB * 1024
        assertEquals(expected, plan.freeAfter(1_000))
    }

    @Test
    fun `measured frame sizes decide how much room a playlist needs`() {
        val video = ItemEntity(id = 9, playlistId = 9, position = 0, uri = "content://9", kind = MediaKind.VIDEO, endMs = 4_000, durationMs = 9_000)
        val entity = PlaylistEntity(id = 9, name = "P9", createdAt = 0)
        val size = FrameSize(video.frameKey, still = 30_000, calm = 29_000, normal = 26_000, fast = 18_000)
        val known = Playlist(entity, listOf(video), mapOf(size.frameKey to size))
        assertEquals(48 * 26_024L, known.bytesOf(video))
        assertEquals(known.bytesOf(video) + ClipEstimate.HEADER_BYTES, known.estimatedBytes)
        assertTrue(known.estimatedBytes > Playlist(entity, listOf(video)).estimatedBytes)
        // another part is another picture: the size of the old one no longer counts
        assertFalse(video.copy(startMs = 1_000).frameKey in known.sizes)
    }

    @Test
    fun `room is checked for all clips together, before the first one is sent`() {
        // the run that failed: 12540 KiB free, the first three clips fit, the fourth did not
        val clips = listOf(47_064L, 3_379_834L, 6_531_988L, 3_607_042L)
        assertTrue(BadgeManager.missingKib(12_540, clips.dropLast(1), 0) < 0)
        assertEquals(909, BadgeManager.missingKib(12_540, clips, 0))
        // an older clip that gets replaced makes room as well
        assertTrue(BadgeManager.missingKib(12_540, clips, 1_024 * 1_024) < 0)
    }

    @Test
    fun `the bar is empty with nothing checked, full when nothing is left, and counts what stays and what comes`() {
        val nothing = SyncPlan.of(all, wanted = emptySet(), files, keep = setOf("z.avi"))
        assertEquals(0f, nothing.share(1_000))
        val stays = SyncPlan.of(listOf(current), wanted = setOf(1L), listOf("a.avi"), keep = emptySet())
        assertEquals(400_000L, stays.keptBytes)
        assertEquals(0.5f, stays.share(400_000L / 1024 + BadgeManager.RESERVE_KIB), 0.01f)
        val tooMuch = SyncPlan.of(listOf(fresh), wanted = setOf(3L), emptyList(), keep = emptySet())
        assertEquals(1f, tooMuch.share(1))
    }

    @Test
    fun `a gift has no photos but its own clip, and goes on the badge`() {
        val gift = Playlist(PlaylistEntity(id = 9, name = "Überraschung 1", createdAt = 0, giftKey = "g/0", wrapped = true, giftBytes = 700_000), emptyList())
        assertTrue(gift.hasContent)
        assertEquals(700_000L, gift.estimatedBytes)
        val plan = SyncPlan.of(all + gift, setOf(9L), files, keep = setOf("z.avi"))
        assertEquals(listOf(9L), plan.send.map { it.id })
        // an empty playlist still has nothing to send
        assertTrue(SyncPlan.of(all, setOf(4L), files, keep = emptySet()).send.isEmpty())
    }
}

package dev.n88badge.app.data

import dev.n88badge.media.Motion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class PlaylistFingerprintTest {
    private val entity = PlaylistEntity(id = 1, name = "Sommer", createdAt = 0)
    private val photo = ItemEntity(id = 1, playlistId = 1, position = 0, uri = "content://a", kind = MediaKind.PHOTO)
    private val video = ItemEntity(id = 2, playlistId = 1, position = 1, uri = "content://b", kind = MediaKind.VIDEO, endMs = 5_000, durationMs = 9_000)
    private val playlist = Playlist(entity, listOf(photo, video))

    @Test
    fun `name, colour and cover do not change the clip`() {
        val other = Playlist(entity.copy(name = "Herbst", color = 2, coverAt = 5), playlist.items)
        assertEquals(playlist.fingerprint, other.fingerprint)
    }

    @Test
    fun `framing, timing, order and motion do`() {
        val base = playlist.fingerprint
        assertNotEquals(base, Playlist(entity, listOf(photo.copy(zoom = 1.5f), video)).fingerprint)
        assertNotEquals(base, Playlist(entity, listOf(photo.copy(seconds = 3), video)).fingerprint)
        assertNotEquals(base, Playlist(entity, listOf(photo, video.copy(startMs = 1_000))).fingerprint)
        assertNotEquals(base, Playlist(entity, listOf(video, photo)).fingerprint)
        assertNotEquals(base, Playlist(entity.copy(motion = Motion.FAST), playlist.items).fingerprint)
        assertNotEquals(base, Playlist(entity, listOf(photo)).fingerprint)
    }

    @Test
    fun `status against the badge`() {
        assertEquals(OnBadge.NO, playlist.onBadge)
        val sent = Playlist(entity.copy(badgeFileName = "v_1.avi", clipFingerprint = playlist.fingerprint), playlist.items)
        assertEquals(OnBadge.CURRENT, sent.onBadge)
        assertEquals(OnBadge.CHANGED, Playlist(sent.entity, listOf(photo)).onBadge)
        // clips sent before the app kept fingerprints count as changed, so they are offered again
        assertEquals(OnBadge.CHANGED, Playlist(entity.copy(badgeFileName = "v_1.avi"), playlist.items).onBadge)
    }
}

package dev.n88badge.app.gift

import android.app.Application
import dev.n88badge.media.AviMjpegReader
import dev.n88badge.media.AviMjpegWriter
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A gift comes out as it went in, and anything else is turned away before it can reach the badge. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class GiftFileTest {
    @get:Rule
    val tmp = TemporaryFolder()

    // test patterns in the badge's clip layout, kept with the media module's tests
    private val slow = File("../core/media/src/test/resources/ref_1per5s.avi")
    private val fast = File("../core/media/src/test/resources/ref_24fps.avi")
    private val id = "0b6f3c1e-8f7a-4d2b-9c1e-5a4b3c2d1e0f"

    private fun gift(parts: List<GiftPart>, from: String = "Mina", note: String = "Frohe Weihnachten!\nBis bald"): ByteArray =
        ByteArrayOutputStream().also { GiftFile.write(it, id, from, note, parts) }.toByteArray()

    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArray = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { z -> entries.forEach { (name, bytes) -> z.putNextEntry(ZipEntry(name)); z.write(bytes); z.closeEntry() } }
    }.toByteArray()

    private fun card(vararg playlists: JSONObject, format: Int = 1) = JSONObject().put("app", "n88badge").put("format", format).put("id", id)
        .put("playlists", org.json.JSONArray().apply { playlists.forEach { put(it) } }).toString().toByteArray()

    private fun entry(clip: String = "clip1.avi") = JSONObject().put("name", "A").put("clip", clip).put("ms", 1000)

    private fun read(bytes: ByteArray) = GiftFile.read(ByteArrayInputStream(bytes), tmp.newFolder())

    @Test
    fun `a packed gift opens with its card, names and clips`() {
        val cover = tmp.newFile("cover.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val bytes = gift(listOf(GiftPart("Sommer am See", slow, 15_000, cover), GiftPart("Geburtstag", fast, 2_000)))

        val card = GiftFile.readManifest(ByteArrayInputStream(bytes))
        assertEquals(id, card.id)
        assertEquals("Mina", card.from)
        assertEquals("Frohe Weihnachten!\nBis bald", card.note)
        assertEquals(listOf("Sommer am See", "Geburtstag"), card.playlists.map { it.name })

        val (again, files) = read(bytes)
        assertEquals(2, again.playlists.size)
        assertArrayEquals(slow.readBytes(), files.getValue(again.playlists[0].clip).readBytes())
        assertArrayEquals(fast.readBytes(), files.getValue(again.playlists[1].clip).readBytes())
        assertArrayEquals(byteArrayOf(1, 2, 3), files.getValue(again.playlists[0].cover!!).readBytes())
        assertNull(again.playlists[1].cover)
    }

    @Test
    fun `a received clip is rebuilt frame by frame and plays as before`() {
        for ((source, rate, scale) in listOf(Triple(slow, 1, 5), Triple(fast, 24, 1))) {
            val clip = GiftFile.rebuild(source, tmp.newFile())
            val before = AviMjpegReader(source)
            val after = AviMjpegReader(clip.file)
            assertEquals(rate, after.rate)
            assertEquals(scale, after.scale)
            assertEquals(before.frameCount, after.frameCount)
            assertEquals(before.lengthMs, clip.ms)
            assertEquals(clip.file.length(), clip.bytes)
            assertTrue(String(clip.file.readBytes(), 0, 12, Charsets.US_ASCII).startsWith("RIFF"))
        }
    }

    @Test
    fun `clips the badge may not play are turned away`() {
        val frames = AviMjpegWriter.readFrames(slow.readBytes())
        // a progressive frame among good ones
        val bad = frames[0].copyOf().also { f -> f[(0 until f.size - 1).first { f[it] == 0xFF.toByte() && f[it + 1] == 0xC0.toByte() } + 1] = 0xC2.toByte() }
        val mixed = tmp.newFile()
        AviMjpegWriter(mixed, rate = 1, scale = 5).use { w -> w.addFrame(frames[0]); w.addFrame(bad); w.finish() }
        assertThrows(GiftException::class.java) { GiftFile.rebuild(mixed, tmp.newFile()) }

        // not a clip at all, and a clip whose index points outside the file
        val junk = tmp.newFile().apply { writeBytes(ByteArray(10_000) { (it * 7).toByte() }) }
        assertThrows(GiftException::class.java) { GiftFile.rebuild(junk, tmp.newFile()) }
        val cut = tmp.newFile().apply { writeBytes(slow.readBytes().copyOf(slow.length().toInt() - 40)) }
        assertThrows(GiftException::class.java) { GiftFile.rebuild(cut, tmp.newFile()) }

        // a frame rate the app never writes
        val odd = tmp.newFile()
        AviMjpegWriter(odd, rate = 1000, scale = 1).use { w -> w.addFrame(frames[0]); w.finish() }
        assertThrows(GiftException::class.java) { GiftFile.rebuild(odd, tmp.newFile()) }
    }

    @Test
    fun `other files are not taken for a gift`() {
        val clip = slow.readBytes()
        // an ordinary ZIP, a card that is not first, an entry that is not on the card, one that wants to be a path
        assertThrows(GiftException::class.java) { read(zip("photo.jpg" to byteArrayOf(1))) }
        assertThrows(GiftException::class.java) { read(zip("clip1.avi" to clip, "gift.json" to card(entry()))) }
        assertThrows(GiftException::class.java) { read(zip("gift.json" to card(entry()), "clip1.avi" to clip, "extra.bin" to byteArrayOf(1))) }
        assertThrows(GiftException::class.java) { read(zip("gift.json" to card(entry("../../files/n88.db")), "../../files/n88.db" to clip)) }
        // a missing clip, a card that is not JSON, an empty file
        assertThrows(GiftException::class.java) { read(zip("gift.json" to card(entry()))) }
        assertThrows(GiftException::class.java) { read(zip("gift.json" to "{".toByteArray())) }
        assertThrows(GiftException::class.java) { read(ByteArray(0)) }
        // a cover far too large for a cover
        val cover = entry().put("cover", "cover1.jpg")
        assertThrows(GiftException::class.java) { read(zip("gift.json" to card(cover), "clip1.avi" to clip, "cover1.jpg" to ByteArray((GiftFile.MAX_COVER + 1).toInt()))) }
    }

    @Test
    fun `a gift from a newer app says so`() {
        val e = assertThrows(GiftException::class.java) { read(zip("gift.json" to card(entry(), format = 2), "clip1.avi" to slow.readBytes())) }
        assertTrue(e.newer)
        val other = assertThrows(GiftException::class.java) { read(zip("gift.json" to card(entry(), format = 0))) }
        assertFalse(other.newer)
    }

    @Test
    fun `words from someone else are cleaned and kept short`() {
        assertEquals("Mina", GiftFile.clean("  Mi\u0000na\u202E \n", GiftFile.MAX_FROM))
        assertEquals("Hi ♡ 👩‍❤️‍👨", GiftFile.clean("Hi ♡ 👩‍❤️‍👨", GiftFile.MAX_NOTE, lines = true))
        assertEquals("a\nb", GiftFile.clean("a\nb\u0007", 10, lines = true))
        assertEquals("ab", GiftFile.clean("a\nb", 10))
        assertEquals(GiftFile.MAX_NAME, GiftFile.clean("x".repeat(500), GiftFile.MAX_NAME).length)
    }
}

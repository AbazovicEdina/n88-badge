package dev.n88badge.media

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * The reference clips are synthetic test patterns written by the FFmpeg AVI muxer, which produces the
 * layout the badge accepts. Rebuilding them from their own frames must give identical files.
 */
class MediaTest {
    private fun resource(name: String) = javaClass.getResource("/$name")!!.readBytes()
    private fun firstFrame() = AviMjpegWriter.readFrames(resource("ref_1per5s.avi"))[0]

    private fun rebuild(name: String, rate: Int, scale: Int) {
        val original = resource(name)
        val frames = AviMjpegWriter.readFrames(original)
        val out = File.createTempFile("rebuild", ".avi").apply { deleteOnExit() }
        val writer = AviMjpegWriter(out, rate = rate, scale = scale, software = "Lavf63.16.100")
        frames.forEach(writer::addFrame)
        val size = writer.finish()
        assertEquals(original.size.toLong(), size)
        assertArrayEquals("$name rebuilt byte for byte", original, out.readBytes())
    }

    @Test fun rebuildsClipAt24Fps() = rebuild("ref_24fps.avi", rate = 24, scale = 1)
    @Test fun rebuildsClipAtOneFrameEvery5Seconds() = rebuild("ref_1per5s.avi", rate = 1, scale = 5)

    @Test fun oddFrameSizesArePaddedAndIndexed() {
        val frame = firstFrame()
        val odd = frame + byteArrayOf(0)  // trailing byte after EOI only changes the length
        val out = File.createTempFile("odd", ".avi").apply { deleteOnExit() }
        AviMjpegWriter(out, rate = 1, scale = 10).apply { addFrame(odd); addFrame(frame); finish() }
        val frames = AviMjpegWriter.readFrames(out.readBytes())
        assertEquals(2, frames.size)
        assertArrayEquals(odd, frames[0])
        assertArrayEquals(frame, frames[1])
        assertEquals(0, out.length() % 2)
    }

    @Test fun readerGivesBackEveryFrameAndItsTime() {
        val frame = firstFrame()
        val odd = frame + byteArrayOf(0)
        val out = File.createTempFile("read", ".avi").apply { deleteOnExit() }
        AviMjpegWriter(out, rate = 12, scale = 1).apply { addFrame(odd); repeat(23) { addFrame(frame) }; finish() }
        val clip = AviMjpegReader(out)
        assertEquals(24, clip.frameCount)
        assertEquals(2_000, clip.lengthMs)
        assertArrayEquals(odd, clip.frame(0))
        assertArrayEquals(frame, clip.frame(1))
        assertArrayEquals(frame, clip.frame(23))
        assertEquals(listOf(0, 0, 1, 12, 23, 23), listOf(0L, 83, 84, 1_000, 1_999, 9_000).map(clip::frameAt))
    }

    @Test fun readerKnowsSlowPhotoClips() {
        val clip = AviMjpegReader(File(javaClass.getResource("/ref_1per5s.avi")!!.toURI()))
        assertEquals(clip.frameCount * 5_000L, clip.lengthMs)
        assertEquals(1, clip.frameAt(5_000))
        assertArrayEquals(AviMjpegWriter.readFrames(resource("ref_1per5s.avi"))[1], clip.frame(1))
    }

    @Test fun referenceFramesPassTheCheck() {
        for (name in listOf("ref_24fps.avi", "ref_1per5s.avi")) {
            AviMjpegWriter.readFrames(resource(name)).forEachIndexed { i, f -> assertNull("$name frame $i", JpegCheck.badgeProblem(f)) }
        }
    }

    @Test fun rejectsFullChromaResolution() {
        val f = firstFrame().copyOf()
        val sof = position(f, 0xC0)
        f[sof + 4 + 7] = 0x11  // luma sampling 2x2 -> 1x1 makes the frame 4:4:4
        val problem = JpegCheck.badgeProblem(f)
        assertNotNull(problem)
        assertTrue(problem!!, problem.contains("4:2:0"))
    }

    @Test fun rejectsProgressiveAndWrongSize() {
        val base = firstFrame()
        val progressive = base.copyOf().also { it[position(it, 0xC0) + 1] = 0xC2.toByte() }
        assertTrue(JpegCheck.badgeProblem(progressive)!!.contains("baseline"))
        assertTrue(JpegCheck.badgeProblem(base, width = 360, height = 360)!!.contains("size"))
        assertNotNull(JpegCheck.badgeProblem(byteArrayOf(1, 2, 3, 4)))
    }

    @Test fun stripsMetadataButKeepsTheImage() {
        val base = firstFrame()
        val app1 = byteArrayOf(0xFF.toByte(), 0xE1.toByte(), 0, 6) + "Exif".toByteArray()
        val withExif = base.copyOfRange(0, 2) + app1 + base.copyOfRange(2, base.size)
        val clean = JpegCheck.stripMetadata(withExif)
        assertNull(JpegCheck.badgeProblem(clean))
        assertTrue(markers(clean).none { it in 0xE1..0xEF || it == 0xFE })
        assertArrayEquals(clean, JpegCheck.stripMetadata(clean))
        assertEquals(JpegCheck.inspect(base).copy(components = emptyList()), JpegCheck.inspect(clean).copy(components = emptyList()))
    }

    /**
     * Android's encoder writes one segment per table and the frame header before the Huffman tables
     * (seen on Android 16). The badge was only tested with the vendor order, so frames are normalised.
     */
    @Test fun normalizesAndroidFramesToTheVendorLayout() {
        val ffmpeg = firstFrame()
        assertEquals(listOf(0xE0, 0xFE, 0xDB, 0xC4, 0xC0, 0xDA), markers(ffmpeg))
        assertEquals(listOf(0xE0, 0xDB, 0xC4, 0xC0, 0xDA), markers(JpegCheck.normalizeLayout(ffmpeg)))
        assertPixelsEqual(ffmpeg, JpegCheck.normalizeLayout(ffmpeg))

        val android = androidLayout(ffmpeg)
        assertEquals(listOf(0xE0, 0xDB, 0xDB, 0xC0, 0xC4, 0xC4, 0xC4, 0xC4, 0xDA), markers(android))
        val normal = JpegCheck.normalizeLayout(android)
        assertEquals(listOf(0xE0, 0xDB, 0xC4, 0xC0, 0xDA), markers(normal))
        assertNull(JpegCheck.badgeProblem(normal))
        assertEquals(2, JpegCheck.inspect(normal).quantTables)
        assertPixelsEqual(android, normal)
        assertPixelsEqual(ffmpeg, normal)
    }

    // ------------------------------------------------------------------ helpers

    private class Segment(val marker: Int, val body: ByteArray)

    /** Segments between SOI and SOS (exclusive), plus the rest of the file from SOS on. */
    private fun split(f: ByteArray): Pair<List<Segment>, ByteArray> {
        val list = ArrayList<Segment>()
        var p = 2
        while (true) {
            val m = f[p + 1].toInt() and 0xFF
            if (m == 0xDA) return list to f.copyOfRange(p, f.size)
            val len = ((f[p + 2].toInt() and 0xFF) shl 8) or (f[p + 3].toInt() and 0xFF)
            list += Segment(m, f.copyOfRange(p + 4, p + 2 + len))
            p += 2 + len
        }
    }

    private fun ByteArrayOutputStream.segment(marker: Int, body: ByteArray) {
        write(0xFF); write(marker); write((body.size + 2) shr 8); write((body.size + 2) and 0xFF); write(body)
    }

    /** Rebuilds a frame in the Android layout: one table per segment, frame header before the Huffman tables. */
    private fun androidLayout(f: ByteArray): ByteArray {
        val (segments, scan) = split(f)
        val out = ByteArrayOutputStream().apply { write(0xFF); write(0xD8) }
        segments.filter { it.marker == 0xE0 }.forEach { out.segment(it.marker, it.body) }
        for (s in segments.filter { it.marker == 0xDB }) {
            var p = 0
            while (p < s.body.size) {
                val n = 1 + if ((s.body[p].toInt() shr 4) == 0) 64 else 128
                out.segment(0xDB, s.body.copyOfRange(p, p + n)); p += n
            }
        }
        segments.filter { it.marker == 0xC0 }.forEach { out.segment(it.marker, it.body) }
        for (s in segments.filter { it.marker == 0xC4 }) {
            var p = 0
            while (p < s.body.size) {
                val n = 17 + (1..16).sumOf { s.body[p + it].toInt() and 0xFF }
                out.segment(0xC4, s.body.copyOfRange(p, p + n)); p += n
            }
        }
        out.write(scan)
        return out.toByteArray()
    }

    private fun assertPixelsEqual(a: ByteArray, b: ByteArray) {
        val pa = decodeRgb(a)
        assertEquals(368 * 368, pa.size)
        assertArrayEquals(pa, decodeRgb(b))
    }

    /** Decodes with the JDK's ImageIO (present at test runtime, hidden from the Android compile classpath). */
    private fun decodeRgb(jpeg: ByteArray): IntArray {
        val img = Class.forName("javax.imageio.ImageIO").getMethod("read", java.io.InputStream::class.java).invoke(null, jpeg.inputStream())
        val c = img.javaClass
        val w = c.getMethod("getWidth").invoke(img) as Int
        val h = c.getMethod("getHeight").invoke(img) as Int
        val int = Int::class.javaPrimitiveType
        return c.getMethod("getRGB", int, int, int, int, IntArray::class.java, int, int).invoke(img, 0, 0, w, h, null, 0, w) as IntArray
    }

    private fun position(f: ByteArray, marker: Int): Int {
        var p = 2
        while ((f[p + 1].toInt() and 0xFF) != marker) p += 2 + (((f[p + 2].toInt() and 0xFF) shl 8) or (f[p + 3].toInt() and 0xFF))
        return p
    }

    private fun markers(f: ByteArray): List<Int> = split(f).first.map { it.marker } + 0xDA
}

package dev.n88badge.media

import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Writes an MJPEG AVI in exactly the layout the badge accepts (the one the vendor app produces with the
 * FFmpeg AVI muxer): `hdrl` with the OpenDML placeholders and `vprp`, `INFO/ISFT`, a `JUNK` pad so that
 * `movi` starts at byte 5742, one `00dc` chunk per frame and a legacy `idx1` index.
 *
 * The frame rate is the fraction [rate] / [scale] frames per second (for example 1/5 = one frame every
 * five seconds). Frames are streamed to the file; the header is written again with the final numbers
 * in [finish].
 */
class AviMjpegWriter(
    private val file: File,
    private val width: Int = 368,
    private val height: Int = 368,
    private val rate: Int,
    private val scale: Int,
    /** Up to 13 ASCII characters, stored NUL-terminated in a fixed 14-byte `ISFT` chunk. */
    private val software: String = "n88badge",
) : Closeable {
    private val out = RandomAccessFile(file, "rw")
    private val index = ArrayList<IntArray>()  // (offset relative to the 'movi' fourcc, size)
    private var moviBytes = 4L                   // the 'movi' fourcc itself
    /** Size of the largest frame so far. */
    var maxFrame = 0
        private set
    private var finished = false

    init {
        require(rate > 0 && scale > 0) { "rate and scale must be positive" }
        require(software.length <= 13 && software.all { it.code in 0x20..0x7E }) { "software name: up to 13 ASCII characters" }
        out.setLength(0)
        out.write(header(frames = 0, maxFrame = 0, moviSize = 4))
    }

    val frameCount: Int get() = index.size

    fun addFrame(jpeg: ByteArray) {
        check(!finished) { "writer already finished" }
        val chunk = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).put(FOURCC_00DC).putInt(jpeg.size).array()
        out.write(chunk)
        out.write(jpeg)
        if (jpeg.size and 1 == 1) out.write(0)
        index += intArrayOf(moviBytes.toInt(), jpeg.size)
        moviBytes += 8L + jpeg.size + (jpeg.size and 1)
        maxFrame = maxOf(maxFrame, jpeg.size)
    }

    /** Writes the index and the final header. Returns the file size in bytes. */
    fun finish(): Long {
        check(!finished) { "writer already finished" }
        finished = true
        val idx = ByteBuffer.allocate(8 + 16 * index.size).order(ByteOrder.LITTLE_ENDIAN)
        idx.put(FOURCC_IDX1).putInt(16 * index.size)
        for ((offset, size) in index.map { it[0] to it[1] }) idx.put(FOURCC_00DC).putInt(AVIIF_KEYFRAME).putInt(offset).putInt(size)
        out.write(idx.array())
        val total = out.filePointer
        out.seek(0)
        out.write(header(index.size, maxFrame, moviBytes))
        out.seek(4)
        out.write(le32((total - 8).toInt()))
        out.close()
        return total
    }

    override fun close() {
        if (!finished) out.close()
    }

    /** Everything before the first frame chunk: 5754 bytes, identical in size to the FFmpeg layout. */
    private fun header(frames: Int, maxFrame: Int, moviSize: Long): ByteArray {
        val b = ByteBuffer.allocate(MOVI_DATA_OFFSET).order(ByteOrder.LITTLE_ENDIAN)
        b.put(FOURCC_RIFF).putInt(0).put("AVI ".ascii())  // RIFF size is patched in finish()
        b.put("LIST".ascii()).putInt(4664).put("hdrl".ascii())
        // avih
        b.put("avih".ascii()).putInt(56)
        b.putInt((1_000_000L * scale / rate).toInt())  // microseconds per frame
        b.putInt(25_000)                                // max bytes per second (FFmpeg default)
        b.putInt(0)                                     // padding granularity
        b.putInt(0x910)                                 // HASINDEX | ISINTERLEAVED | TRUSTCKTYPE
        b.putInt(frames).putInt(0).putInt(1)            // total frames, initial frames, streams
        b.putInt(1 shl 20)                              // suggested buffer size
        b.putInt(width).putInt(height)
        repeat(4) { b.putInt(0) }
        // strl
        b.put("LIST".ascii()).putInt(4320).put("strl".ascii())
        b.put("strh".ascii()).putInt(56)
        b.put("vids".ascii()).put("MJPG".ascii())
        b.putInt(0).putShort(0).putShort(0).putInt(0)   // flags, priority, language, initial frames
        b.putInt(scale).putInt(rate).putInt(0).putInt(frames)
        b.putInt(maxFrame)                              // suggested buffer size = largest frame
        b.putInt(-1).putInt(0)                          // quality (default), sample size
        b.putShort(0).putShort(0).putShort(width.toShort()).putShort(height.toShort())
        b.put("strf".ascii()).putInt(40)
        b.putInt(40).putInt(width).putInt(height).putShort(1).putShort(24).put("MJPG".ascii())
        b.putInt(width * height * 3).putInt(0).putInt(0).putInt(0).putInt(0)
        // OpenDML 'indx' placeholder as FFmpeg writes it: 4 longs per entry, no entries, chunk id '00dc'
        val indx = b.put("JUNK".ascii()).putInt(4120).position()
        b.putShort(4).put(0).put(0).putInt(0).put(FOURCC_00DC).position(indx + 4120)
        b.put("vprp".ascii()).putInt(68)
        b.putInt(0).putInt(0)                           // format token, video standard
        b.putInt(Math.rint(rate.toDouble() / scale).toInt())  // vertical refresh rate (rounded fps)
        b.putInt(width).putInt(height)                  // total width, total height
        b.putInt((1 shl 16) or 1)                       // aspect ratio 1:1
        b.putInt(width).putInt(height).putInt(1)        // frame width, frame height, fields per frame
        b.putInt(height).putInt(width).putInt(height).putInt(width)  // compressed/valid bitmap size
        repeat(4) { b.putInt(0) }                       // offsets
        // OpenDML 'odml' placeholder as FFmpeg writes it: an empty 'dmlh' header inside a JUNK chunk
        val odml = b.put("JUNK".ascii()).putInt(260).position()
        b.put("odml".ascii()).put("dmlh".ascii()).putInt(248).position(odml + 260)
        // INFO
        b.put("LIST".ascii()).putInt(26).put("INFO".ascii())
        b.put("ISFT".ascii()).putInt(14).put(software.ascii().copyOf(14))
        b.put("JUNK".ascii()).putInt(1016).position(b.position() + 1016)
        b.put("LIST".ascii()).putInt(moviSize.toInt()).put("movi".ascii())
        check(b.position() == MOVI_DATA_OFFSET) { "header layout: ${b.position()}" }
        return b.array()
    }

    companion object {
        /** Byte offset of the first frame chunk ('00dc') in the file. */
        const val MOVI_DATA_OFFSET = 5754
        private const val AVIIF_KEYFRAME = 0x10
        private val FOURCC_RIFF = "RIFF".ascii()
        private val FOURCC_00DC = "00dc".ascii()
        private val FOURCC_IDX1 = "idx1".ascii()
        private fun String.ascii() = toByteArray(Charsets.US_ASCII)
        private fun le32(v: Int) = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()

        /** Reads the frame chunks of an AVI in file order (used by tests and for checks before upload). */
        fun readFrames(data: ByteArray): List<ByteArray> {
            val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            var pos = 12
            while (pos + 12 <= data.size) {
                val id = String(data, pos, 4, Charsets.US_ASCII)
                val size = buf.getInt(pos + 4)
                if (id == "LIST" && String(data, pos + 8, 4, Charsets.US_ASCII) == "movi") {
                    val end = pos + 8 + size
                    var p = pos + 12
                    val frames = ArrayList<ByteArray>()
                    while (p + 8 <= end) {
                        val len = buf.getInt(p + 4)
                        frames += data.copyOfRange(p + 8, p + 8 + len)
                        p += 8 + len + (len and 1)
                    }
                    return frames
                }
                pos += 8 + size + (size and 1)
            }
            error("no movi list")
        }
    }
}

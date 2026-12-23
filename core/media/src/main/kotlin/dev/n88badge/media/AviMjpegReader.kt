package dev.n88badge.media

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Reads single frames of a clip written by [AviMjpegWriter], so the phone can play exactly what the badge
 * gets. The file is only open while something is read, so there is nothing to close.
 */
class AviMjpegReader(private val file: File) {
    /** The frame rate is the fraction [rate] / [scale] frames per second. */
    val rate: Int
    val scale: Int
    private val offsets: IntArray
    private val sizes: IntArray

    init {
        // every number is checked against the file, so a damaged or foreign file fails here and not later
        RandomAccessFile(file, "r").use { f ->
            val length = f.length()
            require(length > AviMjpegWriter.MOVI_DATA_OFFSET + 8) { "too short for a clip" }
            val head = f.bytes(0, AviMjpegWriter.MOVI_DATA_OFFSET)
            require(head.ascii(0) == "RIFF" && head.ascii(8) == "AVI ") { "not an AVI file" }
            scale = head.getInt(STREAM_SCALE)
            rate = head.getInt(STREAM_SCALE + 4)
            require(rate > 0 && scale > 0) { "not a finished clip" }
            // the index follows the frames; its offsets count from the 'movi' fourcc
            val movi = AviMjpegWriter.MOVI_DATA_OFFSET - 4
            val index = movi.toLong() + (head.getInt(movi - 4).toLong() and 0xFFFFFFFFL)
            require(index + 8 <= length) { "index outside the file" }
            val indexSize = f.bytes(index, 8).getInt(4).toLong() and 0xFFFFFFFFL
            require(index + 8 + indexSize <= length) { "index longer than the file" }
            val entries = (indexSize / INDEX_ENTRY).toInt()
            require(entries > 0) { "clip without frames" }
            val table = f.bytes(index + 8, entries * INDEX_ENTRY)
            offsets = IntArray(entries) { movi + table.getInt(it * INDEX_ENTRY + 8) + 8 }
            sizes = IntArray(entries) { table.getInt(it * INDEX_ENTRY + 12) }
            for (i in 0 until entries) {
                require(offsets[i] >= AviMjpegWriter.MOVI_DATA_OFFSET && sizes[i] > 0 && offsets[i].toLong() + sizes[i] <= index) { "frame $i outside the frame data" }
            }
        }
    }

    val frameCount: Int get() = offsets.size
    val lengthMs: Long get() = frameCount * 1000L * scale / rate

    /** Size of the largest frame in bytes. */
    val largestFrame: Int get() = sizes.max()

    /** The frame on the screen [ms] after the start. */
    fun frameAt(ms: Long): Int = (ms * rate / (1000L * scale)).toInt().coerceIn(0, frameCount - 1)

    /** Frame [i] as JPEG. */
    fun frame(i: Int): ByteArray = RandomAccessFile(file, "r").use { it.bytes(offsets[i].toLong(), sizes[i]).array() }

    private fun ByteBuffer.ascii(at: Int) = String(array(), at, 4, Charsets.US_ASCII)

    private fun RandomAccessFile.bytes(at: Long, count: Int): ByteBuffer {
        val bytes = ByteArray(count)
        seek(at)
        readFully(bytes)
        return ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    }

    private companion object {
        /** Where the writer's fixed header keeps the stream's time scale; the rate follows. */
        const val STREAM_SCALE = 128
        const val INDEX_ENTRY = 16
    }
}

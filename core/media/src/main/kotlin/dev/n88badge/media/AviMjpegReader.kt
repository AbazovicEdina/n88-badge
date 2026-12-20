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
        RandomAccessFile(file, "r").use { f ->
            val head = f.bytes(0, AviMjpegWriter.MOVI_DATA_OFFSET)
            scale = head.getInt(STREAM_SCALE)
            rate = head.getInt(STREAM_SCALE + 4)
            require(rate > 0 && scale > 0) { "not a finished clip" }
            // the index follows the frames; its offsets count from the 'movi' fourcc
            val movi = AviMjpegWriter.MOVI_DATA_OFFSET - 4
            val index = movi.toLong() + head.getInt(movi - 4)
            val entries = f.bytes(index, 8).getInt(4) / INDEX_ENTRY
            val table = f.bytes(index + 8, entries * INDEX_ENTRY)
            offsets = IntArray(entries) { movi + table.getInt(it * INDEX_ENTRY + 8) + 8 }
            sizes = IntArray(entries) { table.getInt(it * INDEX_ENTRY + 12) }
            require(entries > 0) { "clip without frames" }
        }
    }

    val frameCount: Int get() = offsets.size
    val lengthMs: Long get() = frameCount * 1000L * scale / rate

    /** The frame on the screen [ms] after the start. */
    fun frameAt(ms: Long): Int = (ms * rate / (1000L * scale)).toInt().coerceIn(0, frameCount - 1)

    /** Frame [i] as JPEG. */
    fun frame(i: Int): ByteArray = RandomAccessFile(file, "r").use { it.bytes(offsets[i].toLong(), sizes[i]).array() }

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

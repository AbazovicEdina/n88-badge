package dev.n88badge.protocol

/** Small byte helpers; all values are unsigned. */
object Bytes {
    fun u8(b: ByteArray, i: Int): Int = b[i].toInt() and 0xFF
    fun u16le(b: ByteArray, i: Int): Int = u8(b, i) or (u8(b, i + 1) shl 8)
    fun u16be(b: ByteArray, i: Int): Int = (u8(b, i) shl 8) or u8(b, i + 1)
    fun u32le(b: ByteArray, i: Int): Long = u16le(b, i).toLong() or (u16le(b, i + 2).toLong() shl 16)
    fun u32be(b: ByteArray, i: Int): Long = (u16be(b, i).toLong() shl 16) or u16be(b, i + 2).toLong()

    fun u16le(v: Int) = byteArrayOf((v and 0xFF).toByte(), ((v shr 8) and 0xFF).toByte())
    fun u16be(v: Int) = byteArrayOf(((v shr 8) and 0xFF).toByte(), (v and 0xFF).toByte())
    fun u32be(v: Long) = byteArrayOf(
        ((v shr 24) and 0xFF).toByte(), ((v shr 16) and 0xFF).toByte(),
        ((v shr 8) and 0xFF).toByte(), (v and 0xFF).toByte(),
    )

    fun sum8(b: ByteArray): Int = b.fold(0) { acc, x -> (acc + (x.toInt() and 0xFF)) and 0xFF }

    fun hex(b: ByteArray, max: Int = Int.MAX_VALUE): String {
        val sb = StringBuilder()
        for (i in 0 until minOf(b.size, max)) sb.append("%02x".format(b[i].toInt() and 0xFF))
        if (b.size > max) sb.append("...")
        return sb.toString()
    }

    fun unhex(s: String): ByteArray = ByteArray(s.length / 2) { i -> s.substring(2 * i, 2 * i + 2).toInt(16).toByte() }

    fun indexOf(haystack: ByteArray, needle: ByteArray, from: Int = 0): Int {
        outer@ for (i in from..haystack.size - needle.size) {
            for (j in needle.indices) if (haystack[i + j] != needle[j]) continue@outer
            return i
        }
        return -1
    }
}

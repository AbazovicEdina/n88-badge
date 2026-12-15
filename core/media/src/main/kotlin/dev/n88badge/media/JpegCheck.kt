package dev.n88badge.media

import java.io.ByteArrayOutputStream

/**
 * Checks that a JPEG frame is one the badge can show, and removes metadata it does not need.
 *
 * Confirmed on the device: baseline frames with 4:2:0 chroma subsampling play; a 4:4:4 frame froze the
 * player (black screen, no further frames). So every frame is checked before it goes into a clip.
 */
object JpegCheck {
    data class Info(
        val width: Int,
        val height: Int,
        /** Start-of-frame marker, 0xC0 = baseline. */
        val sof: Int,
        /** Per component: id, horizontal and vertical sampling factor, quantisation table. */
        val components: List<IntArray>,
        val scans: Int,
        val restartInterval: Int,
        val quantTables: Int,
    )

    /** Parses the marker structure. Throws [IllegalArgumentException] when the data is not a usable JPEG. */
    fun inspect(jpeg: ByteArray): Info {
        require(jpeg.size >= 4 && u8(jpeg, 0) == 0xFF && u8(jpeg, 1) == 0xD8) { "no JPEG start marker" }
        var pos = 2
        var width = -1; var height = -1; var sof = -1
        var components = emptyList<IntArray>()
        var scans = 0; var restart = 0; var quant = 0
        while (true) {
            require(pos + 4 <= jpeg.size && u8(jpeg, pos) == 0xFF) { "broken marker at $pos" }
            val marker = u8(jpeg, pos + 1)
            if (marker == 0xFF) { pos++; continue }       // fill byte
            val len = u16(jpeg, pos + 2)
            require(len >= 2 && pos + 2 + len <= jpeg.size) { "segment length at $pos" }
            val seg = pos + 4
            when (marker) {
                in 0xC0..0xCF -> if (marker != 0xC4 && marker != 0xC8 && marker != 0xCC) {
                    require(sof == -1) { "more than one frame header" }
                    sof = marker
                    height = u16(jpeg, seg + 1); width = u16(jpeg, seg + 3)
                    val n = u8(jpeg, seg + 5)
                    components = (0 until n).map { k ->
                        val b = seg + 6 + 3 * k
                        intArrayOf(u8(jpeg, b), u8(jpeg, b + 1) shr 4, u8(jpeg, b + 1) and 15, u8(jpeg, b + 2))
                    }
                    require(u8(jpeg, seg) == 8) { "only 8-bit precision" }
                }
                0xDB -> { var q = seg; while (q < seg + len - 2) { quant++; q += 1 + if (u8(jpeg, q) shr 4 == 0) 64 else 128 } }
                0xDD -> restart = u16(jpeg, seg)
                0xDA -> {
                    scans++
                    pos = skipEntropyData(jpeg, pos + 2 + len)
                    if (u8(jpeg, pos + 1) == 0xD9) break
                    continue
                }
            }
            pos += 2 + len
        }
        require(sof != -1) { "no frame header" }
        return Info(width, height, sof, components, scans, restart, quant)
    }

    /** Returns why the badge cannot use this frame, or null when it is fine. */
    fun badgeProblem(jpeg: ByteArray, width: Int = 368, height: Int = 368): String? {
        val info = try { inspect(jpeg) } catch (e: IllegalArgumentException) { return "not a valid JPEG: ${e.message}" }
        if (info.sof != 0xC0) return "not baseline (SOF 0x${info.sof.toString(16)})"
        if (info.width != width || info.height != height) return "size ${info.width}x${info.height}, expected ${width}x$height"
        if (info.components.size != 3) return "${info.components.size} colour components, expected 3"
        val (y, cb, cr) = info.components
        if (y[1] != 2 || y[2] != 2 || cb[1] != 1 || cb[2] != 1 || cr[1] != 1 || cr[2] != 1) {
            return "chroma subsampling is not 4:2:0 (" + info.components.joinToString { "${it[1]}x${it[2]}" } + ")"
        }
        if (info.scans != 1) return "${info.scans} scans, expected 1"
        if (info.restartInterval != 0) return "restart markers are not used by the vendor app"
        return null
    }

    /** Drops APP1–APP15 and comment segments (EXIF, ICC profiles, editor notes); keeps everything the decoder needs. */
    fun stripMetadata(jpeg: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(jpeg.size)
        out.write(jpeg, 0, 2)
        var pos = 2
        while (pos + 4 <= jpeg.size) {
            val marker = u8(jpeg, pos + 1)
            if (marker == 0xDA) { out.write(jpeg, pos, jpeg.size - pos); return out.toByteArray() }
            val len = u16(jpeg, pos + 2)
            val drop = marker in 0xE1..0xEF || marker == 0xFE
            if (!drop) out.write(jpeg, pos, 2 + len)
            pos += 2 + len
        }
        error("no scan in JPEG")
    }

    /**
     * Rewrites the header into the order the vendor app's frames use (JFIF, quantisation tables,
     * Huffman tables, frame header, scan), with all tables of one kind in a single segment, and drops
     * metadata. Android's encoder puts the Huffman tables after the frame header in separate segments;
     * that is valid JPEG, but the badge's decoder has only been seen with the vendor layout. The image
     * data is not touched, so the decoded picture is identical.
     */
    fun normalizeLayout(jpeg: ByteArray): ByteArray {
        val app0 = ByteArrayOutputStream(); val dqt = ByteArrayOutputStream(); val dht = ByteArrayOutputStream()
        val sof = ByteArrayOutputStream(); val other = ByteArrayOutputStream()
        var pos = 2
        while (pos + 4 <= jpeg.size) {
            val marker = u8(jpeg, pos + 1)
            if (marker == 0xDA) {
                val out = ByteArrayOutputStream(jpeg.size)
                out.write(jpeg, 0, 2)
                out.write(app0.toByteArray())
                if (dqt.size() > 0) out.write(segment(0xDB, dqt.toByteArray()))
                if (dht.size() > 0) out.write(segment(0xC4, dht.toByteArray()))
                out.write(other.toByteArray())
                out.write(sof.toByteArray())
                out.write(jpeg, pos, jpeg.size - pos)
                return out.toByteArray()
            }
            val len = u16(jpeg, pos + 2)
            when {
                marker == 0xE0 -> if (app0.size() == 0) app0.write(jpeg, pos, 2 + len)
                marker == 0xDB -> dqt.write(jpeg, pos + 4, len - 2)
                marker == 0xC4 -> dht.write(jpeg, pos + 4, len - 2)
                marker in 0xC0..0xCF -> sof.write(jpeg, pos, 2 + len)
                marker in 0xE1..0xEF || marker == 0xFE -> Unit
                else -> other.write(jpeg, pos, 2 + len)
            }
            pos += 2 + len
        }
        error("no scan in JPEG")
    }

    private fun segment(marker: Int, payload: ByteArray): ByteArray {
        require(payload.size + 2 <= 0xFFFF) { "segment too long" }
        return byteArrayOf(0xFF.toByte(), marker.toByte(), ((payload.size + 2) shr 8).toByte(), (payload.size + 2).toByte()) + payload
    }

    /** Returns the position of the first marker after entropy-coded data (stuffed 0xFF00 and RSTn are data). */
    private fun skipEntropyData(jpeg: ByteArray, start: Int): Int {
        var p = start
        while (p + 1 < jpeg.size) {
            if (u8(jpeg, p) == 0xFF) {
                val next = u8(jpeg, p + 1)
                if (next != 0x00 && next !in 0xD0..0xD7 && next != 0xFF) return p
            }
            p++
        }
        throw IllegalArgumentException("no end marker")
    }

    private fun u8(b: ByteArray, i: Int) = b[i].toInt() and 0xFF
    private fun u16(b: ByteArray, i: Int) = (u8(b, i) shl 8) or u8(b, i + 1)
}

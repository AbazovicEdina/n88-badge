package dev.n88badge.protocol

import java.io.ByteArrayOutputStream

/**
 * JieLi RCSP framing: FE DC BA | flags | opcode | len u16 BE | body | EF.
 * Command (flags 0xC0 needs response, 0x80 not): body = seq + payload.
 * Response (flags 0x00): body = status + seq + payload.
 */
object Rcsp {
    val HEAD = byteArrayOf(0xFE.toByte(), 0xDC.toByte(), 0xBA.toByte())
    const val TAIL = 0xEF

    const val OP_DATA = 0x01
    const val OP_TARGET_INFO = 0x03
    const val OP_GET_SYS_INFO = 0x07
    const val OP_FILE_BROWSE = 0x0C
    const val OP_BROWSE_DONE = 0x0D
    const val OP_FUNCTION = 0x0E  // JieLi FunctionCmd: function, cmd; the badge reports only the RTC function
    const val FUNCTION_MUSIC = 1
    const val MUSIC_PLAY_NEXT = 3
    const val OP_START_LARGE_FILE = 0x1B
    const val OP_STOP_LARGE_FILE = 0x1C
    const val OP_LARGE_FILE_DATA = 0x1D
    const val OP_BROWSE_DELETE = 0x1F  // JieLi DelDevFileCmd [S]
    const val OP_GET_FILE_NAME = 0x20
    const val OP_PREPARE_ENV = 0x21  // payload 0 = transfer, 1 = delete; 2 would prepare FORMAT: never send
    const val PREPARE_TRANSFER = 0
    const val PREPARE_DELETE = 1
    const val OP_DEV_PARAM_EXT = 0x27
    const val OP_DEVICE_CONFIG = 0xD9

    fun command(opcode: Int, seq: Int, payload: ByteArray = ByteArray(0), needResponse: Boolean = true): ByteArray {
        val body = byteArrayOf(seq.toByte()) + payload
        return HEAD + byteArrayOf((if (needResponse) 0xC0 else 0x80).toByte(), opcode.toByte()) +
            Bytes.u16be(body.size) + body + byteArrayOf(TAIL.toByte())
    }

    fun response(opcode: Int, seq: Int, payload: ByteArray = ByteArray(0), status: Int = 0): ByteArray {
        val body = byteArrayOf(status.toByte(), seq.toByte()) + payload
        return HEAD + byteArrayOf(0x00, opcode.toByte()) + Bytes.u16be(body.size) + body + byteArrayOf(TAIL.toByte())
    }

    fun parse(frame: ByteArray): RcspFrame {
        val flags = Bytes.u8(frame, 3)
        val opcode = Bytes.u8(frame, 4)
        val body = frame.copyOfRange(7, frame.size - 1)
        return if (flags and 0x80 != 0) {
            RcspFrame(flags, opcode, Bytes.u8(body, 0), null, body.copyOfRange(1, body.size))
        } else {
            RcspFrame(flags, opcode, Bytes.u8(body, 1), Bytes.u8(body, 0), body.copyOfRange(2, body.size))
        }
    }
}

class RcspSeq(start: Int = 0) {
    private var value = start and 0xFF
    @Synchronized
    fun next(): Int = value.also { value = (value + 1) and 0xFF }
}

class RcspFrame(val flags: Int, val opcode: Int, val seq: Int, val status: Int?, val payload: ByteArray) {
    val isCommand: Boolean get() = flags and 0x80 != 0
    val needsResponse: Boolean get() = flags and 0x40 != 0
    override fun toString() =
        "rcsp op=0x%02x flags=0x%02x seq=%d status=%s payload=%s".format(opcode, flags, seq, status, Bytes.hex(payload, 48))
}

/** Reassembles RCSP frames from notification fragments. */
class RcspStream {
    private var buf = ByteArray(0)

    fun feed(data: ByteArray): List<RcspFrame> {
        buf += data
        val out = mutableListOf<RcspFrame>()
        while (true) {
            val i = Bytes.indexOf(buf, Rcsp.HEAD)
            if (i < 0) {
                buf = buf.copyOfRange(maxOf(0, buf.size - 2), buf.size)  // keep a possible partial head
                return out
            }
            if (i > 0) buf = buf.copyOfRange(i, buf.size)
            if (buf.size < 7) return out
            val total = 7 + Bytes.u16be(buf, 5) + 1
            if (buf.size < total) return out
            val frame = buf.copyOfRange(0, total)
            buf = buf.copyOfRange(total, buf.size)
            if (Bytes.u8(frame, total - 1) != Rcsp.TAIL) continue
            out += Rcsp.parse(frame)
        }
    }
}

/** Large file transfer helpers (vendor badge upload path). */
object Transfer {
    fun crc16Xmodem(data: ByteArray, from: Int = 0, to: Int = data.size, start: Int = 0): Int {
        var crc = start
        for (i in from until to) {
            crc = crc xor ((data[i].toInt() and 0xFF) shl 8)
            repeat(8) { crc = if (crc and 0x8000 != 0) ((crc shl 1) xor 0x1021) and 0xFFFF else (crc shl 1) and 0xFFFF }
        }
        return crc
    }

    fun startPayload(size: Int, crc: Int, tempName: String): ByteArray =
        Bytes.u32be(size.toLong()) + Bytes.u16be(crc) + tempName.toByteArray(Charsets.US_ASCII) + byteArrayOf(0)

    /** 0x1D request from the device: op(1) length(u16 BE) offset(u32 BE). */
    data class DataRequest(val op: Int, val length: Int, val offset: Int)

    fun parseDataRequest(payload: ByteArray) =
        DataRequest(Bytes.u8(payload, 0), Bytes.u16be(payload, 1), Bytes.u32be(payload, 3).toInt())

    fun dataFrames(file: ByteArray, length: Int, offset: Int, maxChunk: Int, seq: RcspSeq): List<ByteArray> {
        val end = minOf(offset + length, file.size)
        val frames = mutableListOf<ByteArray>()
        var index = 0
        var pos = offset
        while (pos < end) {
            val stop = minOf(pos + maxChunk, end)
            val chunkCrc = crc16Xmodem(file, pos, stop)
            val payload = byteArrayOf(Rcsp.OP_LARGE_FILE_DATA.toByte(), (index and 0xFF).toByte()) +
                Bytes.u16be(chunkCrc) + file.copyOfRange(pos, stop)
            frames += Rcsp.command(Rcsp.OP_DATA, seq.next(), payload, needResponse = false)
            pos = stop
            index++
        }
        return frames
    }

    /** Reply to the device's 0x20 request: "\U" + UTF-16LE name + 00 00. */
    fun fileNamePayload(name: String): ByteArray =
        byteArrayOf('\\'.code.toByte(), 'U'.code.toByte()) + name.toByteArray(Charsets.UTF_16LE) + byteArrayOf(0, 0)
}

/** JieLi file browse (0x0C). */
object Browse {
    fun payload(clusters: List<Long>, readNum: Int = 10, startIndex: Int = 1, devHandle: Long = 2, type: Int = 0): ByteArray {
        val path = ByteArrayOutputStream().apply { clusters.forEach { write(Bytes.u32be(it)) } }.toByteArray()
        return byteArrayOf(type.toByte(), readNum.toByte()) + Bytes.u16be(startIndex) + Bytes.u32be(devHandle) +
            Bytes.u16be(path.size) + path
    }

    /** JieLi DelDevFileParam: last flag, device handle (BE32), type (1 = file), cluster (BE32). */
    fun deletePayload(cluster: Long, devHandle: Long = 2, last: Boolean = true): ByteArray =
        byteArrayOf(if (last) 1 else 0) + Bytes.u32be(devHandle) + byteArrayOf(1) + Bytes.u32be(cluster)

    /** Payload of an RCSP data frame (0x01) with browse results: 0x0C, then entries. */
    fun parseEntries(payload: ByteArray): List<BrowseEntry> {
        if (payload.isEmpty() || Bytes.u8(payload, 0) != Rcsp.OP_FILE_BROWSE) return emptyList()
        val out = mutableListOf<BrowseEntry>()
        var i = 1
        while (i + 8 <= payload.size) {
            val flags = Bytes.u8(payload, i)
            val cluster = Bytes.u32be(payload, i + 1)
            val index = Bytes.u16be(payload, i + 5)
            val nameLen = Bytes.u8(payload, i + 7)
            val end = minOf(i + 8 + nameLen, payload.size)
            val raw = payload.copyOfRange(i + 8, end)
            i += 8 + nameLen
            // bit 1 clear = Unicode name (JieLi FileStruct)
            val name = String(raw, if (flags and 0x02 == 0) Charsets.UTF_16LE else Charsets.ISO_8859_1).trimEnd('\u0000')
            out += BrowseEntry(flags, cluster, index, name)
        }
        return out
    }
}

data class BrowseEntry(val flags: Int, val cluster: Long, val index: Int, val name: String) {
    val isFile: Boolean get() = flags and 0x01 != 0
}

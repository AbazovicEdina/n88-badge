package dev.n88badge.protocol

/**
 * Vendor control channel ("A2D", service fd00).
 * Frame: 9E | checksum | flags | cmd | len u16 LE | payload; checksum = 8-bit sum of flags..payload.
 * flags = bit7 config request | seq << 3 | long << 2 | needsAck << 1 | isResponse.
 */
object Control {
    const val CMD_SET_TIME = 0x02
    const val CMD_SET_LANGUAGE = 0x16
    const val LANGUAGE_GERMAN = 7
    const val LANGUAGE_ENGLISH = 1  // vendor app default for every language the badge does not list
    const val CMD_BIND = 0x60
    const val CMD_BIND_RSP = 0x61
    const val CMD_UNBIND = 0x62
    const val CMD_BADGE_INFO = 0xC6
    const val CMD_BADGE_INFO_RSP = 0xC7
    const val CMD_FILE_TYPE = 0xDC
    const val CMD_ACK = 0xFF
    const val FILE_TYPE_BADGE = 0x0C

    fun frame(
        cmd: Int,
        payload: ByteArray,
        seq: Int,
        needsAck: Boolean = true,
        isResponse: Boolean = false,
        configRequest: Boolean = false,
    ): ByteArray {
        val long = payload.size + 6 > 20
        val flags = (if (configRequest) 0x80 else 0) or ((seq and 0x0F) shl 3) or
            (if (long) 0x04 else 0) or (if (needsAck) 0x02 else 0) or (if (isResponse) 0x01 else 0)
        val body = byteArrayOf(flags.toByte(), cmd.toByte()) + Bytes.u16le(payload.size) + payload
        return byteArrayOf(0x9E.toByte(), Bytes.sum8(body).toByte()) + body
    }

    fun parse(data: ByteArray): CtrlFrame {
        require(data.size >= 6 && Bytes.u8(data, 0) == 0x9E) { "not a control frame: ${Bytes.hex(data)}" }
        val body = data.copyOfRange(2, data.size)
        require(Bytes.sum8(body) == Bytes.u8(data, 1)) { "control checksum mismatch: ${Bytes.hex(data)}" }
        val len = Bytes.u16le(body, 2)
        require(body.size >= 4 + len) { "control frame truncated: ${Bytes.hex(data)}" }
        return CtrlFrame(Bytes.u8(body, 0), Bytes.u8(body, 1), body.copyOfRange(4, 4 + len))
    }

    /** flags byte (bit2 = 12-hour clock, bit1 = non-Chinese) + the 6-byte LE app id twice. */
    fun bindPayload(appId: Long, twelveHour: Boolean = false, chinese: Boolean = false): ByteArray {
        val flags = (if (twelveHour) 0x04 else 0) or (if (!chinese) 0x02 else 0)
        val id6 = ByteArray(6) { i -> ((appId ushr (8 * i)) and 0xFF).toByte() }
        return byteArrayOf(flags.toByte()) + id6 + id6
    }

    fun parseBadgeInfo(payload: ByteArray): BadgeInfo? {
        if (payload.size < 13 || Bytes.u8(payload, 0) != 0x01) return null
        return BadgeInfo(
            screenWidth = Bytes.u16le(payload, 1),
            screenHeight = Bytes.u16le(payload, 3),
            mediaWidth = Bytes.u16le(payload, 5),
            mediaHeight = Bytes.u16le(payload, 7),
            freeKib = Bytes.u32le(payload, 9),
        )
    }
}

class CtrlSeq(start: Int = 0) {
    private var value = start and 0x0F
    @Synchronized
    fun next(): Int = value.also { value = (value + 1) and 0x0F }
}

class CtrlFrame(val flags: Int, val cmd: Int, val payload: ByteArray) {
    val seq: Int get() = (flags shr 3) and 0x0F
    val needsAck: Boolean get() = flags and 0x02 != 0
    val isResponse: Boolean get() = flags and 0x01 != 0
    override fun toString() = "ctrl cmd=0x%02x flags=0x%02x payload=%s".format(cmd, flags, Bytes.hex(payload))
}

data class BadgeInfo(
    val screenWidth: Int,
    val screenHeight: Int,
    val mediaWidth: Int,
    val mediaHeight: Int,
    val freeKib: Long,
)

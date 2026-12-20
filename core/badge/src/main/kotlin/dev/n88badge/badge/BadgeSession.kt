package dev.n88badge.badge

import dev.n88badge.protocol.BadgeInfo
import dev.n88badge.protocol.Browse
import dev.n88badge.protocol.BrowseEntry
import dev.n88badge.protocol.Bytes
import dev.n88badge.protocol.Control
import dev.n88badge.protocol.CtrlFrame
import dev.n88badge.protocol.CtrlSeq
import dev.n88badge.protocol.Rcsp
import dev.n88badge.protocol.RcspAuth
import dev.n88badge.protocol.RcspFrame
import dev.n88badge.protocol.RcspSeq
import dev.n88badge.protocol.RcspStream
import dev.n88badge.protocol.Transfer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.security.SecureRandom

/** Badge protocol on top of one [BleLink], in the order described in docs/protocol/n88-ble-protocol.md. */
class BadgeSession(
    private val link: BleLink,
    private val scope: CoroutineScope,
    private val log: (String) -> Unit,
    private val auth: RcspAuth,
    private val language: Int = Control.LANGUAGE_ENGLISH,
) {
    companion object {
        const val APP_ID = 0x4E383850L  // fixed id of this app ("N88P"), not the vendor app's id
    }

    private val ctrlSeq = CtrlSeq()
    private val rcspSeq = RcspSeq()
    private val stream = RcspStream()
    @Volatile private var authenticated = false
    private val ctrlFrames = Channel<CtrlFrame>(Channel.UNLIMITED)
    private val rcspFrames = Channel<RcspFrame>(Channel.UNLIMITED)
    private val authFrames = Channel<ByteArray>(Channel.UNLIMITED)
    private val readers = mutableListOf<Job>()

    fun start() {
        readers += scope.launch {
            for (data in link.ctrlIn) {
                val f = try { Control.parse(data) } catch (e: IllegalArgumentException) { log("RX ctrl (unparsed) ${Bytes.hex(data)}"); continue }
                log("RX $f")
                if (f.needsAck && f.cmd != Control.CMD_ACK) {
                    launch { sendCtrl(Control.CMD_ACK, byteArrayOf(f.cmd.toByte(), 0), needsAck = false, isResponse = true) }
                }
                ctrlFrames.send(f)
            }
        }
        readers += scope.launch {
            for (data in link.rcspIn) {
                if (!authenticated && !(data.size >= 3 && data.copyOfRange(0, 3).contentEquals(Rcsp.HEAD))) {
                    log("RX auth ${Bytes.hex(data)}")
                    authFrames.send(data)
                    continue
                }
                for (fr in stream.feed(data)) {
                    log("RX $fr")
                    rcspFrames.send(fr)
                }
            }
        }
    }

    fun stop() = readers.forEach { it.cancel() }

    // ------------------------------------------------------------------ send / wait
    private suspend fun sendCtrl(cmd: Int, payload: ByteArray, needsAck: Boolean = true, isResponse: Boolean = false) {
        val frame = Control.frame(cmd, payload, ctrlSeq.next(), needsAck, isResponse)
        log("TX ctrl cmd=0x%02x %s".format(cmd, Bytes.hex(frame)))
        link.write(BleLink.CTRL_OUT, frame)
    }

    private suspend fun sendRcsp(frame: ByteArray, label: String, quiet: Boolean = false) {
        if (!quiet) log("TX rcsp $label ${Bytes.hex(frame, 60)}")
        link.write(BleLink.RCSP_WRITE, frame)
    }

    private suspend fun waitCtrl(cmd: Int, timeoutMs: Long = 5000, ackOf: Int? = null): CtrlFrame = withTimeout(timeoutMs) {
        while (true) {
            val f = ctrlFrames.receive()
            if (f.cmd != cmd) continue
            if (ackOf != null && (f.payload.isEmpty() || Bytes.u8(f.payload, 0) != ackOf)) continue
            return@withTimeout f
        }
        @Suppress("UNREACHABLE_CODE") error("unreachable")
    }

    private suspend fun rcspRequest(opcode: Int, payload: ByteArray = ByteArray(0), timeoutMs: Long = 5000): RcspFrame {
        val seq = rcspSeq.next()
        sendRcsp(Rcsp.command(opcode, seq, payload), "op=0x%02x".format(opcode))
        return withTimeout(timeoutMs) {
            while (true) {
                val fr = rcspFrames.receive()
                if (fr.opcode == opcode && !fr.isCommand && fr.seq == seq) return@withTimeout fr
            }
            @Suppress("UNREACHABLE_CODE") error("unreachable")
        }
    }

    // ------------------------------------------------------------------ control channel
    /** Only state 0 (ok) and 1 (device asks to unbind) are final; 2 is interim (badge not bound yet). */
    suspend fun bind(): Int {
        sendCtrl(Control.CMD_BIND, Control.bindPayload(APP_ID))
        val deadline = System.currentTimeMillis() + 30_000
        while (true) {
            val f = waitCtrl(Control.CMD_BIND_RSP, maxOf(100, deadline - System.currentTimeMillis()))
            val state = if (f.payload.isNotEmpty()) Bytes.u8(f.payload, 0) else -1
            val fw = if (f.payload.size > 1) String(f.payload.copyOfRange(1, f.payload.size), Charsets.US_ASCII).substringBefore('\u0000') else "?"
            log("bind response: state=$state firmware=$fw")
            if (state == 0) setLanguage(language)
            if (state == 0 || state == 1) return state
        }
    }

    private suspend fun setLanguage(code: Int) {
        sendCtrl(Control.CMD_SET_LANGUAGE, byteArrayOf(code.toByte()))
        try {
            waitCtrl(Control.CMD_ACK, 3000, ackOf = Control.CMD_SET_LANGUAGE)
            log("language $code acknowledged")
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            log("set language: no acknowledgement")
        }
    }

    /** Battery level in percent, if the badge reports one (standard Battery Service, read only). */
    suspend fun batteryLevel(): Int? = link.batteryLevel()

    suspend fun badgeInfo(): BadgeInfo {
        sendCtrl(Control.CMD_BADGE_INFO, byteArrayOf(0x01))
        while (true) {
            val f = waitCtrl(Control.CMD_BADGE_INFO_RSP)
            val info = Control.parseBadgeInfo(f.payload) ?: continue
            log("badge info: screen ${info.screenWidth}x${info.screenHeight}, media ${info.mediaWidth}x${info.mediaHeight}, free ${info.freeKib} KiB")
            return info
        }
    }

    suspend fun unbind() {
        sendCtrl(Control.CMD_UNBIND, byteArrayOf(0x01))
        try {
            waitCtrl(Control.CMD_ACK, 5000, ackOf = Control.CMD_UNBIND)
            log("unbind acknowledged")
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            log("unbind: no acknowledgement")
        }
    }

    // ------------------------------------------------------------------ RCSP
    suspend fun authenticate() {
        val (challenge, expected) = auth.challenge()
        log("TX auth challenge ${Bytes.hex(challenge)}")
        link.write(BleLink.RCSP_WRITE, challenge)
        val answer = withTimeout(5000) { authFrames.receive() }
        check(answer.contentEquals(expected)) { "device answer does not match E1: ${Bytes.hex(answer)}" }
        link.write(BleLink.RCSP_WRITE, RcspAuth.OK)
        val devChallenge = withTimeout(5000) { authFrames.receive() }
        link.write(BleLink.RCSP_WRITE, auth.answer(devChallenge))
        val ok = withTimeout(5000) { authFrames.receive() }
        check(ok.contentEquals(RcspAuth.OK)) { "device did not accept our answer: ${Bytes.hex(ok)}" }
        authenticated = true
        log("RCSP authentication OK (both directions)")
    }

    private suspend fun browse(clusters: List<Long>): List<BrowseEntry> {
        val rsp = rcspRequest(Rcsp.OP_FILE_BROWSE, Browse.payload(clusters))
        log("browse path=$clusters: status=${rsp.status}")
        if (rsp.status != 0) return emptyList()
        val entries = mutableListOf<BrowseEntry>()
        withTimeout(6000) {
            while (true) {
                val fr = rcspFrames.receive()
                if (fr.opcode == Rcsp.OP_DATA) entries += Browse.parseEntries(fr.payload)
                else if (fr.opcode == Rcsp.OP_BROWSE_DONE && fr.isCommand) {
                    sendRcsp(Rcsp.response(Rcsp.OP_BROWSE_DONE, fr.seq, fr.payload), "browse-done-ack")
                    break
                }
            }
        }
        return entries
    }

    suspend fun listBag(): List<BrowseEntry> {
        val bag = browse(listOf(0)).firstOrNull { !it.isFile && it.name.equals("BAG", ignoreCase = true) }
            ?: return emptyList<BrowseEntry>().also { log("folder BAG not found") }
        val files = browse(listOf(0, bag.cluster))
        files.forEach { log("  BAG/${it.name} (cluster ${it.cluster}, index ${it.index})") }
        return files
    }

    /**
     * Deletes one file that [listBag] returned, the way the JieLi SDK does it: prepare environment
     * "delete" (0x21 01), then file browse delete (0x1F) by cluster. Returns the device status (0 = ok).
     * Callers must check the listing afterwards; the app only deletes its own test clips.
     */
    suspend fun deleteFile(entry: BrowseEntry): Int {
        require(entry.isFile) { "only files are deleted" }
        val prep = rcspRequest(Rcsp.OP_PREPARE_ENV, byteArrayOf(Rcsp.PREPARE_DELETE.toByte()))
        log("prepare delete: status=${prep.status}")
        if (prep.status != 0) return prep.status ?: -1
        val rsp = rcspRequest(Rcsp.OP_BROWSE_DELETE, Browse.deletePayload(entry.cluster), timeoutMs = 6000)
        log("delete ${entry.name} (cluster ${entry.cluster}): status=${rsp.status}")
        return rsp.status ?: -1
    }

    /** JieLi function command (0x0E), e.g. music "play next"; returns the device status (null = none). */
    suspend fun functionCommand(function: Int, cmd: Int): Int? {
        val rsp = try {
            rcspRequest(Rcsp.OP_FUNCTION, byteArrayOf(function.toByte(), cmd.toByte()))
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            log("function $function/$cmd: no response within 5 s")
            return null
        }
        log("function $function/$cmd: status=${rsp.status} payload=${Bytes.hex(rsp.payload)}")
        return rsp.status
    }

    /** Uploads an MJPEG AVI exactly like the vendor app; returns the file name on the badge. */
    suspend fun upload(data: ByteArray, onProgress: (Int) -> Unit): String {
        require(data.size > 12 && String(data, 0, 4, Charsets.US_ASCII) == "RIFF" && String(data, 8, 4, Charsets.US_ASCII) == "AVI ") { "only AVI files" }
        val info = badgeInfo()
        check(data.size <= info.freeKib * 1024 - 64 * 1024) { "not enough free space on the badge" }
        sendCtrl(Control.CMD_FILE_TYPE, byteArrayOf(Control.FILE_TYPE_BADGE.toByte()))
        waitCtrl(Control.CMD_ACK, 5000, ackOf = Control.CMD_FILE_TYPE)
        log("prepare env: status=${rcspRequest(Rcsp.OP_PREPARE_ENV, byteArrayOf(Rcsp.PREPARE_TRANSFER.toByte())).status}")
        log("dev param: status=${rcspRequest(Rcsp.OP_DEV_PARAM_EXT, Bytes.unhex("000000000201")).status}")
        val crc = Transfer.crc16Xmodem(data)
        val temp = Bytes.hex(ByteArray(4).also { SecureRandom().nextBytes(it) }) + ".tmp"
        val start = rcspRequest(Rcsp.OP_START_LARGE_FILE, Transfer.startPayload(data.size, crc, temp))
        check(start.status == 0) { "start transfer refused: status ${start.status}" }
        val maxChunk = Bytes.u16be(start.payload, 0)
        val name = "v_${System.currentTimeMillis()}.avi"
        log("upload: ${data.size} bytes, crc %04x, chunk $maxChunk, name $name".format(crc))
        val t0 = System.currentTimeMillis()
        var sent = 0L
        while (true) {
            val fr = withTimeout(20_000) { rcspFrames.receive() }
            when {
                fr.opcode == Rcsp.OP_LARGE_FILE_DATA -> {
                    val req = Transfer.parseDataRequest(fr.payload)
                    check(req.op == 0) { "unexpected transfer op ${req.op}" }
                    for (frame in Transfer.dataFrames(data, req.length, req.offset, maxChunk, rcspSeq)) {
                        sendRcsp(frame, "data", quiet = true)
                    }
                    sent += minOf(req.length, data.size - req.offset)
                    onProgress((100 * sent / data.size).toInt())
                }
                fr.opcode == Rcsp.OP_GET_FILE_NAME && fr.isCommand ->
                    sendRcsp(Rcsp.response(Rcsp.OP_GET_FILE_NAME, fr.seq, Transfer.fileNamePayload(name)), "file-name")
                fr.opcode == Rcsp.OP_STOP_LARGE_FILE && fr.isCommand -> {
                    sendRcsp(Rcsp.response(Rcsp.OP_STOP_LARGE_FILE, fr.seq), "stop-ack")
                    val status = if (fr.payload.isNotEmpty()) Bytes.u8(fr.payload, 0) else -1
                    val secs = (System.currentTimeMillis() - t0) / 1000.0
                    log("transfer finished: device status $status, $secs s, %.1f KB/s".format(data.size / 1000.0 / secs))
                    check(status == 0) { "transfer failed with status $status" }
                    return name
                }
            }
        }
    }

    /** Ends the session like the vendor app's "disconnect": unbind, then drop the link. */
    suspend fun close() {
        try {
            if (link.connected) {
                unbind()
                delay(500)
            }
        } finally {
            stop()
            link.disconnect()
        }
    }
}

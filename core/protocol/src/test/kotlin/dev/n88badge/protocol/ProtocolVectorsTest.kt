package dev.n88badge.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Compares the Kotlin code with vectors from a separate reference implementation that was checked against the badge. */
class ProtocolVectorsTest {
    private val vectors = javaClass.getResource("/vectors.txt")!!.readText().lines().filter { it.isNotBlank() }.map { it.split("|") }
    private fun of(kind: String) = vectors.filter { it[0] == kind }.also { assertTrue("no vectors for $kind", it.isNotEmpty()) }
    private fun hex(b: ByteArray) = Bytes.hex(b)

    @Test fun e1() = of("e1").forEach { v ->
        assertEquals(v[4], hex(E1.e1(Bytes.unhex(v[1]), Bytes.unhex(v[2]), Bytes.unhex(v[3]))))
    }

    // RCSP framing with a test key and address; the vendor's values are not part of the repository.
    private val testAuth = RcspAuth.fromHex("00112233445566778899aabbccddeeff", "a1b2c3d4e5f6")

    @Test fun rcspChallenge() = of("rcsp_challenge").forEach { v ->
        val (msg, expected) = testAuth.challenge(Bytes.unhex(v[1]))
        assertEquals(v[2], hex(msg)); assertEquals(v[3], hex(expected))
    }

    @Test fun rcspAnswer() = of("rcsp_answer").forEach { v -> assertEquals(v[2], hex(testAuth.answer(Bytes.unhex(v[1])))) }

    @Test fun crc() = of("crc").forEach { v -> assertEquals(v[2], "%04x".format(Transfer.crc16Xmodem(Bytes.unhex(v[1])))) }

    @Test fun controlFrames() = of("ctrl").forEach { v ->
        val frame = Control.frame(v[1].toInt(), Bytes.unhex(v[2]), v[3].toInt(), v[4] == "1", v[5] == "1")
        assertEquals(v[6], hex(frame))
        val parsed = Control.parse(frame)
        assertEquals(v[1].toInt(), parsed.cmd); assertEquals(v[2], hex(parsed.payload)); assertEquals(v[3].toInt(), parsed.seq)
    }

    @Test fun bindPayload() = of("bind").forEach { v -> assertEquals(v[2], hex(Control.bindPayload(v[1].toLong()))) }

    @Test fun rcspCommands() = of("rcspcmd").forEach { v ->
        assertEquals(v[5], hex(Rcsp.command(v[1].toInt(), v[2].toInt(), Bytes.unhex(v[3]), v[4] == "1")))
    }

    @Test fun rcspResponses() = of("rcsprsp").forEach { v ->
        assertEquals(v[5], hex(Rcsp.response(v[1].toInt(), v[2].toInt(), Bytes.unhex(v[3]), v[4].toInt())))
    }

    /** Synthetic stand-in for a clip; the reference implementation uses the same formula. */
    private val clip = ByteArray(200_000) { i -> ((i * 31) + ((i shr 8) * 7) + 13).toByte() }

    @Test fun dataFrames() {
        of("data").forEach { v ->
            val frames = Transfer.dataFrames(clip, v[2].toInt(), v[1].toInt(), v[3].toInt(), RcspSeq(v[4].toInt()))
            assertEquals(v[5], frames.joinToString(",") { hex(it) })
        }
    }

    @Test fun startAndName() {
        of("start").forEach { v -> assertEquals(v[4], hex(Transfer.startPayload(v[1].toInt(), v[2].toInt(16), v[3]))) }
        of("fname").forEach { v -> assertEquals(v[2], hex(Transfer.fileNamePayload(v[1]))) }
        assertEquals(of("start")[0][2], "%04x".format(Transfer.crc16Xmodem(clip)))
    }

    @Test fun browse() {
        of("browse").forEach { v ->
            val clusters = v[1].split(",").map { it.toLong() }
            assertEquals(v[3], hex(Browse.payload(clusters, type = v[2].toInt())))
        }
        of("delete").forEach { v -> assertEquals(v[3], hex(Browse.deletePayload(v[1].toLong(), last = v[2] == "1"))) }
        of("parse_browse").forEach { v ->
            val got = Browse.parseEntries(Bytes.unhex(v[1])).joinToString(";") { "${it.flags},${it.cluster},${it.index},${it.name}" }
            assertEquals(v[2], got)
        }
    }

    @Test fun badgeInfo() = of("badge_info").forEach { v ->
        val i = Control.parseBadgeInfo(Bytes.unhex(v[1]))!!
        assertEquals(v[2], "${i.screenWidth},${i.screenHeight},${i.mediaWidth},${i.mediaHeight},${i.freeKib}")
    }

    @Test fun streamReassembly() = of("stream").forEach { v ->
        val s = RcspStream()
        val frames = v[1].split(",").flatMap { s.feed(Bytes.unhex(it)) }
        val expected = v[2].split(",")
        assertEquals(expected.size, frames.size)
        assertEquals(Rcsp.parse(Bytes.unhex(expected[0])).toString(), frames[0].toString())
        assertEquals(Rcsp.parse(Bytes.unhex(expected[1])).toString(), frames[1].toString())
        assertEquals(2, frames[1].payload[0].toInt())
    }
}

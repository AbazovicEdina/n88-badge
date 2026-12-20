package dev.n88badge.protocol

import java.security.SecureRandom

/**
 * The Bluetooth E1 authentication function (SAFER+ based, Bluetooth Core Specification, Vol. 2 Part H).
 * Independent implementation, checked against a separate reference implementation.
 */
object E1 {

    private val EXP = IntArray(256)
    private val LOG = IntArray(256)
    private val XOR_IDX = setOf(0, 3, 4, 7, 8, 11, 12, 15)
    private val PERM = intArrayOf(8, 11, 12, 15, 2, 1, 6, 5, 10, 9, 14, 13, 0, 7, 4, 3)
    private val OFF_ADD = mapOf(0 to 233, 2 to 223, 4 to 179, 6 to 149, 9 to 229, 11 to 193, 13 to 167, 15 to 131)
    private val OFF_XOR = mapOf(1 to 229, 3 to 193, 5 to 167, 7 to 131, 8 to 233, 10 to 223, 12 to 179, 14 to 149)

    init {
        var v = 1
        for (i in 0 until 256) {
            EXP[i] = v % 256
            LOG[v % 256] = i
            v = (v * 45) % 257
        }
    }

    private fun keySchedule(key: IntArray): List<IntArray> {
        var reg = IntArray(17) { if (it < 16) key[it] else 0 }
        for (b in key) reg[16] = reg[16] xor b
        val keys = mutableListOf(key.copyOf())
        for (p in 2..17) {
            reg = IntArray(17) { ((reg[it] shl 3) or (reg[it] shr 5)) and 0xFF }
            keys += IntArray(16) { i -> (reg[(p - 1 + i) % 17] + EXP[EXP[(17 * p + i + 1) % 256]]) % 256 }
        }
        return keys
    }

    private fun mix(x: IntArray, k: IntArray, xorFirst: Boolean) =
        IntArray(16) { i -> if ((i in XOR_IDX) == xorFirst) x[i] xor k[i] else (x[i] + k[i]) % 256 }

    private fun linear(input: IntArray): IntArray {
        var x = input
        for (layer in 0 until 4) {
            val y = x.copyOf()
            for (j in 0 until 8) {
                val a = x[2 * j]
                val b = x[2 * j + 1]
                y[2 * j] = (2 * a + b) % 256
                y[2 * j + 1] = (a + b) % 256
            }
            x = y
            if (layer < 3) x = IntArray(16) { x[PERM[it]] }
        }
        return x
    }

    private fun ar(key: IntArray, data: IntArray, prime: Boolean): IntArray {
        val ks = keySchedule(key)
        var x = data.copyOf()
        for (r in 0 until 8) {
            if (prime && r == 2) x = mix(x, data, true)
            x = mix(x, ks[2 * r], true)
            x = IntArray(16) { i -> if (i in XOR_IDX) EXP[x[i]] else LOG[x[i]] }
            x = mix(x, ks[2 * r + 1], false)
            x = linear(x)
        }
        return mix(x, ks[16], true)
    }

    fun e1(key: ByteArray, rand: ByteArray, addr: ByteArray): ByteArray {
        val k = IntArray(16) { key[it].toInt() and 0xFF }
        val r = IntArray(16) { rand[it].toInt() and 0xFF }
        val a = IntArray(6) { addr[it].toInt() and 0xFF }
        var t = ar(k, r, prime = false)
        t = IntArray(16) { t[it] xor r[it] }
        t = IntArray(16) { (t[it] + a[it % 6]) % 256 }
        val k2 = IntArray(16) { i -> OFF_ADD[i]?.let { (k[i] + it) % 256 } ?: (k[i] xor OFF_XOR.getValue(i)) }
        return ar(k2, t, prime = true).map { it.toByte() }.toByteArray()
    }
}

/**
 * RCSP authentication, run in both directions. [key] and [address] are fixed values set by the chip
 * vendor; they are supplied by the build (local `interop.properties`) and are not part of this source.
 */
class RcspAuth(private val key: ByteArray, private val address: ByteArray) {
    init {
        require(key.size == 16) { "key must be 16 bytes" }
        require(address.size == 6) { "address must be 6 bytes" }
    }

    /** Returns (message to send, expected device answer). */
    fun challenge(rand: ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }): Pair<ByteArray, ByteArray> =
        (byteArrayOf(0x00) + rand) to (byteArrayOf(0x01) + E1.e1(key, rand, address))

    fun answer(deviceChallenge: ByteArray): ByteArray {
        require(deviceChallenge.size == 17 && deviceChallenge[0] == 0x00.toByte()) { "unexpected device challenge" }
        return byteArrayOf(0x01) + E1.e1(key, deviceChallenge.copyOfRange(1, 17), address)
    }

    companion object {
        /** Sent after a correct answer, and expected from the device after ours. */
        val OK = byteArrayOf(0x02, 'p'.code.toByte(), 'a'.code.toByte(), 's'.code.toByte(), 's'.code.toByte())

        fun fromHex(key: String, address: String) = RcspAuth(Bytes.unhex(key.trim()), Bytes.unhex(address.trim()))
    }
}

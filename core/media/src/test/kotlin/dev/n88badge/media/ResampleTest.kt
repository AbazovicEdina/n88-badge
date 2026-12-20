package dev.n88badge.media

import kotlin.math.abs
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ResampleTest {
    private fun grey(v: Int) = (0xFF shl 24) or (v shl 16) or (v shl 8) or v

    /** Scales a whole picture given as a function of x and y. */
    private fun scale(w: Int, h: Int, out: Int, alpha: Boolean = false, pixel: (Int, Int) -> Int): IntArray =
        Resample.scale(w, h, alpha, 0.0, 0.0, w.toDouble(), h.toDouble(), out, out) { y, row -> for (x in 0 until w) row[x] = pixel(x, y) }

    @Test fun keepsEveryPixelAtTheSameSize() {
        val picture = IntArray(40 * 40) { (0xFF shl 24) or (it * 7919 and 0xFFFFFF) }
        assertArrayEquals(picture, scale(40, 40, 40) { x, y -> picture[y * 40 + x] })
    }

    @Test fun oneColourStaysThatColour() {
        val c = 0xFF33483D.toInt()
        assertTrue(scale(500, 300, 64) { _, _ -> c }.all { it == c })
        assertTrue(scale(20, 20, 64) { _, _ -> c }.all { it == c })
    }

    /** Thin lines used to vanish or become dotted, depending on where they fell. */
    @Test fun aThinLineStaysWholeAndEquallyBright() {
        val out = scale(1000, 1000, 100) { x, y -> if (abs(x - y / 3 - 300) <= 1) grey(255) else grey(0) }
        val rows = (10 until 90).map { y -> (0 until 100).maxOf { x -> out[y * 100 + x] and 255 } }
        assertTrue("faintest ${rows.min()}, brightest ${rows.max()}", rows.min() > 100)
    }

    /** Fine black and white stripes have half the light of white: grey 188, not 128. */
    @Test fun averagesLightNotCodes() {
        val middle = scale(800, 800, 100) { x, _ -> grey(if (x % 2 == 0) 255 else 0) }[50 * 100 + 50] and 255
        assertEquals(188.0, middle.toDouble(), 3.0)
    }

    @Test fun edgesOfDrawingsGetNoSeam() {
        val dark = 60; val bright = 200
        val out = scale(900, 900, 100) { x, _ -> grey(if (x < 437) dark else bright) }
        assertTrue(out.all { (it and 255) in dark..bright })
        // and the edge stays sharp: at most three pixels between the two colours
        assertTrue((0 until 100).count { (out[50 * 100 + it] and 255) in dark + 2..bright - 2 } <= 3)
    }

    @Test fun aWindowPastTheEdgeRepeatsTheEdge() {
        val out = Resample.scale(10, 10, false, -5.0, 0.0, 20.0, 10.0, 20, 10) { _, row -> for (x in 0 until 10) row[x] = grey(x * 20) }
        assertEquals(grey(0), out[0])
        assertEquals(grey(180), out[19])
        assertEquals(grey(100), out[10])
    }

    /** Videos are scaled on the graphics chip with these weights; its shader has room for nine. */
    @Test fun weightsForVideosKeepTheBrightness() {
        val w = Resample.weights(3)
        assertEquals(9, w.size)
        assertEquals(1f, w[0] + 2 * w.drop(1).sum(), 1e-5f)
        assertEquals(0f, w[3], 1e-6f)  // the filter crosses zero at the next new pixel
    }

    @Test fun transparentPixelsDoNotColourTheirNeighbours() {
        val out = scale(400, 400, 40, alpha = true) { x, _ -> if (x < 203) 0xFFC81E1E.toInt() else 0x0000FF00 }
        for (p in out) if (p ushr 24 > 8) {
            assertTrue((p shr 16 and 255) > 190)
            assertTrue((p shr 8 and 255) < 45)
        }
        assertEquals(0, out[39] ushr 24)
    }
}

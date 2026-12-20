package dev.n88badge.media

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Scales a picture to the size of a badge frame. Android's own scaling looks at four pixels for each new
 * one and skips the rest, which leaves stairs on edges and breaks thin lines when a large photo becomes a
 * small frame. Here every pixel counts (Lanczos filter), and brightness is averaged as light, so fine
 * bright details stay as bright as they are.
 *
 * The filter sharpens a little, which can draw a dark or bright seam along hard edges of drawings and
 * text. So no value may leave the range of the pixels around it.
 */
internal object Resample {
    /** Gives row [y] of the source as non-premultiplied ARGB. */
    fun interface Rows { fun read(y: Int, row: IntArray) }

    private const val LOBES = 3
    private const val STEPS = 1 shl 14

    private val light = FloatArray(256) {
        val c = it / 255f
        if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)
    }
    private val srgb = ByteArray(STEPS + 1) {
        val c = it.toFloat() / STEPS
        (255 * if (c <= 0.0031308f) 12.92f * c else 1.055f * c.pow(1 / 2.4f) - 0.055f).roundToInt().toByte()
    }

    /**
     * Scales the window at ([left], [top]) with the size [w] × [h], in pixels of the [width] × [height]
     * source, to [outWidth] × [outHeight]. The window may lie between pixels; past the source its edge
     * pixels go on. [alpha]: whether the source can be transparent.
     */
    fun scale(
        width: Int, height: Int, alpha: Boolean,
        left: Double, top: Double, w: Double, h: Double, outWidth: Int, outHeight: Int, rows: Rows,
    ): IntArray {
        val channels = if (alpha) 4 else 3
        val ax = Axis(left, w, outWidth, width)
        val ay = Axis(top, h, outHeight, height)
        val firstRow = ay.first.min()
        val rowCount = (0 until outHeight).maxOf { ay.first[it] + ay.weights[it].size } - firstRow

        // across: each needed source row becomes [outWidth] wide
        val mid = Array(channels) { FloatArray(rowCount * outWidth) }
        val argb = IntArray(width)
        val line = Array(channels) { FloatArray(width) }
        for (r in 0 until rowCount) {
            rows.read(firstRow + r, argb)
            for (x in 0 until width) {
                val p = argb[x]
                val a = if (alpha) (p ushr 24) / 255f else 1f
                line[0][x] = light[p shr 16 and 255] * a
                line[1][x] = light[p shr 8 and 255] * a
                line[2][x] = light[p and 255] * a
                if (alpha) line[3][x] = a
            }
            for (c in 0 until channels) {
                val src = line[c]
                val dst = mid[c]
                val at = r * outWidth
                for (x in 0 until outWidth) {
                    val from = ax.first[x]
                    val ws = ax.weights[x]
                    var sum = 0f
                    for (j in ws.indices) sum += ws[j] * src[from + j]
                    var lo = Float.MAX_VALUE
                    var hi = -Float.MAX_VALUE
                    for (j in ax.nearFrom[x]..ax.nearTo[x]) { val v = src[j]; if (v < lo) lo = v; if (v > hi) hi = v }
                    dst[at + x] = sum.coerceIn(lo, hi)
                }
            }
        }

        // down
        val out = IntArray(outWidth * outHeight)
        val sum = Array(channels) { FloatArray(outWidth) }
        val lo = FloatArray(outWidth)
        val hi = FloatArray(outWidth)
        for (y in 0 until outHeight) {
            val ws = ay.weights[y]
            for (c in 0 until channels) {
                val src = mid[c]
                val s = sum[c].also { it.fill(0f) }
                for (j in ws.indices) {
                    val at = (ay.first[y] + j - firstRow) * outWidth
                    val f = ws[j]
                    for (x in 0 until outWidth) s[x] += f * src[at + x]
                }
                lo.fill(Float.MAX_VALUE)
                hi.fill(-Float.MAX_VALUE)
                for (j in ay.nearFrom[y]..ay.nearTo[y]) {
                    val at = (j - firstRow) * outWidth
                    for (x in 0 until outWidth) { val v = src[at + x]; if (v < lo[x]) lo[x] = v; if (v > hi[x]) hi[x] = v }
                }
                for (x in 0 until outWidth) s[x] = s[x].coerceIn(lo[x], hi[x])
            }
            for (x in 0 until outWidth) {
                val a = if (alpha) sum[3][x].coerceIn(0f, 1f) else 1f
                fun code(c: Int) = if (a <= 0f) 0 else srgb[(sum[c][x] / a * STEPS + 0.5f).toInt().coerceIn(0, STEPS)].toInt() and 255
                out[y * outWidth + x] = ((a * 255).roundToInt() shl 24) or (code(0) shl 16) or (code(1) shl 8) or code(2)
            }
        }
        return out
    }

    /**
     * The same filter for exactly [times] times smaller, [times] odd: the weight of the pixel in the middle
     * and of those at distance 1, 2, … on either side.
     */
    fun weights(times: Int): FloatArray {
        val w = DoubleArray(LOBES * times) { lanczos(it.toDouble() / times) }
        val total = w[0] + 2 * w.drop(1).sum()
        return FloatArray(w.size) { (w[it] / total).toFloat() }
    }

    private fun lanczos(x: Double): Double = if (abs(x) >= LOBES) 0.0 else sinc(x) * sinc(x / LOBES)
    private fun sinc(x: Double): Double = if (x == 0.0) 1.0 else sin(PI * x) / (PI * x)

    /** Which source pixels make up each new pixel along one direction, and how much each counts. */
    private class Axis(start: Double, length: Double, out: Int, limit: Int) {
        val first = IntArray(out)
        val weights: Array<FloatArray>
        /** The source pixels right around each new pixel: the range its value may have. */
        val nearFrom = IntArray(out)
        val nearTo = IntArray(out)

        init {
            val step = length / out
            val reach = maxOf(step, 1.0)  // enlarging looks at neighbouring pixels only
            weights = Array(out) { i ->
                val center = start + (i + 0.5) * step - 0.5
                val from = ceil(center - LOBES * reach).toInt()
                val to = floor(center + LOBES * reach).toInt()
                val a = from.coerceIn(0, limit - 1)
                val b = to.coerceIn(0, limit - 1)
                val w = DoubleArray(b - a + 1)
                for (j in from..to) w[j.coerceIn(a, b) - a] += lanczos((j - center) / reach)  // the edge pixel stands for all past it
                val total = w.sum()
                first[i] = a
                nearFrom[i] = ceil(center - reach).toInt().coerceIn(a, b)
                nearTo[i] = floor(center + reach).toInt().coerceIn(a, b)
                FloatArray(w.size) { (w[it] / total).toFloat() }
            }
        }
    }
}

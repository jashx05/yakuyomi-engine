package li.joye.yakuyomi.engine

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Conservative, Android-independent background classifier for a single text ROI.
 * Only pixels bordering the actual stroke mask are sampled; pixels inside it
 * are never considered background. Uncertain areas use the existing AOT model.
 */
internal object AdaptiveRemoval {
    enum class Mode { SOLID, GRADIENT }
    class Plan(val mode: Mode, private val coefficients: Array<DoubleArray>) {
        fun color(x: Int, y: Int, width: Int, height: Int): Int {
            val u = x.toDouble() / (width - 1).coerceAtLeast(1)
            val v = y.toDouble() / (height - 1).coerceAtLeast(1)
            fun component(c: Int): Int {
                val a = coefficients[c]
                return (a[0] + a[1] * u + a[2] * v).roundToInt().coerceIn(0, 255)
            }
            return (0xff shl 24) or (component(0) shl 16) or (component(1) shl 8) or component(2)
        }
    }

    private fun channel(pixel: Int, c: Int): Int = (pixel ushr (16 - 8 * c)) and 255
    private fun selected(pixel: Int) = (pixel and 255) > 127

    fun classify(width: Int, height: Int, pixels: IntArray, mask: IntArray): Plan? {
        if (width < 8 || height < 8 || width.toLong() * height > 2_000_000L ||
            pixels.size != width * height || mask.size != pixels.size) return null
        val samples = ArrayList<Int>()
        var holes = 0
        for (y in 0 until height) for (x in 0 until width) {
            val i = y * width + x
            if (selected(mask[i])) {
                // A clipped stroke, adjacent balloon or image boundary is unsafe.
                if (x == 0 || y == 0 || x == width - 1 || y == height - 1) return null
                holes++
            } else if (x in 1 until width - 1 && y in 1 until height - 1) {
                if (selected(mask[i - 1]) || selected(mask[i + 1]) ||
                    selected(mask[i - width]) || selected(mask[i + width])) {
                    if (pixels[i] ushr 24 != 255) return null
                    samples.add(i)
                }
            }
        }
        if (holes == 0 || samples.size < 32 || holes > pixels.size * 0.6) return null
        val lo = IntArray(3) { 255 }
        val hi = IntArray(3)
        val sums = DoubleArray(3)
        for (i in samples) for (c in 0..2) {
            val a = channel(pixels[i], c)
            lo[c] = minOf(lo[c], a)
            hi[c] = maxOf(hi[c], a)
            sums[c] += a
        }
        if ((0..2).all { hi[it] - lo[it] <= 12 }) {
            return Plan(Mode.SOLID, Array(3) { doubleArrayOf(sums[it] / samples.size, 0.0, 0.0) })
        }

        // Fit a smooth RGB plane only when the boundary is densely supported.
        // Sharp edges, patterns, gradients with large residuals and extrapolation
        // outside the sampled colour range all fall back to AOT.
        if (holes > pixels.size * 0.25 || samples.size < 64) return null
        val matrix = Array(3) { DoubleArray(3) }
        val rhs = Array(3) { DoubleArray(3) }
        fun basis(i: Int) = doubleArrayOf(1.0, (i % width).toDouble() / (width - 1), (i / width).toDouble() / (height - 1))
        for (i in samples) {
            val b = basis(i)
            for (j in 0..2) {
                for (k in 0..2) matrix[j][k] += b[j] * b[k]
                for (c in 0..2) rhs[c][j] += b[j] * channel(pixels[i], c)
            }
        }
        val fit = Array(3) { solve(matrix, rhs[it]) ?: return null }
        for (i in samples) {
            val b = basis(i)
            for (c in 0..2) {
                val predicted = (0..2).sumOf { fit[c][it] * b[it] }
                if (abs(predicted - channel(pixels[i], c)) > 8.0) return null
            }
        }
        for (i in mask.indices) if (selected(mask[i])) {
            val b = basis(i)
            for (c in 0..2) {
                val predicted = (0..2).sumOf { fit[c][it] * b[it] }
                if (predicted < lo[c] - 4.0 || predicted > hi[c] + 4.0) return null
            }
        }
        return Plan(Mode.GRADIENT, fit)
    }

    private fun solve(matrix: Array<DoubleArray>, rhs: DoubleArray): DoubleArray? {
        val a = Array(3) { i -> doubleArrayOf(matrix[i][0], matrix[i][1], matrix[i][2], rhs[i]) }
        for (col in 0..2) {
            val pivot = (col..2).maxByOrNull { abs(a[it][col]) } ?: return null
            if (abs(a[pivot][col]) < 1e-6) return null
            val row = a[col]; a[col] = a[pivot]; a[pivot] = row
            val d = a[col][col]
            for (j in col..3) a[col][j] /= d
            for (i in 0..2) if (i != col) {
                val f = a[i][col]
                for (j in col..3) a[i][j] -= f * a[col][j]
            }
        }
        return DoubleArray(3) { a[it][3] }
    }
}

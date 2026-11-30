package io.github.numanpaf885.zeroframe.core.media

/**
 * 64-bit difference hash (dHash): downscale to 9×8 grayscale with area averaging, then set one bit
 * per pixel that is brighter than its right neighbour. Resized or recompressed copies of a photo
 * land within a few bits of each other; unrelated photos differ in ~32 bits on average.
 */
object PerceptualHash {
    /** Hamming distance at or below which two images count as "similar copies" (tuned in unit tests). */
    const val SIMILAR_THRESHOLD = 10

    /** [argb] is a row-major ARGB_8888 pixel array of [width] × [height]. */
    fun dHash(argb: IntArray, width: Int, height: Int): Long {
        require(width > 0 && height > 0 && argb.size >= width * height)
        val small = downscaleGray(argb, width, height, 9, 8)
        var hash = 0L
        var bit = 0
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                if (small[y * 9 + x] > small[y * 9 + x + 1]) hash = hash or (1L shl bit)
                bit++
            }
        }
        return hash
    }

    fun distance(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

    fun isSimilar(a: Long, b: Long, threshold: Int = SIMILAR_THRESHOLD) = distance(a, b) <= threshold

    /** Area-average downscale to [tw]×[th] luminance values (0–255, as doubles). */
    internal fun downscaleGray(argb: IntArray, width: Int, height: Int, tw: Int, th: Int): DoubleArray {
        val out = DoubleArray(tw * th)
        for (ty in 0 until th) {
            val y0 = ty * height / th
            val y1 = maxOf(y0 + 1, (ty + 1) * height / th)
            for (tx in 0 until tw) {
                val x0 = tx * width / tw
                val x1 = maxOf(x0 + 1, (tx + 1) * width / tw)
                var sum = 0.0
                for (y in y0 until y1) for (x in x0 until x1) sum += luma(argb[y * width + x])
                out[ty * tw + tx] = sum / ((y1 - y0) * (x1 - x0))
            }
        }
        return out
    }

    private fun luma(c: Int): Double =
        0.299 * ((c shr 16) and 0xFF) + 0.587 * ((c shr 8) and 0xFF) + 0.114 * (c and 0xFF)
}

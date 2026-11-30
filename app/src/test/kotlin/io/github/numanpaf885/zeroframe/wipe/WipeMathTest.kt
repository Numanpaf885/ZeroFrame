package io.github.numanpaf885.zeroframe.wipe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WipeMathTest {
    private val mb = 1024L * 1024
    private val gb = 1024 * mb

    @Test
    fun marginIsTheLargerOf500MbOr2Percent() {
        assertEquals(500 * mb, WipeMath.safetyMargin(16 * gb)) // 2% = 327 MB < 500 MB
        assertEquals(512 * mb, WipeMath.safetyMargin(25 * gb)) // 2% = 512 MB > 500 MB
        assertEquals(256 * gb / 100 * 2, WipeMath.safetyMargin(256 * gb)) // 2% ≈ 5.1 GB
        assertTrue(WipeMath.safetyMargin(1 * gb) >= 500 * mb)
    }

    @Test
    fun fillsDownToTheMarginAndNeverBelow() {
        val total = 64 * gb
        val margin = WipeMath.safetyMargin(total)
        assertEquals(10 * gb - margin, WipeMath.bytesToFill(VolumeStats(total, 10 * gb)))
        assertEquals(0, WipeMath.bytesToFill(VolumeStats(total, margin)))
        assertEquals(0, WipeMath.bytesToFill(VolumeStats(total, margin - 1)))
        assertEquals(0, WipeMath.bytesToFill(VolumeStats(total, 0)))
    }

    @Test
    fun testCapLimitsTheTotal() {
        val stats = VolumeStats(64 * gb, 30 * gb)
        assertEquals(50 * mb, WipeMath.bytesToFill(stats, writtenSoFar = 0, cap = 50 * mb))
        assertEquals(20 * mb, WipeMath.bytesToFill(stats, writtenSoFar = 30 * mb, cap = 50 * mb))
        assertEquals(0, WipeMath.bytesToFill(stats, writtenSoFar = 50 * mb, cap = 50 * mb))
    }

    @Test
    fun simulatedFillStopsExactlyAtTheMargin() {
        // Fake volume: free space shrinks as fill data is written in 64 MB chunks.
        val total = 32 * gb
        var free = 3 * gb + 123 * mb
        var written = 0L
        while (true) {
            val n = minOf(64 * mb, WipeMath.bytesToFill(VolumeStats(total, free)))
            if (n <= 0) break
            free -= n
            written += n
        }
        assertEquals(WipeMath.safetyMargin(total), free)
        assertEquals(3 * gb + 123 * mb - WipeMath.safetyMargin(total), written)
    }
}

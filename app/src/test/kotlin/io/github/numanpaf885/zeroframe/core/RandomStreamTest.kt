package io.github.numanpaf885.zeroframe.core

import io.github.numanpaf885.zeroframe.core.crypto.RandomStream
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RandomStreamTest {
    @Test
    fun outputLooksRandomAndNeverRepeatsAcrossInstances() {
        val a = ByteArray(1 shl 16).also { RandomStream().fill(it) }
        val b = ByteArray(1 shl 16).also { RandomStream().fill(it) }
        assertFalse(a.contentEquals(b))
        assertFalse(a.all { it == 0.toByte() })
        // Every byte value shows up, and no value dominates (uniform ≈ 256 each).
        val counts = IntArray(256).also { c -> a.forEach { c[it.toInt() and 0xFF]++ } }
        assertTrue(counts.all { it in 150..400 })
    }

    @Test
    fun consecutiveChunksDiffer() {
        val stream = RandomStream()
        val first = ByteArray(4096).also { stream.fill(it) }
        val second = ByteArray(4096).also { stream.fill(it) }
        assertFalse(first.contentEquals(second))
    }
}

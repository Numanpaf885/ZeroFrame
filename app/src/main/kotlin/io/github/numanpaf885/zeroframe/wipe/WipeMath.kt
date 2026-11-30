package io.github.numanpaf885.zeroframe.wipe

/** Total and currently free bytes of a volume. */
data class VolumeStats(val total: Long, val free: Long)

/**
 * How much the free-space wipe may fill. It always leaves a safety margin free (by default the
 * larger of 500 MB or 2% of the volume) so the device never reaches its low-storage state.
 */
object WipeMath {
    const val MIN_MARGIN = 500L * 1024 * 1024
    const val MARGIN_PERCENT = 2

    fun safetyMargin(total: Long): Long = maxOf(MIN_MARGIN, total / 100 * MARGIN_PERCENT)

    /** Bytes that may still be written now; [cap] (tests) limits the total written so far + now. */
    fun bytesToFill(stats: VolumeStats, writtenSoFar: Long = 0, cap: Long? = null): Long {
        val room = (stats.free - safetyMargin(stats.total)).coerceAtLeast(0)
        return if (cap == null) room else minOf(room, (cap - writtenSoFar).coerceAtLeast(0))
    }
}

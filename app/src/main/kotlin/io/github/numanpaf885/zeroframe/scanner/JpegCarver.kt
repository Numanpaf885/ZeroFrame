package io.github.numanpaf885.zeroframe.scanner

import java.io.InputStream
import java.security.MessageDigest

/** A JPEG found inside a larger file. [sha256] identifies duplicates. */
data class CarvedJpeg(val offset: Long, val length: Long, val width: Int, val height: Int, val sha256: String)

/**
 * Streams through any input looking for JPEG images (FFD8FF … FFD9) without loading it into memory.
 * Each candidate is validated by walking its marker segments (the same bounds check a decoder does):
 * it must have a frame header (SOF) with a size of at least [minSide]×[minSide], a scan (SOS) and an
 * end marker (EOI). Candidates longer than [maxLength] are dropped.
 */
class JpegCarver(private val minSide: Int = 64, private val maxLength: Long = 64L shl 20) {

    fun carve(input: InputStream, onFound: (CarvedJpeg) -> Unit) {
        val src = Source(input)
        var atSoi = false // a previous candidate ended on a new SOI marker: start there
        while (true) {
            if (!atSoi) {
                val b = src.next()
                if (b < 0) return
                if (b != 0xFF) continue
                var b2 = src.next()
                while (b2 == 0xFF) b2 = src.next()
                if (b2 < 0) return
                if (b2 != 0xD8) continue
            }
            atSoi = false
            if (src.peek() != 0xFF) continue
            val start = src.position - 2
            src.startRecording(byteArrayOf(0xFF.toByte(), 0xD8.toByte()))
            val outcome = parseImage(src, start)
            val digest = src.stopRecording()
            when (outcome) {
                is Outcome.Image -> onFound(CarvedJpeg(start, outcome.end - start, outcome.width, outcome.height, digest.toHex()))
                Outcome.NewSoi -> atSoi = true
                Outcome.Invalid -> Unit
            }
        }
    }

    private sealed interface Outcome {
        class Image(val end: Long, val width: Int, val height: Int) : Outcome
        data object Invalid : Outcome
        /** Hit another SOI (e.g. a truncated image followed by a new one). */
        data object NewSoi : Outcome
    }

    /** Walks segments after SOI. Anything that isn't a complete, large-enough JPEG is [Outcome.Invalid]. */
    private fun parseImage(src: Source, start: Long): Outcome {
        var width = 0
        var height = 0
        var sawScan = false
        var pending = -1 // a marker code already read while scanning entropy-coded data
        while (true) {
            if (src.position - start > maxLength) return Outcome.Invalid
            val marker = if (pending >= 0) pending.also { pending = -1 } else {
                if (src.next() != 0xFF) return Outcome.Invalid
                var m = src.next()
                while (m == 0xFF) m = src.next()
                m
            }
            when {
                marker < 0 -> return Outcome.Invalid
                marker == 0xD9 -> return if (sawScan && width >= minSide && height >= minSide) Outcome.Image(src.position, width, height) else Outcome.Invalid
                marker == 0xD8 -> return Outcome.NewSoi
                marker == 0x00 -> return Outcome.Invalid
                marker == 0x01 || marker in 0xD0..0xD7 -> continue
                !isKnownSegment(marker) -> return Outcome.Invalid // random bytes, not a JPEG: give up early
            }
            val hi = src.next()
            val lo = src.next()
            if (hi < 0 || lo < 0) return Outcome.Invalid
            val len = (hi shl 8) or lo
            if (len < 2) return Outcome.Invalid
            if (isStartOfFrame(marker)) {
                if (len < 8) return Outcome.Invalid
                src.next() // sample precision
                height = (src.next() shl 8) or src.next()
                width = (src.next() shl 8) or src.next()
                if (!src.skip(len - 7L)) return Outcome.Invalid
            } else if (!src.skip(len - 2L)) {
                return Outcome.Invalid
            }
            if (marker == 0xDA) {
                sawScan = true
                // Entropy-coded data runs until a marker that isn't stuffing (FF00) or a restart (FFD0–D7).
                while (true) {
                    if (src.position - start > maxLength) return Outcome.Invalid
                    val b = src.next()
                    if (b < 0) return Outcome.Invalid
                    if (b != 0xFF) continue
                    var n = src.next()
                    while (n == 0xFF) n = src.next()
                    if (n < 0) return Outcome.Invalid
                    if (n == 0x00 || n in 0xD0..0xD7) continue
                    pending = n
                    break
                }
            }
        }
    }

    private fun isKnownSegment(m: Int) =
        m in 0xC0..0xCF || m in 0xDA..0xDF || m in 0xE0..0xEF || m in 0xF0..0xFE

    private fun isStartOfFrame(m: Int) = m in 0xC0..0xCF && m != 0xC4 && m != 0xC8 && m != 0xCC

    /** Buffered byte reader with a position counter, one-byte peek and optional SHA-256 recording. */
    private class Source(private val input: InputStream) {
        private val buf = ByteArray(1 shl 16)
        private var len = 0
        private var idx = 0
        var position = 0L
            private set
        private var digest: MessageDigest? = null

        fun next(): Int {
            if (idx >= len && !fill()) return -1
            val b = buf[idx++].toInt() and 0xFF
            position++
            digest?.update(b.toByte())
            return b
        }

        fun peek(): Int {
            if (idx >= len && !fill()) return -1
            return buf[idx].toInt() and 0xFF
        }

        fun skip(count: Long): Boolean {
            var left = count
            while (left > 0) {
                if (idx >= len && !fill()) return false
                val n = minOf(left, (len - idx).toLong()).toInt()
                digest?.update(buf, idx, n)
                idx += n
                position += n
                left -= n
            }
            return true
        }

        fun startRecording(prefix: ByteArray) {
            digest = MessageDigest.getInstance("SHA-256").apply { update(prefix) }
        }

        fun stopRecording(): ByteArray = (digest?.digest() ?: ByteArray(0)).also { digest = null }

        private fun fill(): Boolean {
            len = input.read(buf, 0, buf.size)
            idx = 0
            if (len <= 0) {
                len = 0
                return false
            }
            return true
        }
    }
}

private fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }

package io.github.numanpaf885.zeroframe.core

import io.github.numanpaf885.zeroframe.core.media.PerceptualHash
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.roundToInt
import kotlin.math.floor

class PerceptualHashTest {
    private class Img(val w: Int, val h: Int, val px: IntArray)

    /** A synthetic "photo": a coarse random 7×7 grid, bilinearly upsampled. Deterministic per seed. */
    private fun photo(w: Int, h: Int, seed: Int): Img {
        val r = Random(seed.toLong())
        val g = Array(7) { DoubleArray(7) { r.nextDouble() * 255 } }
        val px = IntArray(w * h) { i ->
            val fx = (i % w).toDouble() / (w - 1) * 6
            val fy = (i / w).toDouble() / (h - 1) * 6
            val x0 = floor(fx).toInt().coerceIn(0, 5)
            val y0 = floor(fy).toInt().coerceIn(0, 5)
            val ax = fx - x0
            val ay = fy - y0
            val v = g[y0][x0] * (1 - ax) * (1 - ay) + g[y0][x0 + 1] * ax * (1 - ay) +
                g[y0 + 1][x0] * (1 - ax) * ay + g[y0 + 1][x0 + 1] * ax * ay
            gray(v.roundToInt().coerceIn(0, 255))
        }
        return Img(w, h, px)
    }

    private fun gray(v: Int) = (0xFF shl 24) or (v shl 16) or (v shl 8) or v

    /** Nearest-neighbour resize (a different algorithm from the hash's area averaging). */
    private fun resize(img: Img, w: Int, h: Int) = Img(w, h, IntArray(w * h) { i ->
        img.px[(i / w) * img.h / h * img.w + (i % w) * img.w / w]
    })

    /** Simulates recompression: small random noise on every pixel. */
    private fun noisy(img: Img, amount: Int, seed: Long) = Random(seed).let { r ->
        Img(img.w, img.h, IntArray(img.px.size) { i -> gray(((img.px[i] and 0xFF) + r.nextInt(2 * amount + 1) - amount).coerceIn(0, 255)) })
    }

    private fun hash(img: Img) = PerceptualHash.dHash(img.px, img.w, img.h)

    @Test
    fun resizedAndRecompressedCopiesMatch() {
        repeat(20) { seed ->
            val original = photo(1600, 1200, seed)
            val h = hash(original)
            listOf(
                resize(original, 800, 600),
                resize(original, 320, 240),
                noisy(resize(original, 1024, 768), 6, seed.toLong()),
            ).forEach { copy ->
                val d = PerceptualHash.distance(h, hash(copy))
                assertTrue("seed $seed: copy distance $d", d <= PerceptualHash.SIMILAR_THRESHOLD)
            }
        }
    }

    @Test
    fun differentImagesDoNotMatch() {
        val hashes = (0 until 40).map { hash(photo(640, 480, 1000 + it)) }
        for (i in hashes.indices) for (j in i + 1 until hashes.size) {
            val d = PerceptualHash.distance(hashes[i], hashes[j])
            assertTrue("images $i/$j distance $d", d > PerceptualHash.SIMILAR_THRESHOLD)
        }
    }
}

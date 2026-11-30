package io.github.numanpaf885.zeroframe.core

import io.github.numanpaf885.zeroframe.core.media.PerceptualHash
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.roundToInt
import kotlin.math.sin

class PerceptualHashTest {
    private class Img(val w: Int, val h: Int, val px: IntArray)

    /** A synthetic "photo": smooth gradients plus blobs, deterministic per seed. */
    private fun photo(w: Int, h: Int, seed: Int): Img {
        val r = Random(seed.toLong())
        val blobs = List(6) { Triple(r.nextDouble(), r.nextDouble(), r.nextDouble() * 0.3 + 0.1) }
        val phase = r.nextDouble() * 6
        val px = IntArray(w * h) { i ->
            val x = (i % w).toDouble() / w
            val y = (i / w).toDouble() / h
            var v = 128 + 60 * sin(phase + x * 5 + y * 3)
            blobs.forEachIndexed { k, (bx, by, rad) ->
                val d = (x - bx) * (x - bx) + (y - by) * (y - by)
                if (d < rad * rad) v += if (k % 2 == 0) 70 else -70
            }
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

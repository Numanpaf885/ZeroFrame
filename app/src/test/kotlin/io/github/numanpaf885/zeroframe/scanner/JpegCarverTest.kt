package io.github.numanpaf885.zeroframe.scanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Random
import javax.imageio.ImageIO

class JpegCarverTest {
    private val random = Random(42)

    private fun jpeg(w: Int, h: Int, seed: Int): ByteArray {
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val r = Random(seed.toLong())
        for (y in 0 until h) for (x in 0 until w) img.setRGB(x, y, (x * 255 / w shl 16) or (y * 255 / h shl 8) or r.nextInt(64))
        return ByteArrayOutputStream().also { ImageIO.write(img, "jpg", it) }.toByteArray()
    }

    /** Filler without 0xFF, so it can't contain accidental markers. */
    private fun filler(n: Int) = ByteArray(n) { random.nextInt(255).toByte() }

    @Test
    fun carvesValidJpegsFromABlob() {
        val big = jpeg(120, 90, 1)
        val small = jpeg(32, 32, 2)
        val wide = jpeg(200, 64, 3)
        val truncated = jpeg(100, 100, 4).let { it.copyOf(it.size - 2) } // no EOI
        val out = ByteArrayOutputStream()
        val offsets = mutableMapOf<String, Int>()
        fun put(name: String?, data: ByteArray) {
            if (name != null) offsets[name] = out.size()
            out.write(data)
        }
        put(null, filler(1000))
        put(null, byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0x02, 0x10)) // false start
        put(null, filler(500))
        put("big", big)
        put(null, filler(300))
        put("small", small)
        put(null, filler(200))
        put("dup", big)
        put(null, filler(100))
        put("trunc", truncated)
        put(null, filler(400))
        put("wide", wide)
        put(null, filler(50))

        val found = mutableListOf<CarvedJpeg>()
        JpegCarver(minSide = 64).carve(ByteArrayInputStream(out.toByteArray())) { found += it }

        assertEquals(listOf(offsets["big"]!!.toLong(), offsets["dup"]!!.toLong(), offsets["wide"]!!.toLong()), found.map { it.offset })
        assertEquals(big.size.toLong(), found[0].length)
        assertEquals(120 to 90, found[0].width to found[0].height)
        assertEquals(wide.size.toLong(), found[2].length)
        assertEquals(200 to 64, found[2].width to found[2].height)
        assertEquals("duplicates share a digest", found[0].sha256, found[1].sha256)
        assertEquals(2, found.map { it.sha256 }.distinct().size)
        // The carved range is exactly the embedded file.
        val blob = out.toByteArray()
        assertTrue(blob.copyOfRange(found[2].offset.toInt(), (found[2].offset + found[2].length).toInt()).contentEquals(wide))
    }

    @Test
    fun respectsMinimumSize() {
        val found = mutableListOf<CarvedJpeg>()
        JpegCarver(minSide = 16).carve(ByteArrayInputStream(filler(64) + jpeg(32, 32, 9) + filler(64))) { found += it }
        assertEquals(1, found.size)
        assertEquals(32 to 32, found[0].width to found[0].height)
    }
}

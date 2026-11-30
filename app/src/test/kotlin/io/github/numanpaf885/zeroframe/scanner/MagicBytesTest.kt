package io.github.numanpaf885.zeroframe.scanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MagicBytesTest {
    private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }
    private fun ascii(s: String) = s.toByteArray(Charsets.US_ASCII)
    private fun header(vararg parts: ByteArray) = parts.fold(ByteArray(0)) { a, b -> a + b }.copyOf(MagicBytes.HEADER_SIZE)
    private fun ftyp(brand: String) = header(bytes(0, 0, 0, 0x18), ascii("ftyp"), ascii(brand))

    @Test
    fun detectsEveryFormatByContent() {
        assertEquals(MediaKind.Jpeg, MagicBytes.detect(header(bytes(0xFF, 0xD8, 0xFF, 0xE0))))
        assertEquals(MediaKind.Png, MagicBytes.detect(header(bytes(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))))
        assertEquals(MediaKind.Gif, MagicBytes.detect(header(ascii("GIF89a"))))
        assertEquals(MediaKind.Gif, MagicBytes.detect(header(ascii("GIF87a"))))
        assertEquals(MediaKind.WebP, MagicBytes.detect(header(ascii("RIFF"), bytes(1, 2, 3, 4), ascii("WEBPVP8 "))))
        val bmp = header(ascii("BM"), ByteArray(12), bytes(40, 0, 0, 0))
        assertEquals(MediaKind.Bmp, MagicBytes.detect(bmp))
        assertEquals(MediaKind.Heif, MagicBytes.detect(ftyp("heic")))
        assertEquals(MediaKind.Heif, MagicBytes.detect(ftyp("mif1")))
        assertEquals(MediaKind.Avif, MagicBytes.detect(ftyp("avif")))
        assertEquals(MediaKind.Mp4, MagicBytes.detect(ftyp("isom")))
        assertEquals(MediaKind.Mp4, MagicBytes.detect(ftyp("mp42")))
        assertEquals(MediaKind.Mov, MagicBytes.detect(ftyp("qt  ")))
        assertEquals(MediaKind.ThreeGp, MagicBytes.detect(ftyp("3gp5")))
        assertEquals(MediaKind.ThreeGp, MagicBytes.detect(ftyp("3g2a")))
    }

    @Test
    fun rejectsLookalikesAndShortInput() {
        assertNull(MagicBytes.detect(header(ascii("BM"), ByteArray(12), bytes(99, 0, 0, 0)))) // "BM" text, not a bitmap
        assertNull(MagicBytes.detect(header(ascii("RIFF"), bytes(1, 2, 3, 4), ascii("WAVE")))) // audio
        assertNull(MagicBytes.detect(ftyp("M4A "))) // audio-only MP4 brand
        assertNull(MagicBytes.detect(header(ascii("%PDF-1.7"))))
        assertNull(MagicBytes.detect(bytes(0xFF, 0xD8)))
        assertNull(MagicBytes.detect(ByteArray(0)))
    }

    @Test
    fun disguisedMeansMissingOrWrongExtension() {
        assertFalse(MagicBytes.isDisguised("IMG_1.JPG", MediaKind.Jpeg))
        assertFalse(MagicBytes.isDisguised("clip.mov", MediaKind.Mov))
        assertTrue(MagicBytes.isDisguised("notes.txt", MediaKind.Jpeg))
        assertTrue(MagicBytes.isDisguised("cache_0001", MediaKind.Png))
        assertTrue(MagicBytes.isDisguised("photo.png", MediaKind.Jpeg))
    }
}

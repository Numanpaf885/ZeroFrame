package io.github.numanpaf885.zeroframe.scanner

/** A media format recognised from its first bytes. */
enum class MediaKind(val mime: String, val extensions: Set<String>, val isVideo: Boolean = false) {
    Jpeg("image/jpeg", setOf("jpg", "jpeg", "jpe", "jfif")),
    Png("image/png", setOf("png")),
    Gif("image/gif", setOf("gif")),
    WebP("image/webp", setOf("webp")),
    Bmp("image/bmp", setOf("bmp", "dib")),
    Heif("image/heif", setOf("heic", "heif", "hif")),
    Avif("image/avif", setOf("avif")),
    Mp4("video/mp4", setOf("mp4", "m4v"), isVideo = true),
    Mov("video/quicktime", setOf("mov", "qt"), isVideo = true),
    ThreeGp("video/3gpp", setOf("3gp", "3gpp", "3g2"), isVideo = true),
    ;

    val defaultExtension: String get() = extensions.first()
}

/** Identifies media by content (magic bytes), never by file name. */
object MagicBytes {
    /** How many leading bytes [detect] needs. */
    const val HEADER_SIZE = 32

    private val heifBrands = setOf("heic", "heix", "hevc", "hevx", "heim", "heis", "hevm", "hevs", "mif1", "msf1")
    private val avifBrands = setOf("avif", "avis")
    private val mp4Brands = setOf("isom", "iso2", "iso3", "iso4", "iso5", "iso6", "mp41", "mp42", "avc1", "dash", "M4V ", "M4VH", "M4VP", "mmp4", "f4v ", "MSNV", "NDAS")

    fun detect(header: ByteArray, length: Int = header.size): MediaKind? {
        val n = minOf(length, header.size)
        fun at(i: Int) = if (i < n) header[i].toInt() and 0xFF else -1
        fun ascii(from: Int, len: Int): String? =
            if (from + len <= n) String(CharArray(len) { at(from + it).toChar() }) else null

        return when {
            at(0) == 0xFF && at(1) == 0xD8 && at(2) == 0xFF -> MediaKind.Jpeg
            n >= 8 && at(0) == 0x89 && ascii(1, 3) == "PNG" && at(4) == 0x0D && at(5) == 0x0A && at(6) == 0x1A && at(7) == 0x0A -> MediaKind.Png
            ascii(0, 6) == "GIF87a" || ascii(0, 6) == "GIF89a" -> MediaKind.Gif
            ascii(0, 4) == "RIFF" && ascii(8, 4) == "WEBP" -> MediaKind.WebP
            ascii(0, 2) == "BM" && isBmpDibHeader(at(14) or (at(15) shl 8) or (at(16) shl 16) or (at(17) shl 24)) -> MediaKind.Bmp
            ascii(4, 4) == "ftyp" -> isoBrand(ascii(8, 4))
            else -> null
        }
    }

    private fun isBmpDibHeader(size: Int) = size in setOf(12, 40, 52, 56, 64, 108, 124)

    private fun isoBrand(brand: String?): MediaKind? = when {
        brand == null -> null
        brand in heifBrands -> MediaKind.Heif
        brand in avifBrands -> MediaKind.Avif
        brand == "qt  " -> MediaKind.Mov
        brand.startsWith("3gp") || brand.startsWith("3g2") || brand.startsWith("3gg") -> MediaKind.ThreeGp
        brand in mp4Brands -> MediaKind.Mp4
        else -> null
    }

    /** True when a file named [name] doesn't carry an extension of its real format [kind]. */
    fun isDisguised(name: String, kind: MediaKind): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext.isEmpty() || ext !in kind.extensions
    }
}

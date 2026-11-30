package io.github.numanpaf885.zeroframe.core.crypto

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Fast cryptographically secure byte stream for overwriting data: the AES-256-CTR keystream of a
 * fresh random key and IV (seeded from [SecureRandom]). No home-made primitives: AES comes from
 * the platform JCA provider. A new instance never repeats another instance's output.
 */
class RandomStream {
    private val cipher: Cipher = Cipher.getInstance("AES/CTR/NoPadding").apply {
        val random = SecureRandom()
        val key = ByteArray(32).also(random::nextBytes)
        val iv = ByteArray(16).also(random::nextBytes)
        init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
    }
    private var zeros = ByteArray(0)

    /** Fills `out[0 until length]` with keystream bytes. */
    fun fill(out: ByteArray, length: Int = out.size) {
        require(length in 0..out.size)
        if (zeros.size < length) zeros = ByteArray(length)
        val written = cipher.update(zeros, 0, length, out, 0)
        check(written == length) { "CTR mode must produce exactly $length bytes, got $written" }
    }
}

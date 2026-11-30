package io.github.numanpaf885.zeroframe.vault

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout
import org.junit.runner.RunWith
import java.io.File
import java.security.GeneralSecurityException
import java.util.Random

/** The vault against the real Android Keystore (TEE on emulators; StrongBox where present). */
@RunWith(AndroidJUnit4::class)
class VaultKeystoreTest {
    @get:Rule
    val timeout: Timeout = Timeout.seconds(300)

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dir = File(context.noBackupFilesDir, "vault-test")
    private val keys = AndroidKeystoreMasterKeys(prefix = "zeroframe_test_") // never the real vault's keys

    @Before
    fun setUp() {
        VaultStore(dir, keys).destroy()
        dir.deleteRecursively()
    }

    @After
    fun tearDown() {
        VaultStore(dir, keys).destroy()
        dir.deleteRecursively()
    }

    private fun data(n: Int, seed: Long) = ByteArray(n).also { Random(seed).nextBytes(it) }

    @Test
    fun roundTripSurvivesReopen() {
        val photo = data(2_500_000, 1)
        val store = VaultStore(dir, keys).apply { open() }
        val entry = store.add(photo.inputStream(), "IMG_0001.jpg", "image/jpeg", 1_700_000_000_000)
        val reopened = VaultStore(dir, keys)
        val e = reopened.open().single()
        assertEquals("IMG_0001.jpg", e.name)
        assertEquals(entry.id, e.id)
        assertTrue(reopened.readAll(e).contentEquals(photo))
        // Seekable decryption (used for video playback) returns the same bytes from any offset.
        reopened.openSeekable(e).use { ch ->
            assertEquals(photo.size.toLong(), ch.size())
            ch.position(1_234_567)
            val buf = java.nio.ByteBuffer.allocate(4096)
            ch.read(buf)
            assertTrue(buf.array().contentEquals(photo.copyOfRange(1_234_567, 1_234_567 + 4096)))
        }
    }

    @Test
    fun flippedByteIsDetected() {
        val store = VaultStore(dir, keys).apply { open() }
        val e = store.add(data(10_000, 2).inputStream(), "a.jpg", "image/jpeg", 0)
        val blob = store.blobFile(e)
        val bytes = blob.readBytes()
        bytes[bytes.size / 2] = (bytes[bytes.size / 2].toInt() xor 0x01).toByte()
        blob.writeBytes(bytes)
        try {
            store.readAll(e)
            fail("tampered ciphertext must not decrypt")
        } catch (expected: Exception) {
        }
    }

    @Test
    fun deleteRotatesMasterKeySoOldIndexCopyIsUnreadable() {
        val store = VaultStore(dir, keys).apply { open() }
        val a = store.add(data(1000, 3).inputStream(), "a.jpg", "image/jpeg", 0)
        val b = store.add(data(1000, 4).inputStream(), "b.jpg", "image/jpeg", 0)
        val savedIndex = store.indexPath.readBytes()
        val aliasesBefore = keys.aliases()
        store.delete(a)
        assertFalse(store.blobFile(a).exists())
        assertTrue("old master key deleted", aliasesBefore.none { it in keys.aliases() })
        try {
            store.decryptIndex(savedIndex)
            fail("a saved copy of the old index must not decrypt")
        } catch (expected: GeneralSecurityException) {
        }
        val reopened = VaultStore(dir, keys)
        assertEquals(listOf(b.id), reopened.open().map { it.id })
        assertTrue(reopened.readAll(reopened.entries().single()).contentEquals(data(1000, 4)))
    }

    @Test
    fun destroyDeletesKeysAndFiles() {
        val store = VaultStore(dir, keys).apply { open() }
        val e = store.add(data(1000, 5).inputStream(), "a.jpg", "image/jpeg", 0)
        val savedIndex = store.indexPath.readBytes()
        store.destroy()
        assertTrue(keys.aliases().isEmpty())
        assertFalse(store.indexPath.exists())
        assertFalse(store.blobFile(e).exists())
        try {
            store.decryptIndex(savedIndex)
            fail()
        } catch (expected: GeneralSecurityException) {
        }
        assertTrue(VaultStore(dir, keys).open().isEmpty())
    }
}

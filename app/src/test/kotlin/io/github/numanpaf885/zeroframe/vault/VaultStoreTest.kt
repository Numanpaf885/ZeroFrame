package io.github.numanpaf885.zeroframe.vault

import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.aead.AeadConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.GeneralSecurityException

/** In-memory stand-in for Android Keystore. */
class FakeMasterKeys : MasterKeys {
    val keys = LinkedHashMap<String, KeysetHandle>()
    private var counter = 0

    init {
        AeadConfig.register()
    }

    override fun create(): String = "k${counter++}".also { keys[it] = KeysetHandle.generateNew(KeyTemplates.get("AES256_GCM")) }

    @Suppress("DEPRECATION")
    override fun aead(alias: String): Aead =
        (keys[alias] ?: throw GeneralSecurityException("no key $alias")).getPrimitive(Aead::class.java)

    override fun delete(alias: String) {
        keys.remove(alias)
    }

    override fun aliases(): List<String> = keys.keys.toList()
}

class VaultStoreTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var dir: File
    private lateinit var keys: FakeMasterKeys

    @Before
    fun setUp() {
        dir = tmp.newFolder("vault")
        keys = FakeMasterKeys()
    }

    private fun store() = VaultStore(dir, keys).also { it.open() }
    private fun bytes(n: Int, seed: Int) = ByteArray(n) { (it * 31 + seed).toByte() }

    @Test
    fun atomicWriteLeavesOldOrNewNeverPartial() {
        val target = File(dir, "f.bin")
        AtomicFiles.write(target, bytes(100, 1))
        // A crash mid-write leaves only a partial temp file: recovery drops it, old content survives.
        AtomicFiles.tmpOf(target).writeBytes(bytes(10, 2))
        AtomicFiles.recover(target)
        assertFalse(AtomicFiles.tmpOf(target).exists())
        assertTrue(target.readBytes().contentEquals(bytes(100, 1)))
        AtomicFiles.write(target, bytes(50, 3))
        assertTrue(target.readBytes().contentEquals(bytes(50, 3)))
    }

    @Test
    fun roundTripAndReopen() {
        val a = bytes(3_000_000, 1) // spans several 1 MB segments
        val store = store()
        val entry = store.add(a.inputStream(), "a.jpg", "image/jpeg", 123L)
        assertTrue(store.readAll(entry).contentEquals(a))
        val reopened = store()
        val e = reopened.entries().single()
        assertEquals("a.jpg", e.name)
        assertEquals("image/jpeg", e.mime)
        assertEquals(123L, e.dateMs)
        assertEquals(a.size.toLong(), e.size)
        assertTrue(reopened.readAll(e).contentEquals(a))
        // Nothing readable on disk: the plaintext name never appears in any file.
        dir.walk().filter { it.isFile }.forEach { assertFalse(String(it.readBytes(), Charsets.ISO_8859_1).contains("a.jpg")) }
    }

    @Test
    fun crashBeforeIndexRenameKeepsEverything() {
        val store = store()
        val a = store.add(bytes(1000, 1).inputStream(), "a", "image/jpeg", 1)
        store.add(bytes(1000, 2).inputStream(), "b", "image/jpeg", 2)
        // Simulate a rotation that created a new key and a temp index, then crashed before the rename.
        keys.create()
        AtomicFiles.tmpOf(store.indexPath).writeBytes(bytes(77, 9))
        val recovered = store()
        assertEquals(listOf("a", "b"), recovered.entries().map { it.name })
        assertEquals(1, keys.aliases().size) // the stray key was removed
        assertTrue(recovered.readAll(recovered.entries().first { it.id == a.id }).contentEquals(bytes(1000, 1)))
    }

    @Test
    fun crashAfterBlobDeleteFinishesTheDelete() {
        val store = store()
        val a = store.add(bytes(1000, 1).inputStream(), "a", "image/jpeg", 1)
        val b = store.add(bytes(1000, 2).inputStream(), "b", "image/jpeg", 2)
        val oldAlias = keys.aliases().single()
        store.blobFile(a).delete() // crashed right after deleting the ciphertext
        val recovered = store()
        assertEquals(listOf(b.id), recovered.entries().map { it.id })
        assertFalse("rotated to a new key", keys.aliases().contains(oldAlias))
        assertTrue(recovered.readAll(recovered.entries().single()).contentEquals(bytes(1000, 2)))
    }

    @Test
    fun deleteRotatesSoOldIndexCopiesAreUseless() {
        val store = store()
        val a = store.add(bytes(1000, 1).inputStream(), "a", "image/jpeg", 1)
        store.add(bytes(1000, 2).inputStream(), "b", "image/jpeg", 2)
        val savedIndex = store.indexPath.readBytes()
        store.delete(a)
        try {
            store.decryptIndex(savedIndex)
            fail("old index must not decrypt after rotation")
        } catch (expected: GeneralSecurityException) {
        }
        assertEquals(listOf("b"), store().entries().map { it.name })
    }

    @Test
    fun tamperedBlobFailsToDecrypt() {
        val store = store()
        val e = store.add(bytes(5000, 1).inputStream(), "a", "image/jpeg", 1)
        val blob = store.blobFile(e)
        val data = blob.readBytes()
        data[data.size / 2] = (data[data.size / 2].toInt() xor 1).toByte()
        blob.writeBytes(data)
        try {
            store.readAll(e)
            fail("a flipped byte must be detected")
        } catch (expected: Exception) {
        }
    }

    @Test
    fun destroyShredsKeysFirst() {
        val store = store()
        store.add(bytes(1000, 1).inputStream(), "a", "image/jpeg", 1)
        val saved = store.indexPath.readBytes()
        store.destroy()
        assertTrue(keys.aliases().isEmpty())
        assertFalse(store.indexPath.exists())
        try {
            store.decryptIndex(saved)
            fail()
        } catch (expected: GeneralSecurityException) {
        }
        assertTrue(store().entries().isEmpty())
    }
}

package io.github.numanpaf885.zeroframe.vault

import com.google.crypto.tink.InsecureSecretKeyAccess
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.StreamingAead
import com.google.crypto.tink.TinkProtoKeysetFormat
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.streamingaead.StreamingAeadConfig
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.channels.SeekableByteChannel
import java.security.GeneralSecurityException
import java.security.SecureRandom

/**
 * The encrypted vault on disk (noBackupFilesDir/vault):
 * - `blobs/<random>`: one ciphertext per item, Tink StreamingAead (AES256_GCM_HKDF_1MB) under the
 *   item's own random key (DEK), with the item id as associated data.
 * - `index.bin`: every DEK plus the item metadata, AEAD-encrypted by a Keystore master key whose alias
 *   is in the (authenticated) header. Plaintext never touches storage.
 *
 * Deleting an item deletes its ciphertext and DEK, then rotates: a new master key re-wraps the
 * remaining DEKs, the new index is written atomically, and only then is the old master key deleted.
 * [open] repairs whatever a crash left behind without losing the remaining items.
 */
class VaultStore(private val dir: File, private val keys: MasterKeys) {
    private val indexFile = File(dir, "index.bin")
    private val blobs = File(dir, "blobs")
    private var alias: String? = null
    private var entries: List<VaultEntry> = emptyList()

    init {
        AeadConfig.register()
        StreamingAeadConfig.register()
    }

    @Synchronized
    fun open(): List<VaultEntry> {
        blobs.mkdirs()
        AtomicFiles.recover(indexFile)
        if (!indexFile.exists()) {
            // Fresh, or destroyed half-way: nothing can be decrypted without an index.
            keys.aliases().forEach(keys::delete)
            blobs.listFiles()?.forEach { it.delete() }
            alias = null
            entries = emptyList()
            return entries
        }
        val (current, list) = decryptIndex(indexFile.readBytes())
        alias = current
        keys.aliases().filter { it != current }.forEach(keys::delete) // keys left by an interrupted rotation
        val referenced = list.map { it.blob }.toSet()
        blobs.listFiles()?.filter { it.name !in referenced }?.forEach { it.delete() } // ciphertext of deleted items
        val present = list.filter { File(blobs, it.blob).exists() }
        entries = present
        if (present.size != list.size) rotate(present) // finish a delete that was interrupted
        return entries
    }

    @Synchronized
    fun entries(): List<VaultEntry> = entries

    /** Encrypts [input] while streaming it to disk; returns the new entry. */
    @Synchronized
    fun add(input: InputStream, name: String, mime: String, dateMs: Long): VaultEntry {
        val handle = KeysetHandle.generateNew(KeyTemplates.get(STREAMING_TEMPLATE))
        val id = randomHex(16)
        val blob = File(blobs.apply { mkdirs() }, randomHex(16))
        val size = try {
            SyncOnClose(FileOutputStream(blob)).let { sink ->
                streaming(handle).newEncryptingStream(sink, id.toByteArray()).use { input.copyTo(it) }
            }
        } catch (e: Exception) {
            blob.delete()
            throw e
        }
        val entry = VaultEntry(
            id = id,
            blob = blob.name,
            keyset = TinkProtoKeysetFormat.serializeKeyset(handle, InsecureSecretKeyAccess.get()),
            name = name,
            mime = mime,
            dateMs = dateMs,
            size = size,
        )
        try {
            writeIndex(entries + entry, alias ?: keys.create().also { alias = it })
        } catch (e: Exception) {
            blob.delete()
            throw e
        }
        entries = entries + entry
        return entry
    }

    fun openStream(entry: VaultEntry): InputStream =
        streaming(entry).newDecryptingStream(FileInputStream(File(blobs, entry.blob)), entry.id.toByteArray())

    fun openSeekable(entry: VaultEntry): SeekableByteChannel =
        streaming(entry).newSeekableDecryptingChannel(FileInputStream(File(blobs, entry.blob)).channel, entry.id.toByteArray())

    /**
     * Decrypts an item fully into memory, straight into one buffer of the exact size from the index
     * (no growing copies, so a large photo fits on low-memory devices). Reading to the end also
     * makes Tink verify the final segment.
     */
    fun readAll(entry: VaultEntry): ByteArray = openStream(entry).use { input ->
        if (entry.size > Int.MAX_VALUE - 8) throw IOException("vault item too large to load")
        val out = ByteArray(entry.size.toInt())
        var offset = 0
        while (offset < out.size) {
            val n = input.read(out, offset, out.size - offset)
            if (n < 0) break
            offset += n
        }
        if (offset != out.size || input.read() != -1) throw IOException("vault item size mismatch")
        out
    }

    /** Deletes the item's ciphertext and DEK, then rotates the master key. */
    @Synchronized
    fun delete(entry: VaultEntry) {
        File(blobs, entry.blob).delete()
        rotate(entries.filter { it.id != entry.id })
    }

    /** Crypto-shred: master keys first (instantly makes every DEK unreadable), then the files. */
    @Synchronized
    fun destroy() {
        keys.aliases().forEach(keys::delete)
        alias = null
        entries = emptyList()
        indexFile.delete()
        AtomicFiles.tmpOf(indexFile).delete()
        blobs.listFiles()?.forEach { it.delete() }
    }

    /** Parses and decrypts index bytes (also used by tests on saved copies). */
    fun decryptIndex(data: ByteArray): Pair<String, List<VaultEntry>> {
        if (data.size < 6 || !data.copyOfRange(0, 4).contentEquals(MAGIC)) throw GeneralSecurityException("not a vault index")
        val aliasLength = ((data[4].toInt() and 0xFF) shl 8) or (data[5].toInt() and 0xFF)
        val headerLength = 6 + aliasLength
        if (data.size <= headerLength) throw GeneralSecurityException("truncated vault index")
        val header = data.copyOfRange(0, headerLength)
        val alias = String(header, 6, aliasLength, Charsets.UTF_8)
        val plain = keys.aead(alias).decrypt(data.copyOfRange(headerLength, data.size), header)
        return alias to VaultIndexCodec.decode(plain)
    }

    val indexPath: File get() = indexFile

    fun blobFile(entry: VaultEntry) = File(blobs, entry.blob)

    private fun rotate(remaining: List<VaultEntry>) {
        val old = alias
        val fresh = keys.create()
        writeIndex(remaining, fresh) // until this rename lands, the old index and key stay valid
        alias = fresh
        entries = remaining
        if (old != null) keys.delete(old)
    }

    private fun writeIndex(list: List<VaultEntry>, alias: String) {
        val aliasBytes = alias.toByteArray(Charsets.UTF_8)
        val header = MAGIC + byteArrayOf((aliasBytes.size shr 8).toByte(), aliasBytes.size.toByte()) + aliasBytes
        val ciphertext = keys.aead(alias).encrypt(VaultIndexCodec.encode(list), header)
        AtomicFiles.write(indexFile, header + ciphertext)
    }

    private fun streaming(entry: VaultEntry) =
        streaming(TinkProtoKeysetFormat.parseKeyset(entry.keyset, InsecureSecretKeyAccess.get()))

    @Suppress("DEPRECATION")
    private fun streaming(handle: KeysetHandle): StreamingAead = handle.getPrimitive(StreamingAead::class.java)

    /** Flushes and fsyncs the file when the encrypting stream closes it. */
    private class SyncOnClose(private val out: FileOutputStream) : FilterOutputStream(out) {
        override fun write(b: ByteArray, off: Int, len: Int) = out.write(b, off, len)

        override fun close() {
            out.flush()
            out.fd.sync()
            out.close()
        }
    }

    private fun randomHex(bytes: Int) = ByteArray(bytes).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }

    companion object {
        const val STREAMING_TEMPLATE = "AES256_GCM_HKDF_1MB"
        private val MAGIC = "ZFV1".toByteArray(Charsets.US_ASCII)
    }
}

/** Thrown to the UI when the vault can't be opened (missing key or tampered index). */
class VaultUnavailableException(cause: Throwable) : IOException(cause)

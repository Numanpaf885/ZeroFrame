package io.github.numanpaf885.zeroframe.vault

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaDataSource
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.channels.SeekableByteChannel
import javax.inject.Inject
import javax.inject.Singleton

/**
 * App-facing vault: the encrypted [VaultStore] plus lock state and in-memory thumbnails.
 * Decrypted data only ever lives in memory; the thumbnail cache is dropped when the vault locks.
 */
@Singleton
class Vault @Inject constructor(@ApplicationContext private val context: Context) {
    private val store = VaultStore(File(context.noBackupFilesDir, "vault"), AndroidKeystoreMasterKeys())
    private val mutex = Mutex()

    private val _unlocked = MutableStateFlow(false)
    val unlocked: StateFlow<Boolean> = _unlocked.asStateFlow()

    private val _entries = MutableStateFlow<List<VaultEntry>>(emptyList())
    val entries: StateFlow<List<VaultEntry>> = _entries.asStateFlow()

    private val thumbnails = LruCache<String, Bitmap>(96)

    /** Called after the user authenticated. */
    suspend fun unlock() = withContext(Dispatchers.IO) {
        mutex.withLock {
            _entries.value = try {
                store.open()
            } catch (e: Exception) {
                throw VaultUnavailableException(e)
            }
            _unlocked.value = true
        }
    }

    fun lock() {
        _unlocked.value = false
        _entries.value = emptyList()
        thumbnails.evictAll()
    }

    /** Streams [uri] through the encryptor; nothing is written in plaintext. */
    suspend fun addFrom(uri: Uri, name: String, mime: String, dateMs: Long): VaultEntry = withContext(Dispatchers.IO) {
        check(_unlocked.value) { "vault is locked" }
        mutex.withLock {
            val input = context.contentResolver.openInputStream(uri) ?: error("can't read $uri")
            input.use { store.add(it, name, mime, dateMs) }.also { _entries.value = store.entries() }
        }
    }

    suspend fun addBytes(bytes: ByteArray, name: String, mime: String, dateMs: Long): VaultEntry = withContext(Dispatchers.IO) {
        check(_unlocked.value) { "vault is locked" }
        mutex.withLock { store.add(ByteArrayInputStream(bytes), name, mime, dateMs).also { _entries.value = store.entries() } }
    }

    suspend fun delete(items: List<VaultEntry>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            items.forEach { store.delete(it); thumbnails.remove(it.id) }
            _entries.value = store.entries()
        }
    }

    /** Crypto-shred everything: Keystore keys first, then the files. */
    suspend fun destroy() = withContext(Dispatchers.IO) {
        mutex.withLock {
            store.destroy()
            thumbnails.evictAll()
            _entries.value = emptyList()
        }
    }

    fun openSeekable(entry: VaultEntry): SeekableByteChannel = store.openSeekable(entry)

    /** Decodes an image (downsampled so its shorter side is about [targetPx]) entirely in memory. */
    suspend fun decodeImage(entry: VaultEntry, targetPx: Int): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = store.readAll(entry)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= targetPx) sample *= 2
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: return@runCatching null
            val rotation = when (ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
            if (rotation == 0) bitmap else Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(rotation.toFloat()) }, true)
        }.getOrNull()
    }

    /** In-memory thumbnail (images decoded small, videos via their first frame). */
    suspend fun thumbnail(entry: VaultEntry): Bitmap? {
        thumbnails.get(entry.id)?.let { return it }
        val bitmap = if (entry.isVideo) videoFrame(entry) else decodeImage(entry, THUMB_PX)
        if (bitmap != null && _unlocked.value) thumbnails.put(entry.id, bitmap)
        return bitmap
    }

    private suspend fun videoFrame(entry: VaultEntry): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val channel = store.openSeekable(entry)
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(ChannelMediaDataSource(channel, entry.size))
                retriever.getFrameAtTime(0)?.let { frame ->
                    val scale = THUMB_PX.toFloat() / minOf(frame.width, frame.height)
                    if (scale < 1f) Bitmap.createScaledBitmap(frame, (frame.width * scale).toInt(), (frame.height * scale).toInt(), true) else frame
                }
            } finally {
                retriever.release()
                channel.close()
            }
        }.getOrNull()
    }

    private companion object {
        const val THUMB_PX = 256
    }
}

/** Feeds MediaMetadataRetriever from a decrypting channel (memory only). */
private class ChannelMediaDataSource(private val channel: SeekableByteChannel, private val size: Long) : MediaDataSource() {
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int = synchronized(channel) {
        if (position >= size) return -1
        channel.position(position)
        val n = channel.read(ByteBuffer.wrap(buffer, offset, size))
        if (n <= 0) -1 else n
    }

    override fun getSize(): Long = size

    override fun close() = channel.close()
}

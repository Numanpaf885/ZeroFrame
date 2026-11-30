package io.github.numanpaf885.zeroframe.vault

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import java.nio.ByteBuffer
import java.nio.channels.SeekableByteChannel

/** Media3 data source that decrypts a vault video on the fly with Tink's seekable channel. */
@UnstableApi
class DecryptingDataSource(private val vault: Vault, private val entry: VaultEntry) : BaseDataSource(false) {
    private var channel: SeekableByteChannel? = null
    private var uri: Uri? = null
    private var remaining = 0L
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        transferInitializing(dataSpec)
        val ch = vault.openSeekable(entry)
        channel = ch
        ch.position(dataSpec.position)
        // Tink's channel can't report its size before the first read; the index knows the plaintext size.
        remaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) dataSpec.length else entry.size - dataSpec.position
        opened = true
        transferStarted(dataSpec)
        return remaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (remaining == 0L) return C.RESULT_END_OF_INPUT
        val ch = channel ?: return C.RESULT_END_OF_INPUT
        val n = ch.read(ByteBuffer.wrap(buffer, offset, minOf(length.toLong(), remaining).toInt()))
        if (n < 0) return C.RESULT_END_OF_INPUT
        remaining -= n
        bytesTransferred(n)
        return n
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        uri = null
        try {
            channel?.close()
        } finally {
            channel = null
            if (opened) {
                opened = false
                transferEnded()
            }
        }
    }

    class Factory(private val vault: Vault, private val entry: VaultEntry) : DataSource.Factory {
        override fun createDataSource(): DataSource = DecryptingDataSource(vault, entry)
    }
}

package io.github.numanpaf885.zeroframe.vault

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

/**
 * One vault item. [keyset] is the item's own data-encryption key (a serialized Tink keyset); it is
 * only ever stored inside the encrypted index. Name, MIME type and date are encrypted the same way.
 */
data class VaultEntry(
    val id: String,
    val blob: String,
    val keyset: ByteArray,
    val name: String,
    val mime: String,
    val dateMs: Long,
    val size: Long,
) {
    val isVideo: Boolean get() = mime.startsWith("video/")

    override fun equals(other: Any?) = other is VaultEntry && other.id == id
    override fun hashCode() = id.hashCode()
}

/** Plaintext (de)serialization of the index. The bytes are encrypted before they reach storage. */
object VaultIndexCodec {
    private const val VERSION = 1

    fun encode(entries: List<VaultEntry>): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.writeInt(VERSION)
            out.writeInt(entries.size)
            for (e in entries) {
                out.writeUTF(e.id)
                out.writeUTF(e.blob)
                out.writeInt(e.keyset.size)
                out.write(e.keyset)
                out.writeUTF(e.name)
                out.writeUTF(e.mime)
                out.writeLong(e.dateMs)
                out.writeLong(e.size)
            }
        }
        return bytes.toByteArray()
    }

    fun decode(data: ByteArray): List<VaultEntry> = DataInputStream(ByteArrayInputStream(data)).use { input ->
        require(input.readInt() == VERSION) { "unknown index version" }
        List(input.readInt()) {
            VaultEntry(
                id = input.readUTF(),
                blob = input.readUTF(),
                keyset = ByteArray(input.readInt()).also(input::readFully),
                name = input.readUTF(),
                mime = input.readUTF(),
                dateMs = input.readLong(),
                size = input.readLong(),
            )
        }
    }
}

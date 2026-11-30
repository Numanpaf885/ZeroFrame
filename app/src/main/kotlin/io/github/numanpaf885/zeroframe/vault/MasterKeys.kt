package io.github.numanpaf885.zeroframe.vault

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.google.crypto.tink.Aead
import com.google.crypto.tink.integration.android.AndroidKeystoreKmsClient
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.KeyGenerator

/** Master keys that wrap the vault index. Production: Android Keystore. Tests: in-memory keys. */
interface MasterKeys {
    /** Creates a new master key and returns its alias. */
    fun create(): String
    /** The AEAD for [alias]; throws if the key no longer exists. */
    fun aead(alias: String): Aead
    fun delete(alias: String)
    /** All master keys this app created (and hasn't deleted). */
    fun aliases(): List<String>
}

/**
 * AES-256-GCM keys inside Android Keystore: generated in StrongBox when the device has one, else in
 * the TEE; never exportable. Encryption goes through Tink's Keystore AEAD wrapper.
 */
class AndroidKeystoreMasterKeys(private val prefix: String = DEFAULT_PREFIX) : MasterKeys {
    /** Whether the most recently created key is StrongBox-backed. */
    @Volatile
    var lastKeyInStrongBox = false
        private set

    override fun create(): String {
        val alias = prefix + ByteArray(8).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        lastKeyInStrongBox = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && runCatching {
            generator.init(spec(alias, strongBox = true))
            generator.generateKey()
        }.isSuccess
        if (!lastKeyInStrongBox) {
            generator.init(spec(alias, strongBox = false))
            generator.generateKey()
        }
        return alias
    }

    private fun spec(alias: String, strongBox: Boolean): KeyGenParameterSpec =
        KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .apply { if (strongBox && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) setIsStrongBoxBacked(true) }
            .build()

    override fun aead(alias: String): Aead = AndroidKeystoreKmsClient().getAead(AndroidKeystoreKmsClient.PREFIX + alias)

    override fun delete(alias: String) {
        keyStore().deleteEntry(alias)
    }

    override fun aliases(): List<String> = keyStore().aliases().toList().filter { it.startsWith(prefix) }

    private fun keyStore() = KeyStore.getInstance(KEYSTORE).apply { load(null) }

    companion object {
        private const val KEYSTORE = "AndroidKeyStore"
        const val DEFAULT_PREFIX = "zeroframe_vault_"
    }
}

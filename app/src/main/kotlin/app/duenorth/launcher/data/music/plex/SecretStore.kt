package app.duenorth.launcher.data.music.plex

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Keeps one small secret (your Plex sign-in token) encrypted on disk.
 *
 * The encryption key lives in the Android Keystore: hardware-backed on a
 * Pixel, and it can never be copied out of the phone, not even by us. The
 * token file is useless without it (and it's excluded from backups, since
 * it's in noBackupFilesDir).
 *
 *   token ──AES-GCM(key in Keystore)──▶ files/no_backup/plex-token
 *
 * (Jetpack's EncryptedSharedPreferences did this before it was deprecated;
 * this is the same idea in a few lines.)
 */
class SecretStore(context: Context, name: String) {
    private val file = File(context.noBackupFilesDir, name)
    private val alias = "duenorth.$name"

    fun read(): String? = runCatching {
        val bytes = Base64.decode(file.readText(), Base64.NO_WRAP)
        val iv = bytes.copyOfRange(0, IV_BYTES)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, iv))
        cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES).decodeToString()
    }.getOrNull()

    fun write(secret: String) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key()) // the Keystore picks a fresh random IV each time
        val sealed = cipher.iv + cipher.doFinal(secret.toByteArray())
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(Base64.encodeToString(sealed, Base64.NO_WRAP))
        tmp.renameTo(file)
    }

    fun clear() {
        file.delete()
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}

package io.projectmagnest.auth.store

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.withContext
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import io.projectmagnest.libcommon.coroutines.DispatcherProvider
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.logging.logTag

/**
 * [SecureStore] with AES-256/GCM under an **Android Keystore** key: generated on the device, never exported, never derived from
 * anything in the APK. Each value is stored as Base64 `[iv | ciphertext+tag]` in a dedicated SharedPreferences file. The entry's
 * key is authenticated with the value, so a value copied to another entry does not decrypt.
 *
 * Hand-written on purpose instead of `EncryptedSharedPreferences`, which is deprecated and hard to control when a key is lost: the
 * whole cryptography is the two functions below, and every failure degrades to "no value".
 *
 * [PREFS_FILE_NAME] MUST stay excluded from backup and device transfer (`androidApp/src/main/res/xml/backup_rules.xml` and
 * `data_extraction_rules.xml`): the Keystore key does not travel, so a restored copy can never be decrypted.
 */
@Inject
@ContributesBinding(AppScope::class)
class KeystoreSecureStore internal constructor(
    private val context: Context,
    private val dispatchers: DispatcherProvider,
) : SecureStore {

    private val logTag = logTag()

    private val prefs get() = context.getSharedPreferences(PREFS_FILE_NAME, Context.MODE_PRIVATE)

    override suspend fun read(key: String): String? = withContext(dispatchers.io) {
        prefs.getString(key, null)?.let { stored -> orNull("read") { decrypt(key, stored) } }
    }

    // `commit = true` on purpose (this is the IO dispatcher): the value must be on disk before the caller goes on. `apply()` could
    // lose it if the process dies right after sign-in.
    override suspend fun write(key: String, value: String) = withContext(dispatchers.io) {
        val encrypted = orNull("write") { encrypt(key, value) }
        prefs.edit(commit = true) { if (encrypted != null) putString(key, encrypted) else remove(key) }
    }

    override suspend fun delete(key: String) = withContext(dispatchers.io) {
        prefs.edit(commit = true) { remove(key) }
    }

    /** A lost or invalidated key, damaged data, or a Keystore that is broken on this device: reported, never thrown. */
    private fun <T> orNull(what: String, block: () -> T): T? = try {
        block()
    } catch (e: GeneralSecurityException) {
        null.also { Reporter.warn("secure store: $what failed", exception = e, where = logTag) }
    } catch (e: ProviderException) {
        // Some Keystore implementations report a broken key this way instead of a checked exception.
        null.also { Reporter.warn("secure store: $what failed", exception = e, where = logTag) }
    } catch (e: IOException) {
        null.also { Reporter.warn("secure store: $what failed", exception = e, where = logTag) }
    } catch (e: IllegalArgumentException) {
        // Not Base64, or too short to hold an IV.
        null.also { Reporter.warn("secure store: $what failed", exception = e, where = logTag) }
    }

    private fun encrypt(key: String, plaintext: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, masterKey())
        cipher.updateAAD(key.encodeToByteArray())
        val ciphertext = cipher.doFinal(plaintext.encodeToByteArray())
        return Base64.encodeToString(cipher.iv + ciphertext, Base64.NO_WRAP)
    }

    private fun decrypt(key: String, encoded: String): String {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        require(combined.size > GCM_IV_LENGTH) { "ciphertext too short" }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, masterKey(), GCMParameterSpec(GCM_TAG_LENGTH_BITS, combined, 0, GCM_IV_LENGTH))
        cipher.updateAAD(key.encodeToByteArray())
        return cipher.doFinal(combined, GCM_IV_LENGTH, combined.size - GCM_IV_LENGTH).decodeToString()
    }

    private fun masterKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    internal companion object {
        /** Keep in sync with the backup exclusions in `androidApp/src/main/res/xml/`. */
        const val PREFS_FILE_NAME = "auth_secure_prefs"

        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "session_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_LENGTH_BITS = 128
    }
}

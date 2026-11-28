package dev.sito8943.focushabit.core.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.serialization.json.Json

/**
 * Session encrypted with AES-256-GCM under a key that lives in the
 * AndroidKeyStore and never leaves it; SharedPreferences only hold the IV and
 * the ciphertext. Ported from SitoNotas (originally SitoChat).
 */
class AndroidKeystoreSessionStore(
    context: Context,
    private val json: Json,
) : SessionStore {

    private val preferences = context.applicationContext
        .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    override fun loginAnswered(): Boolean = preferences.getBoolean(KEY_LOGIN_ANSWERED, false)

    override fun markLoginAnswered() {
        preferences.edit().putBoolean(KEY_LOGIN_ANSWERED, true).apply()
    }

    override fun load(): SessionLoadResult {
        val iv = preferences.getString(KEY_INITIALIZATION_VECTOR, null)
        val ciphertext = preferences.getString(KEY_CIPHERTEXT, null)

        if (iv == null && ciphertext == null) return SessionLoadResult.Missing
        if (iv == null || ciphertext == null) {
            // Half-written: not recoverable, clean up and go on.
            clear()
            return SessionLoadResult.Unreadable
        }

        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                getOrCreateSecretKey(),
                GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv.decodeBase64()),
            )
            val plaintext = cipher.doFinal(ciphertext.decodeBase64())
            SessionLoadResult.Loaded(
                json.decodeFromString<AuthSession>(String(plaintext, StandardCharsets.UTF_8)),
            )
        }.getOrElse {
            // The Keystore key can be invalidated (new screen lock, restored
            // device). Not an error to show: drop the session, ask to sign in.
            clear()
            deleteSecretKey()
            SessionLoadResult.Unreadable
        }
    }

    override fun save(session: AuthSession) {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        }
        val ciphertext = cipher.doFinal(json.encodeToString(session).toByteArray(StandardCharsets.UTF_8))

        // commit(), not apply(): a half-written session if the process dies
        // right after would lock her out.
        val persisted = preferences.edit()
            .putString(KEY_INITIALIZATION_VECTOR, cipher.iv.encodeBase64())
            .putString(KEY_CIPHERTEXT, ciphertext.encodeBase64())
            .commit()
        check(persisted) { "Could not persist the encrypted session." }
    }

    /**
     * Also forgets that the sign-in screen was answered: signing out has to
     * lead back there, and so does an invalidated Keystore key.
     */
    override fun clear() {
        preferences.edit()
            .remove(KEY_INITIALIZATION_VECTOR)
            .remove(KEY_CIPHERTEXT)
            .remove(KEY_LOGIN_ANSWERED)
            .apply()
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            .apply {
                init(
                    KeyGenParameterSpec.Builder(
                        KEY_ALIAS,
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                    )
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(KEY_SIZE_BITS)
                        .build(),
                )
            }
            .generateKey()
    }

    private fun deleteSecretKey() {
        runCatching {
            KeyStore.getInstance(KEYSTORE_PROVIDER).apply {
                load(null)
                deleteEntry(KEY_ALIAS)
            }
        }
    }

    private fun ByteArray.encodeBase64(): String = Base64.encodeToString(this, Base64.NO_WRAP)

    private fun String.decodeBase64(): ByteArray = Base64.decode(this, Base64.NO_WRAP)

    private companion object {
        const val PREFERENCES_NAME = "focushabit.encrypted_session"
        const val KEY_INITIALIZATION_VECTOR = "initialization_vector"
        const val KEY_CIPHERTEXT = "ciphertext"

        /**
         * Not encrypted on purpose: a navigation flag, not a secret, and it has
         * to survive an invalidated Keystore key.
         */
        const val KEY_LOGIN_ANSWERED = "login_answered"
        const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        const val KEY_ALIAS = "focushabit.session"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_SIZE_BITS = 256
        const val GCM_TAG_LENGTH_BITS = 128
    }
}

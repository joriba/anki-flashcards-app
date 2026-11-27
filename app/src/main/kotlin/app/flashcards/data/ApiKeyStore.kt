package app.flashcards.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The user's AI API key. Never part of backups or exports. */
interface ApiKeyStore {
  /** Whether a key is saved (the key itself is only read when calling the AI). */
  val hasKey: StateFlow<Boolean>

  fun get(): String?

  /** Saves [key]; null or blank removes it. */
  fun set(key: String?)
}

/**
 * Keeps the key encrypted with an AES key from the Android Keystore (it never leaves the
 * secure hardware). If the stored key can't be decrypted (e.g. restored onto another phone),
 * it counts as not set.
 */
class KeystoreApiKeyStore(context: Context) : ApiKeyStore {
  private val prefs = context.getSharedPreferences("secrets", Context.MODE_PRIVATE)
  private val _hasKey = MutableStateFlow(get() != null)
  override val hasKey: StateFlow<Boolean> = _hasKey.asStateFlow()

  override fun get(): String? {
    val stored = prefs.getString(PREF, null) ?: return null
    return runCatching {
        val bytes = Base64.decode(stored, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, bytes, 0, IV_SIZE))
        String(cipher.doFinal(bytes, IV_SIZE, bytes.size - IV_SIZE), Charsets.UTF_8)
      }
      .getOrNull()
  }

  override fun set(key: String?) {
    val k = key?.trim()
    if (k.isNullOrEmpty()) {
      prefs.edit().remove(PREF).apply()
    } else {
      val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, secretKey()) }
      val sealed = cipher.iv + cipher.doFinal(k.toByteArray(Charsets.UTF_8))
      prefs.edit().putString(PREF, Base64.encodeToString(sealed, Base64.NO_WRAP)).apply()
    }
    _hasKey.value = !k.isNullOrEmpty()
  }

  private fun secretKey(): SecretKey {
    val ks = KeyStore.getInstance(KEYSTORE).apply { load(null) }
    (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
    return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
      .apply {
        init(
          KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()
        )
      }
      .generateKey()
  }

  private companion object {
    const val KEYSTORE = "AndroidKeyStore"
    const val ALIAS = "ai_api_key"
    const val PREF = "ai_api_key"
    const val TRANSFORMATION = "AES/GCM/NoPadding"
    const val IV_SIZE = 12
  }
}

/** For tests and previews. */
class InMemoryApiKeyStore(initial: String? = null) : ApiKeyStore {
  private var key: String? = initial
  private val _hasKey = MutableStateFlow(initial != null)
  override val hasKey: StateFlow<Boolean> = _hasKey.asStateFlow()

  override fun get(): String? = key

  override fun set(key: String?) {
    this.key = key?.trim()?.ifEmpty { null }
    _hasKey.value = this.key != null
  }
}

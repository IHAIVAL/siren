package com.oneuibook.siren.next

import android.content.SharedPreferences
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Tokens, cookies and API keys the user enters (CLAUDE.md "비밀값"): AES-256-GCM with a key in the Android Keystore,
 * stored in SharedPreferences as `enc:v1:` + Base64(IV ‖ ciphertext).
 *
 * Same scheme as the old app's SecureVault, with two differences for the new package:
 *  - nothing is ever written in plain text: if the Keystore cannot encrypt, [put] stores nothing and returns false
 *    (the old app fell back to plain text);
 *  - no migration of old plain-text values (the new package starts empty; the user signs in once, user 12-05).
 */
object SecureVault {
    private const val KEY_ALIAS = "siren_next_vault_v1"
    private const val PREFIX = "enc:v1:"
    private const val GCM_TAG_BITS = 128
    private const val IV_LEN = 12

    /** Robolectric has no AndroidKeyStore provider: tests get an in-memory key instead (never on a device). */
    private var testFallbackKey: SecretKey? = null

    /** Encrypted value last seen to decrypt, per prefs file and key, so [has] does not decrypt on every frame. */
    private val hasOk = HashMap<String, String>()

    /** Stores [plaintext] encrypted; null or empty removes the key. False when it could not be encrypted (nothing stored). */
    @JvmStatic
    fun put(prefs: SharedPreferences, key: String, plaintext: String?): Boolean {
        if (plaintext.isNullOrEmpty()) {
            prefs.edit().remove(key).apply()
            return true
        }
        val enc = encrypt(plaintext) ?: return false
        prefs.edit().putString(key, enc).apply()
        return true
    }

    /** The decrypted value, or null when missing, not encrypted, or not decryptable. */
    @JvmStatic
    fun get(prefs: SharedPreferences, key: String): String? {
        val raw = prefs.getString(key, null) ?: return null
        return if (raw.startsWith(PREFIX)) decrypt(raw) else null
    }

    @JvmStatic
    fun has(prefs: SharedPreferences, key: String): Boolean {
        val raw = prefs.getString(key, null)
        if (raw.isNullOrEmpty() || !raw.startsWith(PREFIX)) return false
        val slot = "${System.identityHashCode(prefs)}:$key"
        synchronized(hasOk) { if (hasOk[slot] == raw) return true }
        val ok = !decrypt(raw).isNullOrEmpty()
        if (ok) synchronized(hasOk) { hasOk[slot] = raw }
        return ok
    }

    @JvmStatic
    fun remove(prefs: SharedPreferences, key: String) {
        prefs.edit().remove(key).apply()
    }

    @JvmStatic
    fun isEncryptedValue(raw: String?): Boolean = raw != null && raw.startsWith(PREFIX) && raw.length > PREFIX.length + 16

    @Synchronized
    private fun key(): SecretKey? = try {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey ?: run {
            val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            kg.init(
                KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .setRandomizedEncryptionRequired(true)
                    .build()
            )
            kg.generateKey()
        }
    } catch (t: Throwable) {
        if (Build.FINGERPRINT == "robolectric") {
            testFallbackKey ?: KeyGenerator.getInstance("AES").apply { init(256) }.generateKey().also { testFallbackKey = it }
        } else null
    }

    private fun encrypt(plaintext: String): String? = try {
        val k = key() ?: return null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, k)
        val iv = cipher.iv
        if (iv == null || iv.size != IV_LEN) return null
        val ct = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        PREFIX + Base64.encodeToString(iv + ct, Base64.NO_WRAP)
    } catch (t: Throwable) {
        null
    }

    private fun decrypt(encoded: String): String? = try {
        val k = key() ?: return null
        val all = Base64.decode(encoded.substring(PREFIX.length), Base64.NO_WRAP)
        if (all.size <= IV_LEN) return null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(GCM_TAG_BITS, all, 0, IV_LEN))
        String(cipher.doFinal(all, IV_LEN, all.size - IV_LEN), Charsets.UTF_8)
    } catch (t: Throwable) {
        null
    }
}

package com.oneuibook.siren.next

import android.content.SharedPreferences

/**
 * The user's keys and tokens on the PC: only ever kept sealed. The PC app gives the [Seal] (Windows' own per-user
 * protection, DPAPI); while there is none nothing is written and nothing is read, so a secret can not lie there in the open.
 */
object SecureVault {
    interface Seal {
        /** [plain] sealed for this user on this computer, as text; null when it could not be. */
        fun seal(plain: String): String?
        /** What [seal] gave, open again; null when it is not this user's or was changed. */
        fun open(sealed: String): String?
    }

    @Volatile var seal: Seal? = null
    private const val PREFIX = "pc1:"

    /** Keeps [plaintext] sealed, or takes it off when it is empty; false when it could not be sealed (the old value then goes). */
    fun put(prefs: SharedPreferences, key: String, plaintext: String?): Boolean {
        if (plaintext.isNullOrEmpty()) { remove(prefs, key); return true }
        val s = runCatching { seal?.seal(plaintext) }.getOrNull()
        if (s == null) { remove(prefs, key); return false }
        prefs.edit().putString(key, PREFIX + s).apply()
        return true
    }

    fun get(prefs: SharedPreferences, key: String): String? {
        val raw = prefs.getString(key, null)?.takeIf(::isEncryptedValue) ?: return null
        return runCatching { seal?.open(raw.substring(PREFIX.length)) }.getOrNull()
    }

    fun has(prefs: SharedPreferences, key: String): Boolean = isEncryptedValue(prefs.getString(key, null))

    fun remove(prefs: SharedPreferences, key: String) { prefs.edit().remove(key).apply() }

    fun isEncryptedValue(raw: String?): Boolean = raw != null && raw.startsWith(PREFIX) && raw.length > PREFIX.length
}

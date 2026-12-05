package com.oneuibook.siren.next

import android.content.Context
import org.robolectric.RuntimeEnvironment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SecureVaultTest {
    private val prefs = (RuntimeEnvironment.getApplication() as Context).getSharedPreferences("vault_test", Context.MODE_PRIVATE)

    @Test fun roundTripStoresOnlyCiphertext() {
        assertTrue(SecureVault.put(prefs, "token", "secret-123"))
        val raw = prefs.getString("token", null)!!
        assertTrue(SecureVault.isEncryptedValue(raw))
        assertFalse(raw.contains("secret-123"))
        assertEquals("secret-123", SecureVault.get(prefs, "token"))
        assertTrue(SecureVault.has(prefs, "token"))
    }

    @Test fun sameValueEncryptsDifferentlyEachTime() {
        SecureVault.put(prefs, "a", "same")
        val first = prefs.getString("a", null)
        SecureVault.put(prefs, "a", "same")
        assertFalse(first == prefs.getString("a", null))
    }

    @Test fun plainTextValuesAreNotTrusted() {
        prefs.edit().putString("legacy", "plain").apply()
        assertNull(SecureVault.get(prefs, "legacy"))
        assertFalse(SecureVault.has(prefs, "legacy"))
        assertEquals("plain", prefs.getString("legacy", null)) // left alone, never re-encrypted
    }

    @Test fun tamperedValueDoesNotDecrypt() {
        SecureVault.put(prefs, "t", "value")
        val raw = prefs.getString("t", null)!!
        val chars = raw.toCharArray()
        val i = chars.size - 3
        chars[i] = if (chars[i] == 'A') 'B' else 'A'
        val flipped = String(chars)
        prefs.edit().putString("t", flipped).apply()
        assertNull(SecureVault.get(prefs, "t"))
        assertFalse(SecureVault.has(prefs, "t"))
    }

    @Test fun emptyOrNullRemoves() {
        SecureVault.put(prefs, "k", "v")
        assertTrue(SecureVault.put(prefs, "k", ""))
        assertFalse(prefs.contains("k"))
        SecureVault.put(prefs, "k", "v")
        SecureVault.remove(prefs, "k")
        assertFalse(SecureVault.has(prefs, "k"))
    }
}

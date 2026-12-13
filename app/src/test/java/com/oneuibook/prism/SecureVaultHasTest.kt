package com.oneuibook.prism

import android.content.Context
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** SecureVault.has remembers only that a stored value decrypts: a removed, changed or broken value is checked again. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SecureVaultHasTest {
    @Test fun hasFollowsTheStoredValue() {
        val p = RuntimeEnvironment.getApplication().getSharedPreferences("vault_has_test", Context.MODE_PRIVATE)
        p.edit().clear().commit()
        assertFalse(SecureVault.has(p, "t"))
        SecureVault.put(p, "t", "secret-1")
        assertTrue(SecureVault.has(p, "t"))
        assertTrue("asked again", SecureVault.has(p, "t"))
        SecureVault.remove(p, "t")
        assertFalse("removed", SecureVault.has(p, "t"))
        SecureVault.put(p, "t", "secret-2")
        assertTrue("stored again", SecureVault.has(p, "t"))
        p.edit().putString("t", "enc:v1:" + "A".repeat(40)).commit()
        assertFalse("a value that does not decrypt", SecureVault.has(p, "t"))
    }
}

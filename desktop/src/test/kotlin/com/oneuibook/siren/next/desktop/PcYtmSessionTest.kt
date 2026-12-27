package com.oneuibook.siren.next.desktop

import android.content.Context
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.ytm.YtmSessionCases
import org.junit.After
import org.junit.Rule
import org.junit.rules.TemporaryFolder

/** The account's session on the PC. */
class PcYtmSessionTest : YtmSessionCases() {
    @get:Rule val tmp = TemporaryFolder()
    private val was = SecureVault.seal

    override fun prefs() = Libraries.find().let {
        SecureVault.seal = object : SecureVault.Seal { override fun seal(plain: String) = plain; override fun open(sealed: String) = sealed }
        Context(tmp.root).getSharedPreferences("s", 0)
    }

    @After fun unseal() { SecureVault.seal = was }
}

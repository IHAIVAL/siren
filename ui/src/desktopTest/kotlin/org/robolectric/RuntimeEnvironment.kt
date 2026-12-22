package org.robolectric

import android.content.Context
import java.nio.file.Files

/** The app the phone's tests ask Robolectric for: an empty folder of its own. */
object RuntimeEnvironment {
    private val app by lazy { object : Context(Files.createTempDirectory("siren-ui-test").toFile()) {} }
    init {
        // (no Windows here to seal a made-up token: turned round, for the tests alone)
        com.oneuibook.siren.next.SecureVault.seal = object : com.oneuibook.siren.next.SecureVault.Seal {
            override fun seal(plain: String) = plain.reversed()
            override fun open(sealed: String) = sealed.reversed()
        }
    }
    fun getApplication(): Context = app
}

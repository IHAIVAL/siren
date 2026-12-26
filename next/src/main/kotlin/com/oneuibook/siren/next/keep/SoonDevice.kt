package com.oneuibook.siren.next.keep

import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.ArtistMotion
import com.oneuibook.siren.next.settings.Looks

/** What [ArtistSoon] asks of the phone; the PC's answers are in ui/src/desktopMain under the same name. */
object SoonDevice {
    /** The tests' app and the emulator checks' build ask no one outside. */
    val OFF: Boolean = com.oneuibook.siren.next.ci.Ci.on || "robolectric" == android.os.Build.FINGERPRINT

    fun allowed(app: SirenApp): Boolean {
        val cm = app.getSystemService(android.net.ConnectivityManager::class.java)
        return ArtistMotion.wanted(Looks.canvas, cm?.activeNetwork != null, cm?.isActiveNetworkMetered != false)
    }

    fun density(app: SirenApp): Float = app.resources.displayMetrics.density
}

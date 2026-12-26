package com.oneuibook.siren.next.keep

import android.net.ConnectivityManager
import com.oneuibook.siren.next.SirenApp

/** What [ArtistSoon] asks of the PC (the phone's answers: next/…/keep/SoonDevice.kt). */
object SoonDevice {
    /** Until the app says otherwise: no test asks anyone outside. */
    const val OFF = true

    /** Nothing is paid by the byte here, so Canvas's setting, the phone's rule for its network, says nothing. */
    @Suppress("UNUSED_PARAMETER") fun allowed(app: SirenApp): Boolean = ConnectivityManager.activeNetwork != null

    /** How large the window's screen is drawn; set by the app. */
    @Volatile var scale = 1f
    @Suppress("UNUSED_PARAMETER") fun density(app: SirenApp): Float = scale
}

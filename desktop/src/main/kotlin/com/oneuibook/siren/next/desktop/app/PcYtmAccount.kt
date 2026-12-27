package com.oneuibook.siren.next.desktop.app

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.YtmLibraryPages
import com.oneuibook.siren.next.desktop.Pc
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.PcYtm
import com.oneuibook.siren.next.desktop.SongComing
import com.oneuibook.siren.next.desktop.SongWhy
import com.oneuibook.siren.next.desktop.main
import com.oneuibook.siren.next.desktop.meter.Meter
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmItx
import com.oneuibook.siren.next.ytm.YtmSession
import com.oneuibook.siren.next.ytm.YtmStream

/** The YouTube Music account on this PC: its sign-in, whether YouTube still takes it, and what its songs need before the first one. */
class PcYtmAccount(private val app: PcApp, private val web: PcYtm, /** Is there a browser part for the sign-in? */ private val engine: () -> Boolean) {
    /** What every request to YouTube Music's lists goes through: is the account still taken there? */
    val session = YtmSession(renew = { web.renewed() }, over = { app.main.post { over = true; app.say(app.getString(R.string.pc_ytm_over)) } },
        answered = { Meter.start.mark("YouTube answered") })
    /** YouTube no longer takes the sign-in to it: the user has to sign in again. */
    var over by mutableStateOf(false)
        private set

    /** Why the part that asks for the account's songs did not get ready, the first time; null: it did, or was not needed yet. */
    @Volatile var broke: String? = null; private set

    /** What the first song would otherwise wait for. (InnerTubeX apart and first: [YtmStream.warm] keeps to itself what went wrong with it.) */
    fun wake() {
        runCatching { YtmItx.warm() }.onFailure { e -> if (broke == null) broke = Pc.words(e) }
        runCatching { YtmStream.warm() }
    }

    /** Sees to it that YouTube takes the account before its songs are asked for ([YtmSession.sure]). A worker thread. */
    fun ask() = session.sure { Ytm.library.account() }

    /** The YouTube Music songs that are on their way, or did not come. */
    val coming = SongComing(SystemClock::elapsedRealtime) { v -> SongWhy.of(YtmStream.lastMiss, YtmStream.known(v) != null, YtmAuth.signedIn, session.isOver) }

    /** Opens Google's sign-in for YouTube Music. [show]: the pages show it from then on, unless they show every source. */
    fun signIn(show: Boolean = true) {
        if (!engine()) { app.say(app.getString(R.string.pc_no_webview)); return }
        web.signIn(app.getString(R.string.pc_ytm_sign_in_title)) { what ->
            when {
                what == null -> {}
                what.isNotEmpty() -> app.say(app.getString(R.string.pc_ytm_sign_in_failed, what))
                else -> app.io.execute {
                    app.main.post { over = false; if (show && !app.browse.unified) app.browse.pickSource(Source.YTM); app.browse.refresh++ }
                    runCatching { Ytm.library.account() }
                    wake()
                }
            }
        }
    }

    fun signOut() { YtmAuth.signOut(); web.forget(); over = false; YtmLibraryPages.forget() }
}

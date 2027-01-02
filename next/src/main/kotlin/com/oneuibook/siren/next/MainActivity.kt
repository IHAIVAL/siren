package com.oneuibook.siren.next

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.spotify.ApiError
import com.oneuibook.siren.next.spotify.SpotifyPlayback
import com.oneuibook.siren.next.spotify.SpotifyWebDevice
import com.oneuibook.siren.next.ui.StatusInk
import com.oneuibook.siren.next.ui.barStyles

/** The one activity: [AppShell] (pages, bottom bar, player), the Spotify sign-in answer, polling while on screen. */
class MainActivity : ComponentActivity() {
    private val app get() = application as SirenApp
    private var loggedIn by mutableStateOf(false)
    private var error by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        StatusInk.barStyles().let { (status, nav) -> enableEdgeToEdge(status, nav) }
        super.onCreate(savedInstanceState)
        com.oneuibook.siren.next.ci.Startup.activityCreated()
        app.dormant.wake("opened")
        loggedIn = app.auth.loggedIn
        // (the switches the player and pages draw by; again after a settings backup was read in, which re-creates this)
        com.oneuibook.siren.next.settings.Looks.load(getSharedPreferences("siren", MODE_PRIVATE))
        com.oneuibook.siren.next.settings.CanvasLook.load(getSharedPreferences("siren", MODE_PRIVATE))
        com.oneuibook.siren.next.settings.Fonts.load(getSharedPreferences("siren", MODE_PRIVATE), java.io.File(filesDir, "fonts"))
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        SpotifyWebDevice.starter = ::startDevice
        app.spotifyCame = ::signedInNow
        // (a lyric video that can only be watched plays under this window's views: lyrics/VideoWeb.kt)
        com.oneuibook.siren.next.lyrics.VideoWeb.activity = java.lang.ref.WeakReference(this)
        if (asksNow(savedInstanceState, intent)) handle(intent)
        com.oneuibook.siren.next.ci.Ci.handle(this, intent)
        // (no system click sound on taps: user card 12-19 17:48 KST, ui/Tap.kt QuietTaps)
        setContent { com.oneuibook.siren.next.ui.QuietTaps { AppShell(app) } }
        com.oneuibook.siren.next.ci.FrameStats.install(this)   // test builds: Settings > Debug > Frame report, the self test
        // (speed plan S0-3: the first frame drawn, for the start-up time)
        val vto = window.decorView.viewTreeObserver
        val first = object : android.view.ViewTreeObserver.OnDrawListener {
            override fun onDraw() {
                com.oneuibook.siren.next.ci.Startup.firstFrame()
                window.decorView.post { runCatching { window.decorView.viewTreeObserver.removeOnDrawListener(this) }; if (BuildConfig.TEST_APP) com.oneuibook.siren.next.ci.GraphicsCheck.came(app); GraphicsRoom.shown(this@MainActivity) }
            }
        }
        vto.addOnDrawListener(first)
        window.decorView.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ -> GraphicsRoom.window(r - l, b - t); com.oneuibook.siren.next.ci.FirstWays.window(r - l, b - t) }
    }

    /** The music files permission was answered (old code 41): the library is read; an output pick's: the sound moves. */
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        // (3.7.4: an output picked before "nearby devices" was answered goes on)
        if (requestCode == com.oneuibook.siren.next.output.LocalRoutes.REQUEST) app.routes.answered(cancelled = grantResults.isEmpty())
        if (requestCode == REQ_LOCAL) app.library.reload { app.main.post { app.local.restore() } }
    }

    companion object {
        const val REQ_LOCAL = 41

        /**
         * Whether [i] asks for something as the activity is made. Android keeps what first opened it, a file or a search too,
         * and gives it again with an activity it makes anew ([saved]) and with one opened from the recent apps: done already.
         * (What is asked while Siren is there comes by [onNewIntent].)
         */
        internal fun asksNow(saved: Bundle?, i: Intent?): Boolean =
            saved == null && i != null && i.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (com.oneuibook.siren.next.ci.Ci.handle(this, intent)) return
        handle(intent)
    }

    override fun onStart() {
        super.onStart()
        app.dormant.wake("on screen")
        app.onScreen = true
        app.link.wake()
        SpotifyWebDevice.onScreenOff(false)
        // the lyrics' Google search needs a window for its hidden page
        com.oneuibook.siren.next.lyrics.GoogleSearch.host(this)
        if (loggedIn) started()
        // (old onResume / onPause: likes and playlist songs that waited an hour go to Spotify; once, the old ones)
        if (!com.oneuibook.siren.next.ci.Ci.on) { app.sync.onAppEvent(); app.browse.onScreen(true) }
    }

    /** A keyboard's focus, and its Esc ([AppKeys]). */
    override fun dispatchKeyEvent(e: android.view.KeyEvent): Boolean = AppKeys.take(this, e) { super.dispatchKeyEvent(it) }

    /** b83 item 12: back from the system's output switcher (or any window over the app): the output is read again. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) runCatching { app.routes.recheck() }
    }

    override fun onStop() {
        app.onScreen = false
        // (2.0.0 item 30: stopped by the screen going off, the in-app Connect device stays reachable for a transfer)
        SpotifyWebDevice.onScreenOff(getSystemService(android.os.PowerManager::class.java)?.isInteractive == false)
        app.main.removeCallbacks(poll)
        app.browse.spotify.web?.foreground(false)
        app.browse.onScreen(false)
        if (!com.oneuibook.siren.next.ci.Ci.on) app.sync.onAppEvent()
        super.onStop()
    }

    /**
     * While the app is on screen and a song plays elsewhere, `/me/player` now and then ([SpotifyPlayback.pollMs]); while
     * the in-app device plays, none (API_MIN_PLAN C7: the 90 s check, 40 an hour, is gone; the in-app player's own
     * "no state" and a command with no state back still ask once, SpotifyPlayback.onSdkLost / expectState). Where another
     * Siren plays and is heard over the link, it is only looked whether it still is ([SpotifyPlayback.look]).
     */
    private val poll: Runnable = object : Runnable {
        override fun run() {
            val ms = app.spotify.pollMs()
            if (ms > 0) app.spotify.look()
            app.main.postDelayed(this, if (ms > 0) ms else SpotifyPlayback.POLL_MAX_MS)
        }
    }

    override fun onDestroy() {
        com.oneuibook.siren.next.ci.FrameStats.uninstall(this)
        com.oneuibook.siren.next.ci.Startup.activityGone(isChangingConfigurations)
        SpotifyWebDevice.detach(this)
        if (SpotifyWebDevice.starter == (::startDevice)) SpotifyWebDevice.starter = null
        if (app.spotifyCame == (::signedInNow)) app.spotifyCame = {}
        com.oneuibook.siren.next.lyrics.GoogleSearch.host(null)
        super.onDestroy()
        if (isFinishing) app.dormant.closed()
    }

    /**
     * The in-app player, as the old startSpotifyPlayer: a sign-in without "streaming" cannot play here, and says so once
     * instead of failing silently.
     */
    private fun startDevice() {
        if (!app.auth.loggedIn || isDestroyed) return
        if (!app.auth.hasScope("streaming")) {
            val p = getSharedPreferences("siren", MODE_PRIVATE)
            if (!p.getBoolean("asked_streaming", false)) {
                p.edit().putBoolean("asked_streaming", true).apply()
                android.widget.Toast.makeText(this, R.string.relogin_streaming, android.widget.Toast.LENGTH_LONG).show()
            }
            return
        }
        SpotifyWebDevice.start(this)
    }

    private fun started() {
        // (API_MIN_PLAN B1: the web player's page comes up with the app, so screens' first questions find it)
        if (!com.oneuibook.siren.next.ci.Ci.on) app.browse.spotify.web?.foreground(true)
        startDevice()
        app.spotify.onForeground()
        app.main.removeCallbacks(poll)
        app.main.postDelayed(poll, SpotifyPlayback.POLL_MAX_MS)
    }

    /** Signed in from another device (link/Handover). */
    private fun signedInNow() {
        loggedIn = app.auth.loggedIn
        if (loggedIn && app.onScreen) started()
    }

    private fun handle(i: Intent?) {
        // (the card widget, user 12-13: its cover, lyrics and 이어서 재생 buttons open the player there)
        com.oneuibook.siren.next.widget.WidgetOpen.target(i?.action)?.let {
            setIntent(Intent(this, MainActivity::class.java))
            com.oneuibook.siren.next.widget.WidgetOpen.ask(it)
            return
        }
        // (user 12-22: the new version's notification opens Settings > 정보 with its offer)
        if (com.oneuibook.siren.next.settings.UpdateNotice.opens(i)) {
            setIntent(Intent(this, MainActivity::class.java))
            com.oneuibook.siren.next.settings.UpdateNotice.ask()
            return
        }
        // (12-12 item 4, Siren as the phone's music app: an audio file opened from another app plays here; a voice
        // "play …" opens the search with what was said)
        if (i != null && !com.oneuibook.siren.next.ci.Ci.on) when (val ask = DefaultApp.ask(i.action, i.data, i.getStringExtra(android.app.SearchManager.QUERY))) {
            is DefaultApp.Ask.PlayFile -> { setIntent(Intent(this, MainActivity::class.java)); DefaultApp.playFile(app, ask.uri); return }
            is DefaultApp.Ask.Search -> {
                setIntent(Intent(this, MainActivity::class.java))
                if (ask.query.isNotEmpty()) app.browse.run { select(com.oneuibook.siren.next.browse.Tab.SEARCH); search.submit(ask.query) }
                return
            }
            null -> {}
        }
        val uri = i?.data ?: return
        if (!app.auth.isRedirect(uri)) return
        setIntent(Intent(this, MainActivity::class.java))
        // (a sign-in for another of the user's devices: this one's own stays as it is)
        if (app.link.handover.returned(uri)) return
        app.io.execute {
            val err = try { app.auth.handleRedirect(uri); null } catch (e: ApiError) { e.message ?: "?" }
            runOnUiThread {
                error = err
                loggedIn = app.auth.loggedIn
                if (loggedIn) { app.soloist?.one?.signedIn(); started(); app.browse.refresh++; app.browse.loadProfile() }
            }
        }
    }
}

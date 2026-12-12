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

/** The one activity: [AppShell] (pages, bottom bar, player), the Spotify sign-in answer, polling while on screen. */
class MainActivity : ComponentActivity() {
    private val app get() = application as SirenApp
    private var loggedIn by mutableStateOf(false)
    private var error by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        com.oneuibook.siren.next.ci.Startup.activityCreated()
        loggedIn = app.auth.loggedIn
        // (the switches the player and pages draw by; again after a settings backup was read in, which re-creates this)
        com.oneuibook.siren.next.settings.Looks.load(getSharedPreferences("siren", MODE_PRIVATE))
        com.oneuibook.siren.next.settings.CanvasLook.load(getSharedPreferences("siren", MODE_PRIVATE))
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        SpotifyWebDevice.starter = ::startDevice
        // (a lyric video that can only be watched plays under this window's views: lyrics/VideoWeb.kt)
        com.oneuibook.siren.next.lyrics.VideoWeb.activity = java.lang.ref.WeakReference(this)
        handle(intent)
        com.oneuibook.siren.next.ci.Ci.handle(this, intent)
        setContent { AppShell(app) }
        // Apple Music's page (old: started 600 ms after the window when its source is chosen or it was used before)
        val prefs = getSharedPreferences("siren", MODE_PRIVATE)
        if (app.browse.source == com.oneuibook.siren.next.state.Source.APPLE || com.oneuibook.siren.next.apple.AppleMusic.used(prefs))
            window.decorView.postDelayed({ if (!isDestroyed) com.oneuibook.siren.next.apple.AppleMusic.start(this, prefs) }, 600)
        com.oneuibook.siren.next.ci.FrameStats.install(this)   // test builds: Settings > Debug > Frame report, the self test
        // (speed plan S0-3: the first frame drawn, for the start-up time)
        val vto = window.decorView.viewTreeObserver
        val first = object : android.view.ViewTreeObserver.OnDrawListener {
            override fun onDraw() {
                com.oneuibook.siren.next.ci.Startup.firstFrame()
                window.decorView.post { runCatching { window.decorView.viewTreeObserver.removeOnDrawListener(this) } }
            }
        }
        vto.addOnDrawListener(first)
    }

    /** The music files permission was answered (old code 41): the library is read. */
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_LOCAL) app.library.reload { app.main.post { app.local.restore() } }
    }

    companion object {
        const val REQ_LOCAL = 41
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (com.oneuibook.siren.next.ci.Ci.handle(this, intent)) return
        handle(intent)
    }

    override fun onStart() {
        super.onStart()
        app.onScreen = true
        SpotifyWebDevice.onScreenOff(false)
        // the lyrics' Google search needs a window for its hidden page
        com.oneuibook.siren.next.lyrics.GoogleSearch.host(this)
        if (loggedIn) started()
        // (old onResume / onPause: likes and playlist songs that waited an hour go to Spotify; once, the old ones)
        if (!com.oneuibook.siren.next.ci.Ci.on) app.sync.onAppEvent()
    }

    /** b83 item 12: back from the system's output switcher (or any window over the app): the output is read again. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) runCatching { app.routes.recheck() }
    }

    override fun onPause() {
        com.oneuibook.siren.next.apple.AppleMusic.persist()   // (the Apple sign-in's cookies on disk before the app can be closed)
        super.onPause()
    }

    override fun onStop() {
        app.onScreen = false
        // (2.0.0 item 30: stopped by the screen going off, the in-app Connect device stays reachable for a transfer)
        SpotifyWebDevice.onScreenOff(getSystemService(android.os.PowerManager::class.java)?.isInteractive == false)
        app.main.removeCallbacks(poll)
        app.browse.spotify.web?.foreground(false)
        if (!com.oneuibook.siren.next.ci.Ci.on) app.sync.onAppEvent()
        super.onStop()
    }

    /**
     * While the app is on screen and a song plays elsewhere, `/me/player` now and then ([SpotifyPlayback.pollMs]); while
     * the in-app device plays, none (API_MIN_PLAN C7: the 90 s check, 40 an hour, is gone; the in-app player's own
     * "no state" and a command with no state back still ask once, SpotifyPlayback.onSdkLost / expectState).
     */
    private val poll: Runnable = object : Runnable {
        override fun run() {
            val ms = app.spotify.pollMs()
            if (ms > 0) app.spotify.refresh()
            app.main.postDelayed(this, if (ms > 0) ms else SpotifyPlayback.POLL_MAX_MS)
        }
    }

    override fun onDestroy() {
        com.oneuibook.siren.next.ci.FrameStats.uninstall(this)
        SpotifyWebDevice.detach(this)
        if (SpotifyWebDevice.starter == (::startDevice)) SpotifyWebDevice.starter = null
        com.oneuibook.siren.next.lyrics.GoogleSearch.host(null)
        // (Apple's page keeps playing on the application context; closed with the app when it isn't playing)
        val am = com.oneuibook.siren.next.apple.AppleMusic
        if (isFinishing && !(app.store.value.playback.playing && app.play.appleOwns)) am.stop() else am.detach(this)
        super.onDestroy()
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

    private fun handle(i: Intent?) {
        val uri = i?.data ?: return
        if (!app.auth.isRedirect(uri)) return
        setIntent(Intent(this, MainActivity::class.java))
        app.io.execute {
            val err = try { app.auth.handleRedirect(uri); null } catch (e: ApiError) { e.message ?: "?" }
            runOnUiThread {
                error = err
                loggedIn = app.auth.loggedIn
                if (loggedIn) { started(); app.browse.refresh++ }
            }
        }
    }
}

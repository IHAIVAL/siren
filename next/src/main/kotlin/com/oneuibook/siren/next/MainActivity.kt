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
import com.oneuibook.siren.next.spotify.SpotifyAppSession
import com.oneuibook.siren.next.spotify.SpotifyPlayback
import com.oneuibook.siren.next.spotify.SpotifyWebDevice

/** The one activity. N2: the test screen ([DevShell]); the player arrives in N3–N8 (docs/APP_REWRITE.md §7). */
class MainActivity : ComponentActivity() {
    private val app get() = application as SirenApp
    private var loggedIn by mutableStateOf(false)
    private var error by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        loggedIn = app.auth.loggedIn
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        handle(intent)
        setContent {
            val login = { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(app.auth.authorizeUrl()))) }
            val save = { id: String -> app.auth.switchClient(id); loggedIn = app.auth.loggedIn; error = null }
            if (!loggedIn) DevShell(app, false, error, onLogin = login, onSaveClient = save, onPlayLiked = ::playLiked)
            else AppShell(app) { m, openPlayer ->
                DevShell(app, true, error, onLogin = login, onSaveClient = save, onPlayLiked = ::playLiked, modifier = m, onOpenPlayer = openPlayer)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onStart() {
        super.onStart()
        // the lyrics' Google search needs a window for its hidden page
        com.oneuibook.siren.next.lyrics.GoogleSearch.host(this)
        if (loggedIn) started()
    }

    override fun onStop() {
        app.main.removeCallbacks(poll)
        super.onStop()
    }

    /** While the app is on screen and a song plays elsewhere, `/me/player` now and then ([SpotifyPlayback.pollMs]). */
    private val poll: Runnable = object : Runnable {
        override fun run() {
            val ms = app.spotify.pollMs()
            if (ms > 0) app.spotify.refresh()
            app.main.postDelayed(this, if (ms > 0) ms else SpotifyPlayback.POLL_MS)
        }
    }

    override fun onDestroy() {
        SpotifyWebDevice.detach(this)
        com.oneuibook.siren.next.lyrics.GoogleSearch.host(null)
        super.onDestroy()
    }

    private fun started() {
        if (app.auth.hasScope("streaming")) SpotifyWebDevice.start(this)
        app.spotify.refresh(force = true)
        SpotifyAppSession.attach(this)
        app.main.removeCallbacks(poll)
        app.main.postDelayed(poll, SpotifyPlayback.POLL_MS)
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
                if (loggedIn) started()
            }
        }
    }

    /** N2 check: the first 50 liked songs, from the first. */
    private fun playLiked() = app.io.execute {
        val items = runCatching { app.api.call("GET", "/me/tracks?limit=50").optJSONArray("items") }.getOrNull() ?: return@execute
        val uris = (0 until items.length()).mapNotNull { items.optJSONObject(it)?.optJSONObject("track")?.optString("uri")?.ifEmpty { null } }
        if (uris.isNotEmpty()) runOnUiThread { app.spotify.playUris(uris, 0) }
    }
}

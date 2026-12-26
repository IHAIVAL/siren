package com.oneuibook.siren.next.desktop.screens.settings

import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.SettingRow
import com.oneuibook.siren.next.desktop.design.Toggle
import com.oneuibook.siren.next.desktop.design.WordButton
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.spotify.SpotifySync
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** 설정 > 계정: the app's likes and playlist songs sent to Spotify (the phone's SyncGroup). */
internal fun syncRows(app: PcApp): List<Settings> = listOf(Settings(R.string.sync_group, Setting.Own(R.string.sync_toggle, R.string.sync_note, R.string.sync_now) { Sending(app) }))

/** 설정 > 일반: a song's page filled from YouTube Music too. */
internal fun infoRows(app: PcApp): List<Settings> =
    listOf(Settings(null, Setting.Turn(R.string.info_ytm, R.string.info_ytm_note, { Looks.infoYtm }) { Looks.set(app.prefs, Looks.INFO_YTM, it) }))

/** The switch, and while it is on what waits, how the last send went, and the button that sends now. */
@Composable
private fun Sending(app: PcApp) {
    val sync = app.sync
    var on by remember { mutableStateOf(sync.enabled()) }
    var now by remember { mutableStateOf(sync.snapshot()) }
    val name = stringResource(R.string.sync_toggle)
    SettingRow(name, stringResource(R.string.sync_note, SpotifySync.THRESHOLD)) {
        Toggle(on, name) {
            on = it
            app.prefs.edit().putBoolean(SpotifySync.PREF, it).apply()
            if (it) sync.backfillAsync()
        }
    }
    if (!on) return
    // (what waits changes without this page: a song is liked in the bar, or the app sends by itself)
    LaunchedEffect(Unit) { while (true) { now = withContext(Dispatchers.IO) { sync.snapshot() }; delay(1000) } }
    SettingRow(stringResource(R.string.sync_now), listOfNotNull(waiting(now), last(now)).joinToString(" · ")) {
        WordButton(stringResource(R.string.sync_now)) { sync.flushAsync { r -> now = sync.snapshot(); app.say(sent(app, r)) } }
    }
}

@Composable
private fun waiting(s: SpotifySync.State): String = s.pending().let { if (it > 0) stringResource(R.string.sync_waiting, it) else stringResource(R.string.sync_nothing) }

/** When the last send went, or why it stopped while songs still wait. */
@Composable
private fun last(s: SpotifySync.State): String? = when {
    s.pending() > 0 && s.lastError.isNotEmpty() -> stringResource(R.string.sync_last_failed, when {
        s.lastError == "429" -> stringResource(R.string.sync_err_wait)
        s.lastError == "scope" -> stringResource(R.string.sync_err_login)
        s.lastError == SpotifySync.REFUSED -> stringResource(R.string.sync_err_refused)
        s.lastError.all { it.isDigit() } -> stringResource(R.string.sync_err_code, s.lastError)
        else -> stringResource(R.string.sync_err_network)
    })
    s.lastSent > 0 -> stringResource(R.string.sync_last_sent, DateUtils.getRelativeTimeSpanString(s.lastSent, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString())
    else -> null
}

/** What came of 지금 보내기. */
private fun sent(app: PcApp, r: SpotifySync.Result): String = when (r.error) {
    "login" -> app.getString(R.string.login_needed)
    "429" -> {
        // (as long as Spotify itself asked to wait: minutes, or hours past an hour)
        val min = maxOf(1L, (app.browse.spotify.browseWaitMs() + 59_999) / 60_000)
        app.getString(R.string.sync_wait, if (min < 60) app.getString(R.string.sync_wait_min, min.toInt()) else app.getString(R.string.sync_wait_hours, (min / 60.0).roundToInt()))
    }
    "scope" -> app.getString(R.string.pl_relogin_scope)
    "busy" -> app.getString(R.string.sync_busy)
    else -> app.getString(R.string.sync_sent, r.sent, r.left)
}

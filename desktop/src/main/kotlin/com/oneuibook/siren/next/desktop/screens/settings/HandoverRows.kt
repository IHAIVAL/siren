package com.oneuibook.siren.next.desktop.screens.settings

import android.os.SystemClock
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.core.ffi.Passing
import com.oneuibook.siren.next.core.ffi.Taking
import com.oneuibook.siren.next.core.ffi.pairCodeShown
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.Field
import com.oneuibook.siren.next.desktop.design.Note
import com.oneuibook.siren.next.desktop.design.SettingRow
import com.oneuibook.siren.next.desktop.design.Toggle
import com.oneuibook.siren.next.desktop.design.WordButton
import com.oneuibook.siren.next.link.Handover
import com.oneuibook.siren.next.link.Handover.Trip
import com.oneuibook.siren.next.settings.SignIns.Kind
import kotlinx.coroutines.delay

/** The user's sign-ins to and from their other devices: the phone's two pages of it (next/…/settings/HandoverSettings.kt) in one place here. */
internal fun handoverRows(app: PcApp) = Settings(R.string.handover_title,
    Setting.Own(R.string.handover_give, R.string.handover_give_note, R.string.handover_take, R.string.handover_take_note) { SignInRows(app) })

/** The two rows, and what the one that was pressed is at. */
@Composable
private fun SignInRows(app: PcApp) {
    val h = app.link.handover
    // (a code shown here goes with the page)
    DisposableEffect(h) { app.link.wake(); onDispose { h.leave() } }
    val trip by h.trip.collectAsState()
    val passing by h.passing.collectAsState()
    val came by h.came.collectAsState()
    var giving by remember { mutableStateOf(false) }
    // (the pages may be drawn anew while a sign-in comes: what it came to is still to be read)
    var taking by remember { mutableStateOf(came != null) }
    val close = stringResource(R.string.close)
    // (one at a time: this device cannot be both)
    val busy = trip == Trip.AT_SPOTIFY || trip == Trip.PACKING || passing is Passing.Showing || passing == Passing.Going
    val open = giving || busy
    SettingRow(stringResource(R.string.handover_give), stringResource(R.string.handover_give_note), icon = BIcon.DEVICE, line = !open) {
        WordButton(if (open) close else stringResource(R.string.handover_send)) { if (open) { h.stopGiving(); giving = false } else { h.stopTaking(); taking = false; giving = true } }
    }
    if (open) if (h.linked) Giving(app, h) else LinkFirst(app)
    SettingRow(stringResource(R.string.handover_take), stringResource(R.string.handover_take_note), icon = BIcon.DOWNLOAD, line = false) {
        WordButton(if (taking) close else stringResource(R.string.handover_get)) { if (taking) { h.stopTaking(); taking = false } else { h.stopGiving(); giving = false; taking = true } }
    }
    if (taking) if (h.linked) TakingRows(app, h) else LinkFirst(app)
}

private val inset = Modifier.padding(start = 32.dp)

@Composable
private fun LinkFirst(app: PcApp) = SettingRow(stringResource(R.string.link_title), stringResource(R.string.handover_link_first), inset) {
    WordButton(stringResource(R.string.pc_set_open), main = true) { app.browse.open(Route.Settings("link")) }
}

/** What goes, then the code to type on the other device. */
@Composable
private fun Giving(app: PcApp, h: Handover) {
    val trip by h.trip.collectAsState()
    val passing by h.passing.collectAsState()
    val p = passing
    when {
        trip == Trip.AT_SPOTIFY -> SettingRow(stringResource(R.string.handover_at_spotify), modifier = inset) { WordButton(stringResource(R.string.cancel)) { h.stopGiving() } }
        trip == Trip.PACKING -> SettingRow(stringResource(R.string.handover_packing), modifier = inset)
        p is Passing.Showing -> {
            var left by remember(p) { mutableLongStateOf(p.until - SystemClock.elapsedRealtime()) }
            LaunchedEffect(p) { while (left > 0) { delay(1000); left = p.until - SystemClock.elapsedRealtime() } }
            val s = (left.coerceAtLeast(0) + 999) / 1000
            SettingRow(pairCodeShown(p.code), stringResource(R.string.pc_link_left, "%d:%02d".format(s / 60, s % 60)), inset, icon = BIcon.KEY) { WordButton(stringResource(R.string.cancel)) { h.stopGiving() } }
            Note(stringResource(R.string.handover_code_where) + "\n" + stringResource(R.string.handover_code_never), inset.padding(vertical = 8.dp), lines = 6)
        }
        p == Passing.Going -> SettingRow(stringResource(R.string.handover_going), modifier = inset)
        else -> {
            Handover.words(app, trip, p)?.let { Note(it, inset.padding(vertical = 8.dp), lines = 6) }
            Picking(h)
        }
    }
}

/** What there is here to send, each with its switch, and the button. */
@Composable
private fun Picking(h: Handover) {
    val here = remember { h.here() }
    val not = stringResource(R.string.handover_not_these)
    if (here.isEmpty()) return Note(stringResource(R.string.handover_nothing) + "\n" + not, inset.padding(vertical = 8.dp), lines = 6)
    // (the test of the web player's is one the user asks for each time)
    var picked by remember { mutableStateOf(here - Kind.WEB) }
    @Composable fun row(title: Int, note: Int?, vararg of: Kind) {
        val there = of.toSet().intersect(here)
        if (there.isEmpty()) return
        val name = stringResource(title)
        SettingRow(name, note?.let { stringResource(it) }, inset) { Toggle(picked.containsAll(there), name) { picked = if (it) picked + there else picked - there } }
    }
    row(R.string.handover_spotify, R.string.handover_spotify_trip, Kind.SPOTIFY)
    row(R.string.handover_translate, null, Kind.TRANSLATE)
    row(R.string.handover_scrobble, null, Kind.LASTFM, Kind.LISTENBRAINZ)
    row(R.string.handover_web, R.string.handover_web_note, Kind.WEB)
    SettingRow(stringResource(R.string.handover_what), not, inset) { WordButton(stringResource(R.string.handover_send), main = true, enabled = picked.isNotEmpty()) { h.give(picked) } }
}

/** Where the code of the other device is typed, and what came of it. */
@Composable
private fun TakingRows(app: PcApp, h: Handover) {
    val taking by h.taking.collectAsState()
    val came by h.came.collectAsState()
    val t = taking
    val said = Handover.words(app, t, came)
    if (t == Taking.Looking || t is Taking.Came && came == null) {
        SettingRow(said.orEmpty(), modifier = inset) { if (t == Taking.Looking) WordButton(stringResource(R.string.cancel)) { h.stopTaking() } }
        return
    }
    val typed = rememberTextFieldState()
    fun go() { if (h.take(typed.text.toString())) typed.clearText() else app.say(app.getString(R.string.link_code_bad)) }
    SettingRow(stringResource(R.string.link_code_digits), stringResource(R.string.handover_replaces), inset) {
        Field(typed, stringResource(R.string.link_code_digits), Modifier.width(130.dp), enter = ::go, letters = CodeDigits)
        WordButton(stringResource(R.string.handover_get), Modifier.padding(start = 8.dp), main = true, onClick = ::go)
    }
    if (said != null) Note(said, inset.padding(vertical = 8.dp), lines = 6)
}

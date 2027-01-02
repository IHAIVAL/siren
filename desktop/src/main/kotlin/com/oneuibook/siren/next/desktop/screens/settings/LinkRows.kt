package com.oneuibook.siren.next.desktop.screens.settings

import android.os.SystemClock
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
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
import com.oneuibook.siren.next.core.ffi.Pairing
import com.oneuibook.siren.next.core.ffi.pairCodeShown
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.Field
import com.oneuibook.siren.next.desktop.design.Note
import com.oneuibook.siren.next.desktop.design.SettingHead
import com.oneuibook.siren.next.desktop.design.SettingRow
import com.oneuibook.siren.next.desktop.design.Toggle
import com.oneuibook.siren.next.desktop.design.WordButton
import com.oneuibook.siren.next.desktop.link.PcLink
import com.oneuibook.siren.next.link.At
import com.oneuibook.siren.next.link.Link
import com.oneuibook.siren.next.link.ended
import com.oneuibook.siren.next.link.wordsOf
import java.text.DateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import kotlinx.coroutines.delay

/** 내 Siren 기기 (Siren 링크): the phone's page of that name (next/…/settings/LinkSettings.kt) as a PC goes about it. */
internal fun linkRows(app: PcApp): List<Settings> = listOf(Settings(null,
    Setting.Own(R.string.link_on, R.string.pc_link_note, R.string.link_enter_code, R.string.link_add_device, R.string.pc_link_show, R.string.pc_link_listen, R.string.link_new_group, R.string.link_found, R.string.link_by_address, R.string.link_address, R.string.link_looks, R.string.link_sync_note) { MySirens(app) }))

@Composable
private fun MySirens(app: PcApp) {
    val link = app.link
    var on by remember { mutableStateOf(link.on) }
    // (a code shown here goes with the page)
    DisposableEffect(link) { onDispose { link.cancelPairing() } }
    val name = stringResource(R.string.link_on)
    SettingRow(name, stringResource(R.string.pc_link_note)) { Toggle(on, name) { on = it; link.setOn(it) } }
    if (!on) return
    val pairing by link.pairing.collectAsState()
    val paired = remember(pairing) { link.paired() }
    SettingHead(stringResource(R.string.link_code_group))
    when (val p = pairing) {
        is Pairing.Showing -> Code(p) { link.cancelPairing() }
        Pairing.Joining -> SettingRow(stringResource(R.string.pc_link_joining)) { WordButton(stringResource(R.string.cancel)) { link.cancelPairing() } }
        else -> TypeCode(app, p)
    }
    if (pairing !is Pairing.Showing && pairing != Pairing.Joining) {
        SettingRow(stringResource(R.string.pc_link_show), stringResource(R.string.pc_link_show_note)) { WordButton(stringResource(R.string.pc_link_show_do)) { link.startPairing() } }
        if (paired) SettingRow(stringResource(R.string.link_new_group), stringResource(R.string.link_new_group_note)) { WordButton(stringResource(R.string.link_new_group)) { link.newGroup() } }
    }
    if (paired) Others(app)
    if (paired) Parcels(app)
    SettingHead(stringResource(R.string.pc_this))
    Name(app)
    var listen by remember { mutableStateOf(app.prefs.getBoolean(PcLink.LISTEN, false)) }
    val find = stringResource(R.string.pc_link_listen)
    SettingRow(find, stringResource(R.string.pc_link_listen_note)) { Toggle(listen, find) { listen = it; app.prefs.edit().putBoolean(PcLink.LISTEN, it).apply(); link.again() } }
    val reach by link.reach.collectAsState()
    val address = remember(reach) { link.address }
    if (paired && address != null) SettingRow(stringResource(R.string.link_address), address)
    val problem by link.problems.collectAsState()
    if (problem.startsWith(Link.CLOCK)) Note(stringResource(R.string.link_problem_clock), Modifier.padding(top = 10.dp))
    else if (problem.isNotEmpty()) Note(stringResource(R.string.link_problem, problem), Modifier.padding(top = 10.dp))
}

/** The one-time code this PC shows, and how long it holds. */
@Composable
private fun Code(p: Pairing.Showing, cancel: () -> Unit) {
    var left by remember(p) { mutableLongStateOf(p.until - SystemClock.elapsedRealtime()) }
    LaunchedEffect(p) { while (left > 0) { delay(1000); left = p.until - SystemClock.elapsedRealtime() } }
    val s = (left.coerceAtLeast(0) + 999) / 1000
    SettingRow(pairCodeShown(p.code), stringResource(R.string.pc_link_left, "%d:%02d".format(s / 60, s % 60)), icon = BIcon.KEY) { WordButton(stringResource(R.string.cancel), onClick = cancel) }
}

/** Where the code another device shows is typed, and how the last one went ([was]). */
@Composable
private fun TypeCode(app: PcApp, was: Pairing) {
    val typed = rememberTextFieldState()
    fun go() { if (app.link.join(typed.text.toString())) typed.clearText() else app.say(app.getString(R.string.link_code_bad)) }
    SettingRow(stringResource(R.string.link_enter_code), stringResource(R.string.pc_link_type_note)) {
        Field(typed, stringResource(R.string.link_code_digits), Modifier.width(130.dp), enter = ::go, letters = CodeDigits)
        WordButton(stringResource(R.string.link_connect), Modifier.padding(start = 8.dp), main = true, onClick = ::go)
    }
    val said = when (was) {
        is Pairing.Done -> if (was.added) R.string.link_paired_added else R.string.link_paired_joined
        Pairing.Expired -> R.string.link_code_expired
        Pairing.Failed -> R.string.link_pair_failed
        else -> return
    }
    Note(stringResource(said), Modifier.padding(vertical = 8.dp), lines = 4)
    // (what a new device wants next: never by itself, the user starts it)
    if (was == Pairing.Done(true)) SettingRow(stringResource(R.string.handover_after_pair)) { WordButton(stringResource(R.string.pc_set_open)) { app.browse.open(Route.Settings("handover_give")) } }
}

/** What this PC is called on the others. */
@Composable
private fun Name(app: PcApp) {
    var now by remember { mutableStateOf(app.link.name()) }
    val text = rememberTextFieldState(now)
    fun keep() { app.link.setName(text.text.toString()); now = app.link.name(); text.edit { replace(0, length, now) } }
    SettingRow(stringResource(R.string.link_name)) {
        Field(text, stringResource(R.string.link_name), Modifier.width(220.dp), enter = ::keep)
        WordButton(stringResource(R.string.save), Modifier.padding(start = 8.dp), enabled = text.text.toString().trim() != now, onClick = ::keep)
    }
}

/** The user's other Sirens in reach, and what is kept the same on all of them. */
@Composable
private fun Others(app: PcApp) {
    val peers by app.link.peers.collectAsState()
    val met by app.link.met.collectAsState()
    val reach by app.link.reach.collectAsState()
    val all = reach.devices(peers, met)
    val looking = reach.running && !reach.looked
    SettingHead(stringResource(R.string.link_found))
    if (all.isEmpty()) SettingRow(stringResource(if (looking) R.string.link_searching else R.string.link_none_found), if (looking) stringResource(R.string.pc_link_none) else null)
    for (d in all) SettingRow(d.name, wordsOf(app, d), icon = BIcon.DEVICE.takeIf { d.peer == null }, glyph = d.peer?.let(app.link::glyph))
    if (all.any { it.at == At.NOT_FOUND }) Note(stringResource(R.string.link_not_found_note), Modifier.padding(vertical = 8.dp))
    ByAddress(app)
    SyncRows(app, peers.isNotEmpty())
    var looks by remember { mutableStateOf(app.share.looks.on) }
    val same = stringResource(R.string.link_looks)
    SettingRow(same, stringResource(R.string.link_looks_note)) { Toggle(looks, same) { looks = it; app.share.looks.setOn(it) } }
    val covers by app.share.covers.waiting.collectAsState()
    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Note(stringResource(R.string.link_sync_note), lines = 4)
        if (covers.coming > 0) Note(stringResource(R.string.link_covers_coming, covers.coming), Modifier.padding(top = 4.dp), lines = 3)
        if (covers.full > 0) Note(stringResource(R.string.link_covers_full, covers.full), Modifier.padding(top = 4.dp), lines = 3)
    }
}

/** "주소로 연결": a Wi-Fi that hides the names, or a PC that waits for others; the address the other device shows is typed. */
@Composable
private fun ByAddress(app: PcApp) {
    val text = rememberTextFieldState()
    DisposableEffect(app) { onDispose { app.link.typedSeen() } }
    fun go() { if (app.link.reachAt(text.text.toString())) text.clearText() else app.say(app.getString(R.string.link_address_bad)) }
    SettingRow(stringResource(R.string.link_by_address), stringResource(R.string.pc_link_by_address_note)) {
        Field(text, stringResource(R.string.link_address_hint), Modifier.width(210.dp), enter = ::go, letters = AddressSigns)
        WordButton(stringResource(R.string.link_connect), Modifier.padding(start = 8.dp), onClick = ::go)
    }
    val typed by app.link.typed.collectAsState()
    wordsOf(app, typed)?.let { Note(it, Modifier.padding(vertical = 8.dp), lines = 4) }
}

/** How far what the devices keep the same is, and "다시 맞추기" where that came to a stop. */
@Composable
private fun SyncRows(app: PcApp, inReach: Boolean) {
    val st by app.share.status.collectAsState()
    DisposableEffect(app) { onDispose { app.share.seen() } }
    val (title, line) = wordsOf(app, st) { at ->
        val today = LocalDate.now() == Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate()
        (if (today) DateFormat.getTimeInstance(DateFormat.SHORT) else DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)).format(Date(at))
    } ?: return
    val stopped = st.of == 0u && st.trouble != null
    SettingHead(stringResource(R.string.link_sync_group))
    SettingRow(title, line) { if (stopped && inReach) WordButton(stringResource(R.string.link_sync_again)) { app.share.again() } }
    if (stopped && !inReach) Note(stringResource(R.string.link_sync_later), Modifier.padding(vertical = 8.dp))
    if (st.joined > 0u) Note(stringResource(R.string.link_sync_joined, st.joined.toInt()), Modifier.padding(vertical = 8.dp))
}

/** Song files on their way to another device, or coming from one ("다른 기기로 보내기" is in a song's and an album's menu). */
@Composable
private fun Parcels(app: PcApp) {
    val parcels by app.link.parcels.collectAsState()
    DisposableEffect(app) { onDispose { app.link.parcelsSeen() } }
    if (parcels.isEmpty()) return
    SettingHead(stringResource(R.string.give_group))
    for (p in parcels) SettingRow(stringResource(if (p.sent) R.string.give_to else R.string.give_from, p.name), wordsOf(app, p), icon = if (p.sent) BIcon.DEVICE else BIcon.DOWNLOAD) {
        WordButton(stringResource(if (p.ended) R.string.close else R.string.give_stop)) { app.link.stopParcel(p.id) }
    }
}

/** An address and a port as they are typed ([Link.address]). */
internal object AddressSigns : InputTransformation {
    override fun TextFieldBuffer.transformInput() {
        val s = asCharSequence().filter { it.isDigit() || it in "abcdefABCDEF.:[]%" }.take(60)
        if (s.length != length) replace(0, length, s)
    }
}

/** A pairing code as it is typed: digits, and the space between its halves. */
internal object CodeDigits : InputTransformation {
    override fun TextFieldBuffer.transformInput() {
        val s = asCharSequence().filter { it.isDigit() || it == ' ' }.take(7)
        if (s.length != length) replace(0, length, s)
    }
}

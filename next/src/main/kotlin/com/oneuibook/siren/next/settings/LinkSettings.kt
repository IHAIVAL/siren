package com.oneuibook.siren.next.settings

import android.app.Activity
import android.os.SystemClock
import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Caption
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.browse.GroupSeparator
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.link.At
import com.oneuibook.siren.next.link.Giving
import com.oneuibook.siren.next.link.Link
import com.oneuibook.siren.next.link.ended
import com.oneuibook.siren.next.link.wordsOf
import com.oneuibook.siren.next.core.ffi.Pairing
import com.oneuibook.siren.next.core.ffi.Peer
import com.oneuibook.siren.next.core.ffi.pairCodeShown
import com.oneuibook.siren.next.ui.put
import kotlinx.coroutines.delay

/**
 * Settings > 내 Siren 기기 (Siren 링크 L1, docs/SIREN_LINK_PLAN.md §3): on / off, the local network permission
 * (Android 17), pairing (2.9.5: show a one-time 6-digit code, type another device's, start a new group), this
 * device's name, and the Sirens found on this Wi-Fi.
 */
@Composable
internal fun LinkSettings(m: BrowseModel) {
    val ctx = LocalContext.current
    val link = (ctx.applicationContext as SirenApp).link
    var tick by remember { mutableIntStateOf(0) }
    // (back from the permission prompt: read again)
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) { link.wake(); tick++ } }
        owner.lifecycle.addObserver(o)
        onDispose { owner.lifecycle.removeObserver(o) }
    }
    val peers by link.peers.collectAsState()
    // (the code goes when the page goes. Here, outside key(tick): inside it, every redraw by tick (a row's tap, coming
    // back to the app) ended the code it had just shown; 2.10.1, user 12-14 "코드띄우기 고장")
    DisposableEffect(link) { onDispose { link.cancelPairing() } }
    androidx.compose.runtime.key(tick) {
        val on = link.on
        Group(null) { Toggle(BIcon.DEVICE, stringResource(R.string.link_on), on) { link.setOn(it); tick++ } }
        if (on) LinkOn(m, link, peers) { tick++ } else Caption(stringResource(R.string.link_note))
    }
}

/** The page below the switch while it is on. */
@Composable
private fun LinkOn(m: BrowseModel, link: Link, peers: List<Peer>, changed: () -> Unit) {
    val ctx = LocalContext.current
    if (!link.permitted()) {
        Group(null) {
            GroupRow(stringResource(R.string.link_permission), BIcon.KEY, stringResource(R.string.link_permission_note), {
                (ctx as? Activity)?.requestPermissions(arrayOf(Link.PERMISSION), REQUEST_LOCAL_NETWORK)
            })
        }
    }
    // (2.9.5, user 12-14 "코드 6자리까지 줄여도": "기기 추가" shows a one-time 6-digit code for 3 minutes, the other
    // device types it under "코드 입력" and gets the group; was 2.9.0: one 20-character code typed on every device)
    val paired = link.paired()
    val pairing by link.pairing.collectAsState()
    var entering by remember { mutableStateOf(false) }
    val typed = remember { TextFieldState() }
    val bad = stringResource(R.string.link_code_bad)
    Group(stringResource(R.string.link_code_group)) {
        when (val p = pairing) {
            is Pairing.Showing -> {
                var left by remember(p) { mutableLongStateOf(p.until - SystemClock.elapsedRealtime()) }
                LaunchedEffect(p) { while (left > 0) { delay(1000); left = p.until - SystemClock.elapsedRealtime() } }
                val sec = (left.coerceAtLeast(0L) + 999L) / 1000L
                GroupRow(pairCodeShown(p.code), BIcon.KEY, stringResource(R.string.link_code_left, "%d:%02d".format(sec / 60, sec % 60)),
                    { link.cancelPairing() })
            }
            Pairing.Joining -> GroupRow(stringResource(R.string.link_joining), BIcon.CLOCK, onClick = { link.cancelPairing() })
            else -> GroupRow(stringResource(R.string.link_add_device), BIcon.PLUS, stringResource(R.string.link_add_device_note), {
                entering = false; link.startPairing()
            })
        }
        GroupSeparator()
        if (!entering) GroupRow(stringResource(R.string.link_enter_code), BIcon.LINK, onClick = { entering = true; typed.put("") })
        else Field(typed, stringResource(R.string.link_code_digits), stringResource(R.string.link_connect), CodeDigits) {
            if (link.join(typed.text.toString())) entering = false
            else Toast.makeText(ctx, bad, Toast.LENGTH_SHORT).show()
        }
        if (paired) {
            GroupSeparator()
            GroupRow(stringResource(R.string.link_new_group), BIcon.REPEAT, stringResource(R.string.link_new_group_note), { link.newGroup(); changed() })
        }
    }
    when (val p = pairing) {
        is Pairing.Done -> {
            Caption(stringResource(if (p.added) R.string.link_paired_added else R.string.link_paired_joined))
            // (what a new device wants next: never by itself, the user starts it)
            if (p.added) Group(null) { GroupRow(stringResource(R.string.handover_after_pair), BIcon.PROFILE, onClick = { m.open(Route.Settings(GIVE)) }) }
        }
        Pairing.Expired -> Caption(stringResource(R.string.link_code_expired))
        Pairing.Failed -> Caption(stringResource(R.string.link_pair_failed))
        else -> Caption(stringResource(R.string.link_code_note))
    }
    var naming by remember { mutableStateOf(false) }
    val name = remember { TextFieldState(link.name()) }
    Group(stringResource(R.string.link_this_device)) {
        if (!naming) GroupRow(stringResource(R.string.link_name), BIcon.PROFILE, link.name(), { name.put(link.name()); naming = true })
        else Field(name, stringResource(R.string.link_name), stringResource(R.string.save)) { link.setName(name.text.toString()); naming = false; changed() }
        val reach by link.reach.collectAsState()
        val address = remember(reach) { link.address }
        if (paired && address != null) {
            GroupSeparator()
            GroupRow(stringResource(R.string.link_address), BIcon.LINK, address) {}
        }
    }
    if (paired) { Devices(link, peers); Stays(link); Parcels(link); SyncRows(peers.isNotEmpty()); LooksToo(); LinkShareNote() }
    val problem by link.problems.collectAsState()
    if (problem.startsWith(Link.CLOCK)) Caption(stringResource(R.string.link_problem_clock))
    else if (problem.isNotEmpty()) Caption(stringResource(R.string.link_problem, problem))
    Caption(stringResource(R.string.link_note))
}

/** The user's other devices, each with how it stands to this one. */
@Composable
private fun Devices(link: Link, peers: List<Peer>) {
    val ctx = LocalContext.current
    val met by link.met.collectAsState()
    val reach by link.reach.collectAsState()
    val all = reach.devices(peers, met)
    // (a Wi-Fi that hides the names: the address the other device shows is typed)
    val typed by link.typed.collectAsState()
    DisposableEffect(link) { onDispose { link.typedSeen() } }
    var typing by remember { mutableStateOf(false) }
    val text = remember { TextFieldState() }
    val bad = stringResource(R.string.link_address_bad)
    Group(stringResource(R.string.link_found)) {
        if (all.isEmpty()) GroupRow(stringResource(if (reach.running && !reach.looked) R.string.link_searching else R.string.link_none_found), BIcon.CLOCK)
        all.forEachIndexed { i, d ->
            if (i > 0) GroupSeparator()
            GroupRow(d.name, BIcon.DEVICE, wordsOf(ctx, d)) {}
        }
        GroupSeparator()
        if (!typing) GroupRow(stringResource(R.string.link_by_address), BIcon.LINK, onClick = { typing = true; text.put("") })
        else Field(text, stringResource(R.string.link_address_hint), stringResource(R.string.link_connect), AddressSigns, KeyboardOptions(keyboardType = KeyboardType.Uri)) {
            if (link.reachAt(text.text.toString())) typing = false
            else Toast.makeText(ctx, bad, Toast.LENGTH_SHORT).show()
        }
    }
    val said = wordsOf(ctx, typed)
    if (typing) Caption(stringResource(R.string.link_by_address_note))
    else if (said != null) Caption(said)
    else if (all.any { it.at == At.NOT_FOUND }) Caption(stringResource(R.string.link_not_found_note))
}

/** How far what the devices keep the same is, and "다시 맞추기" where that came to a stop. */
@Composable
private fun SyncRows(inReach: Boolean) {
    val ctx = LocalContext.current
    val share = (ctx.applicationContext as SirenApp).share
    val st by share.status.collectAsState()
    DisposableEffect(share) { onDispose { share.seen() } }
    val (title, line) = wordsOf(ctx, st) { at ->
        DateUtils.formatDateTime(ctx, at, DateUtils.FORMAT_SHOW_TIME or if (DateUtils.isToday(at)) 0 else DateUtils.FORMAT_SHOW_DATE)
    } ?: return
    val stopped = st.of == 0u && st.trouble != null
    Group(stringResource(R.string.link_sync_group)) {
        GroupRow(title, if (stopped) BIcon.INFO else BIcon.REPEAT, line) {}
        if (stopped && inReach) {
            GroupSeparator()
            GroupRow(stringResource(R.string.link_sync_again), BIcon.REPEAT, onClick = { share.again() })
        }
    }
    if (stopped && !inReach) Caption(stringResource(R.string.link_sync_later))
    if (st.joined > 0u) Caption(stringResource(R.string.link_sync_joined, st.joined.toInt()))
}

/** Song files on their way to another device, or coming from one ("다른 기기로 보내기" is in a song's and an album's menu). */
@Composable
internal fun Parcels(giving: Giving) {
    val ctx = LocalContext.current
    val parcels by giving.parcels.collectAsState()
    DisposableEffect(giving) { onDispose { giving.parcelsSeen() } }
    if (parcels.isEmpty()) return
    Group(stringResource(R.string.give_group)) {
        parcels.forEachIndexed { i, p ->
            if (i > 0) GroupSeparator()
            // (a tap: a question first, there is no way back)
            var asking by remember(p.id) { mutableStateOf(false) }
            GroupRow(if (asking) stringResource(R.string.give_stop) else stringResource(if (p.sent) R.string.give_to else R.string.give_from, p.name),
                if (asking) BIcon.CLOSE else if (p.sent) BIcon.DEVICE else BIcon.DOWNLOAD, wordsOf(ctx, p),
                { if (p.ended || asking) giving.stopParcel(p.id) else asking = true })
        }
    }
    if (parcels.any { !it.ended }) Caption(stringResource(R.string.give_group_note))
}

/** The settings main page's row value: off, on, or how many are found. */
@Composable
internal fun linkValue(link: Link): String {
    val peers by link.peers.collectAsState()
    return when {
        !link.on || !link.paired() -> stringResource(R.string.link_value_off)
        peers.isNotEmpty() -> stringResource(R.string.link_value_count, peers.size)
        else -> stringResource(R.string.link_value_on)
    }
}

private const val REQUEST_LOCAL_NETWORK = 7341

/** Whether the other devices reach this one while nobody uses it (off at first: a notification stays). */
@Composable
private fun Stays(link: Link) {
    val on by link.staying.collectAsState()
    Group(null) { Toggle(BIcon.DEVICE, stringResource(R.string.link_stays), on, link::setStays) }
    Caption(stringResource(R.string.link_stays_note))
}

/** Whether the look is kept the same too (off at first). */
@Composable
private fun LooksToo() {
    val looks = (LocalContext.current.applicationContext as SirenApp).share.looks
    var on by remember { mutableStateOf(looks.on) }
    Group(null) { Toggle(BIcon.APPEARANCE, stringResource(R.string.link_looks), on) { on = it; looks.setOn(it) } }
    Caption(stringResource(R.string.link_looks_note))
}

/** Siren 링크 L3: what stays the same on the paired devices. */
@Composable
private fun LinkShareNote() {
    val share = (LocalContext.current.applicationContext as SirenApp).share
    Caption(stringResource(R.string.link_sync_note))
    val covers by share.covers.waiting.collectAsState()
    if (covers.coming > 0) Caption(stringResource(R.string.link_covers_coming, covers.coming))
    if (covers.full > 0) Caption(stringResource(R.string.link_covers_full, covers.full))
}

/** An address and a port as they are typed ([Link.address]). */
internal object AddressSigns : InputTransformation {
    override fun TextFieldBuffer.transformInput() {
        val s = asCharSequence().filter { it.isDigit() || it in "abcdefABCDEF.:[]%" }.take(60)
        if (s.length != length) replace(0, length, s)
    }
}

/** A pairing code as it is typed: digits and the space between their halves. */
internal object CodeDigits : InputTransformation {
    override fun TextFieldBuffer.transformInput() {
        val s = asCharSequence().filter { it.isDigit() || it == ' ' }.take(7)
        if (s.length != length) replace(0, length, s)
    }
}

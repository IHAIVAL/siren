package com.oneuibook.siren.next.settings

import android.app.Activity
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Caption
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.link.Link
import com.oneuibook.siren.next.link.LinkCode

/**
 * Settings > 내 Siren 기기 (Siren 링크 L1, docs/SIREN_LINK_PLAN.md §3): on / off, the local network permission
 * (Android 17), the 연결 코드 (make one, type another device's, make a new one), this device's name, and the Sirens
 * found on this Wi-Fi.
 */
@Composable
internal fun LinkSettings() {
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
    val running by link.running.collectAsState()
    androidx.compose.runtime.key(tick) {
        val on = link.on
        Group(null) { Toggle(BIcon.DEVICE, stringResource(R.string.link_on), on) { link.setOn(it); tick++ } }
        if (on) LinkOn(link, peers, running) { tick++ } else Caption(stringResource(R.string.link_note))
    }
}

/** The page below the switch while it is on. */
@Composable
private fun LinkOn(link: Link, peers: List<com.oneuibook.siren.next.link.Peer>, running: Boolean, changed: () -> Unit) {
    val ctx = LocalContext.current
    if (!link.permitted()) {
        Group(null) {
            GroupRow(stringResource(R.string.link_permission), BIcon.KEY, stringResource(R.string.link_permission_note), {
                (ctx as? Activity)?.requestPermissions(arrayOf(Link.PERMISSION), REQUEST_LOCAL_NETWORK)
            })
        }
    }
    val code = link.code()
    var entering by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    var shown by remember { mutableStateOf(false) }
    val bad = stringResource(R.string.link_code_bad)
    Group(stringResource(R.string.link_code_group)) {
        if (code == null) GroupRow(stringResource(R.string.link_make_code), BIcon.PLUS, onClick = { link.makeCode(); shown = true; changed() })
        else GroupRow(if (shown) LinkCode.format(code) else stringResource(R.string.link_code_show), BIcon.KEY,
            if (shown) null else stringResource(R.string.link_code_hidden), { shown = !shown })
        if (!entering) GroupRow(stringResource(R.string.link_enter_code), BIcon.LINK, onClick = { entering = true; typed = "" })
        else Field(typed, { typed = it.take(29) }, stringResource(R.string.save)) {
            if (link.enterCode(typed)) { entering = false; shown = false; changed() }
            else Toast.makeText(ctx, bad, Toast.LENGTH_SHORT).show()
        }
        if (code != null) GroupRow(stringResource(R.string.link_new_code), BIcon.REPEAT, stringResource(R.string.link_new_code_note), {
            link.makeCode(); shown = true; changed()
        })
    }
    Caption(stringResource(R.string.link_code_note))
    var naming by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf(link.name()) }
    Group(stringResource(R.string.link_this_device)) {
        if (!naming) GroupRow(stringResource(R.string.link_name), BIcon.PROFILE, link.name(), { name = link.name(); naming = true })
        else Field(name, { name = it }, stringResource(R.string.save)) { link.setName(name); naming = false; changed() }
    }
    if (code != null) Group(stringResource(R.string.link_found)) {
        if (peers.isEmpty()) GroupRow(stringResource(if (running) R.string.link_searching else R.string.link_none_found), BIcon.CLOCK)
        peers.forEach { p ->
            GroupRow(p.name, BIcon.DEVICE, if (p.title.isNotEmpty()) listOf(p.title, p.artist).filter { it.isNotEmpty() }.joinToString(" · ")
                else stringResource(R.string.link_idle))
        }
    }
    val problem = link.problem
    if (problem.isNotEmpty()) Caption(stringResource(R.string.link_problem, problem))
    Caption(stringResource(R.string.link_note))
}

/** The settings main page's row value: off, on, or how many are found. */
@Composable
internal fun linkValue(link: Link): String {
    val peers by link.peers.collectAsState()
    return when {
        !link.on || link.code() == null -> stringResource(R.string.link_value_off)
        peers.isNotEmpty() -> stringResource(R.string.link_value_count, peers.size)
        else -> stringResource(R.string.link_value_on)
    }
}

private const val REQUEST_LOCAL_NETWORK = 7341

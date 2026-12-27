package com.oneuibook.siren.next.settings

import android.os.SystemClock
import android.widget.Toast
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Caption
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.core.ffi.Passing
import com.oneuibook.siren.next.core.ffi.Taking
import com.oneuibook.siren.next.core.ffi.pairCodeShown
import com.oneuibook.siren.next.link.Handover
import com.oneuibook.siren.next.link.Handover.Trip
import com.oneuibook.siren.next.settings.SignIns.Kind
import com.oneuibook.siren.next.ui.put
import kotlinx.coroutines.delay

/** The two ways of moving sign-ins between the user's devices, where they look for sign-ins (docs/ACCOUNT_HANDOVER_PLAN.md 4). */
@Composable
internal fun HandoverRows(m: BrowseModel) = Group(stringResource(R.string.handover_title)) {
    GroupRow(stringResource(R.string.handover_give), BIcon.DEVICE, stringResource(R.string.handover_give_note), { m.open(Route.Settings(GIVE)) })
    TakeRow(m)
}

@Composable
internal fun TakeRow(m: BrowseModel) =
    GroupRow(stringResource(R.string.handover_take), BIcon.DOWNLOAD, stringResource(R.string.handover_take_note), { m.open(Route.Settings(TAKE)) })

internal const val GIVE = "handover_give"
internal const val TAKE = "handover_take"

/** What is on its way goes with the page; and while the devices are not connected, the way to where that is done. False: they are not. */
@Composable
private fun open(m: BrowseModel, h: Handover): Boolean {
    val link = (LocalContext.current.applicationContext as SirenApp).link
    DisposableEffect(h) { link.wake(); onDispose { h.leave() } }
    if (h.linked) return true
    Caption(stringResource(R.string.handover_link_first))
    Group(null) { GroupRow(stringResource(R.string.link_title), BIcon.DEVICE, linkValue(link), { m.open(Route.Settings("link")) }) }
    return false
}

/** Settings > 계정 > 다른 내 기기로 로그인 보내기: what goes, then the code to type on the other device. */
@Composable
internal fun HandoverGivePage(m: BrowseModel) {
    val ctx = LocalContext.current
    val h = (ctx.applicationContext as SirenApp).link.handover
    if (!open(m, h)) return
    val trip by h.trip.collectAsState()
    val passing by h.passing.collectAsState()
    val p = passing
    when {
        trip == Trip.AT_SPOTIFY -> Group(null) { GroupRow(stringResource(R.string.handover_at_spotify), BIcon.CLOCK, stringResource(R.string.handover_cancel_tap), { h.stopGiving() }) }
        trip == Trip.PACKING -> Group(null) { GroupRow(stringResource(R.string.handover_packing), BIcon.CLOCK) }
        p is Passing.Showing -> {
            var left by remember(p) { mutableLongStateOf(p.until - SystemClock.elapsedRealtime()) }
            LaunchedEffect(p) { while (left > 0) { delay(1000); left = p.until - SystemClock.elapsedRealtime() } }
            val s = (left.coerceAtLeast(0L) + 999L) / 1000L
            Group(null) { GroupRow(pairCodeShown(p.code), BIcon.KEY, stringResource(R.string.link_code_left, "%d:%02d".format(s / 60, s % 60)), { h.stopGiving() }) }
            Caption(stringResource(R.string.handover_code_where))
            Caption(stringResource(R.string.handover_code_never))
        }
        p == Passing.Going -> Group(null) { GroupRow(stringResource(R.string.handover_going), BIcon.CLOCK) }
        else -> {
            Handover.words(ctx, trip, p)?.let { Caption(it) }
            Picking(h)
        }
    }
}

/** What there is here to send, each with its switch, and the button. */
@Composable
private fun Picking(h: Handover) {
    val here = remember { h.here() }
    if (here.isEmpty()) { Caption(stringResource(R.string.handover_nothing)); Caption(stringResource(R.string.handover_not_these)); return }
    // (the test of the web player's is one the user asks for each time)
    var picked by remember { mutableStateOf(here - Kind.WEB) }
    @Composable fun row(title: Int, icon: BIcon, vararg of: Kind) {
        val there = of.toSet().intersect(here)
        if (there.isNotEmpty()) Toggle(icon, stringResource(title), picked.containsAll(there)) { picked = if (it) picked + there else picked - there }
    }
    Group(stringResource(R.string.handover_what)) {
        row(R.string.handover_spotify, BIcon.PROFILE, Kind.SPOTIFY)
        row(R.string.handover_translate, BIcon.GLOBE, Kind.TRANSLATE)
        row(R.string.handover_scrobble, BIcon.RECAP, Kind.LASTFM, Kind.LISTENBRAINZ)
        row(R.string.handover_web, BIcon.LINK, Kind.WEB)
    }
    if (Kind.SPOTIFY in picked) Caption(stringResource(R.string.handover_spotify_trip))
    if (Kind.WEB in picked) Caption(stringResource(R.string.handover_web_note))
    Caption(stringResource(R.string.handover_not_these))
    if (picked.isNotEmpty()) Group(null) { GroupRow(stringResource(R.string.handover_send), BIcon.DEVICE, onClick = { h.give(picked) }) }
}

/** Settings > 계정 > 다른 내 기기에서 로그인 가져오기: where the code of the other device is typed. */
@Composable
internal fun HandoverTakePage(m: BrowseModel) {
    val ctx = LocalContext.current
    val h = (ctx.applicationContext as SirenApp).link.handover
    if (!open(m, h)) return
    val taking by h.taking.collectAsState()
    val came by h.came.collectAsState()
    val t = taking
    val text = remember { TextFieldState() }
    val busy = t == Taking.Looking || t is Taking.Came && came == null
    Group(null) {
        if (busy) GroupRow(Handover.words(ctx, t, came).orEmpty(), BIcon.CLOCK, if (t == Taking.Looking) stringResource(R.string.handover_cancel_tap) else null, if (t == Taking.Looking) ({ h.stopTaking() }) else null)
        else Field(text, stringResource(R.string.link_code_digits), stringResource(R.string.handover_get), CodeDigits) {
            if (h.take(text.text.toString())) text.put("") else Toast.makeText(ctx, R.string.link_code_bad, Toast.LENGTH_SHORT).show()
        }
    }
    if (!busy) Handover.words(ctx, t, came)?.let { Caption(it) }
    Caption(stringResource(R.string.handover_replaces))
}

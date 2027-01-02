package com.oneuibook.siren.next.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Caption
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.browse.ItemMenu
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.output.WiredLossless
import com.oneuibook.siren.next.spotify.soloist.LosslessPlayer
import com.oneuibook.siren.next.spotify.soloist.SoloistView
import com.oneuibook.siren.next.spotify.soloist.SpotifyLossless
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist.Job
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist.Step

internal const val TAG_LOSSLESS = "spotify_lossless"
internal const val TAG_EVEN = "spotify_lossless_even"

/** A [SoloistView.Line] in the user's language. */
internal fun words(c: Context, l: SoloistView.Line): String =
    c.getString(l.id, *l.with.map { if (it is SoloistView.Line) words(c, it) else it }.toTypedArray())

@Composable
internal fun words(l: SoloistView.Line): String = stringResource(l.id, *l.with.map { if (it is SoloistView.Line) words(it) else it }.toTypedArray())

/** One of Spotify's own pages, in the browser. */
internal fun openPage(c: Context, url: String) { runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }

/**
 * Spotify 무손실 in 설정 > 소리: one switch with one line under it, and a row more only while there is something to do. A row
 * that is not to be had says why; a release build has none.
 */
@Composable
internal fun LosslessGroup(m: BrowseModel) {
    val l = (LocalContext.current.applicationContext as? SirenApp)?.lossless ?: return
    if (!l.offered) return
    val title = stringResource(R.string.sol_title)
    val missing = l.missing
    val p = l.player
    Group(null) {
        if (missing != null || p == null) Box(Modifier.testTag(TAG_LOSSLESS).alpha(0.45f)) {
            GroupRow(title, BIcon.WAVE, stringResource(missing ?: R.string.sol_not_in_build), trailing = {})
        } else if (!m.loggedIn() && !p.soloist.on) Box(Modifier.testTag(TAG_LOSSLESS)) {
            GroupRow(title, BIcon.WAVE, stringResource(R.string.sol_need_siren), { m.open(Route.Settings("account")) })
        } else Rows(m, l, p, title)
    }
}

@Composable
private fun Rows(m: BrowseModel, l: SpotifyLossless, p: LosslessPlayer, title: String) {
    val s = p.soloist
    val v = SoloistView(s)
    Box(Modifier.testTag(TAG_LOSSLESS)) {
        GroupRow(title, BIcon.WAVE, words(v.status)) {
            OneUiSwitch(s.on) { on ->
                p.use(on)
                if (on && !(s.hasFile && s.hasKey && s.step != Step.PAIRING)) l.setup = true
            }
        }
    }
    when (v.way) {
        SoloistView.Way.SET_UP -> if (s.step == Step.SIGNED_OUT) GroupRow(stringResource(R.string.connect_spotify), BIcon.LINK, onClick = { m.open(Route.Settings("account")) })
            else GroupRow(stringResource(R.string.sol_go_on), BIcon.CHECK, onClick = { l.setup = true })
        SoloistView.Way.RETRY -> GroupRow(stringResource(R.string.retry), BIcon.REPEAT, onClick = { s.tryAgain() })
        SoloistView.Way.PAIR -> GroupRow(stringResource(R.string.sol_pair_again), BIcon.LINK, onClick = { s.pair(); l.setup = true })
        // (the program's own row, below)
        SoloistView.Way.FETCH, null -> {}
    }
    if (s.on && s.hasFile && s.hasKey) {
        val even = WiredLossless.state.collectAsState().value.evened
        Box(Modifier.testTag(TAG_EVEN)) { GroupRow(stringResource(R.string.sol_even), BIcon.SLIDERS, stringResource(R.string.sol_even_note)) { OneUiSwitch(even, onChange = p::even) } }
    }
    // (what is on its way, or did not come, stands where the button that asked for it stood)
    val asked = s.job == Job.FETCH || s.job == Job.FILE || s.refused?.first == Job.FETCH || s.refused?.first == Job.FILE || s.hasNew
    val soon = v.soon
    if (s.hasFile) when {
        asked -> v.file?.let { ProgramRow(s, v, words(it), s.job == Job.FETCH || s.refused?.first == Job.FETCH) }
        v.way == SoloistView.Way.FETCH -> ProgramRow(s, v, null, true)
        soon != null -> ProgramRow(s, v, stringResource(R.string.sol_soon, soon.toInt()), true)
    }
    if (l.hint.due) GroupRow(stringResource(R.string.sol_how_open), BIcon.INFO, stringResource(R.string.sol_not_lossless), { l.setup = true })
    if (s.hasFile || s.hasKey) GroupRow(stringResource(R.string.sol_more), BIcon.SLIDERS, onClick = { m.open(Route.Settings(PAGE_LOSSLESS)) })
}

/** The program and its one button ([SoloistView.fetch]: get it anew, stop, try again): nothing but a press of it has anything fetched. */
@Composable
private fun ProgramRow(s: SpotifySoloist, v: SoloistView, says: String?, can: Boolean) {
    if (can) GroupRow(words(v.fetch), BIcon.DOWNLOAD, says, { if (s.job == Job.FETCH) s.stopFetching() else s.fetch() })
    else GroupRow(says.orEmpty(), BIcon.DOWNLOAD)
}

internal const val PAGE_LOSSLESS = "lossless"

/** 자세히: the program and its days, another account, all of it taken away, and what Spotify's program does by itself. */
@Composable
internal fun LosslessPage(m: BrowseModel) {
    val ctx = LocalContext.current
    val l = (ctx.applicationContext as? SirenApp)?.lossless ?: return
    val p = l.player?.takeIf { l.offered } ?: return
    val s = p.soloist
    val v = SoloistView(s)
    val still = s.job == null
    Group(null) {
        v.file?.let { GroupRow(stringResource(R.string.sol_program), BIcon.INFO, words(it), trailing = {}) }
        GroupRow(words(v.fetch), BIcon.DOWNLOAD, onClick = if (still || s.job == Job.FETCH) ({ if (s.job == Job.FETCH) s.stopFetching() else s.fetch() }) else null)
        if (s.hasFile && s.hasKey) GroupRow(stringResource(R.string.sol_pair_other), BIcon.LINK, onClick = if (still) ({ if (!s.on) p.use(true); s.pair(); l.setup = true }) else null)
    }
    Group(null) {
        val ask = stringResource(R.string.sol_erase_ask); val note = stringResource(R.string.sol_erase_note)
        val yes = stringResource(R.string.sol_erase_yes); val no = stringResource(R.string.cancel)
        GroupRow(stringResource(R.string.sol_erase), BIcon.CLOSE, onClick = if (still || s.job == Job.FETCH) ({
            m.menu.ask(ItemMenu.Ask(ask, note, null, yes, no, BIcon.CLOSE) { if (it) { p.erase(); m.back() } })
        }) else null)
    }
    Group(null) { GroupRow(stringResource(R.string.sol_notices), BIcon.GLOBE, onClick = { openPage(ctx, SoloistView.NOTICES_PAGE) }) }
    Caption(stringResource(R.string.sol_net_note))
}

/** Once a day while Siren is on the screen: the program's days are few, or over (its button is in 설정 > 소리). */
@Composable
internal fun LosslessAge(app: SirenApp) {
    val l = app.lossless
    val s = l.player?.takeIf { l.offered }?.soloist ?: return
    LifecycleResumeEffect(s.on, s.version, s.trouble) {
        l.tellAge()?.let { app.browse.menu.say(words(app, it)) }
        onPauseOrDispose { }
    }
}

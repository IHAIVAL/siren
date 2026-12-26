package com.oneuibook.siren.next.desktop.screens.tour

import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseMode
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Mark
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.SourceBadge
import com.oneuibook.siren.next.browse.SquircleShape
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.Dialog
import com.oneuibook.siren.next.desktop.design.Note
import com.oneuibook.siren.next.desktop.design.STRONG
import com.oneuibook.siren.next.desktop.design.SettingRow
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.Toggle
import com.oneuibook.siren.next.desktop.design.WIDE_DIALOG
import com.oneuibook.siren.next.desktop.design.WordButton
import com.oneuibook.siren.next.desktop.design.Words
import com.oneuibook.siren.next.desktop.design.hit
import com.oneuibook.siren.next.desktop.design.ink
import com.oneuibook.siren.next.desktop.design.pick
import com.oneuibook.siren.next.desktop.design.soft
import com.oneuibook.siren.next.desktop.screens.settings.Setting
import com.oneuibook.siren.next.desktop.screens.settings.YtmAccount
import com.oneuibook.siren.next.settings.NEW
import com.oneuibook.siren.next.ytm.YtmFallback

internal const val TAG_TOUR_NEXT = "pc_tour_next"
internal const val TAG_TOUR_BACK = "pc_tour_back"
/** One of the services to pick from; the picked one is `selected`. */
internal const val TAG_TOUR_PICK = "pc_tour_pick"

/**
 * What Siren does and how its services are connected, one step at a time in a dialog: by itself the first time Siren is opened on a
 * PC, and again from 설정 > 정보 (docs/PC_FEATURES_PLAN.md 10.7 T1). The order is the phone's (its settings/Tour.kt).
 */
internal object AppTour {
    /** The phone's name for it: this device's own, in no backup. */
    const val SEEN = "tour_seen_v2"

    enum class Step(val icon: BIcon, val title: Int, val body: Int) {
        MUSIC(BIcon.STORAGE, R.string.tour_welcome_t, R.string.pc_tour_music_b),
        LYRICS(BIcon.LYRICS, R.string.pc_tour_lyrics_t, R.string.pc_tour_lyrics_b),
        COVERS(BIcon.VIDEO, R.string.pc_tour_covers_t, R.string.pc_tour_covers_b),
        LINK(BIcon.DEVICE, R.string.link_title, R.string.pc_tour_link_b),
        SERVERS(BIcon.GLOBE, R.string.pc_tour_server_t, R.string.pc_tour_server_b),
        LOSSLESS(BIcon.HEADPHONES, R.string.sol_title, R.string.pc_tour_lossless_b),
        MAIN(BIcon.PROFILE, R.string.tour_main_t, R.string.pc_tour_main_b),
        SPOTIFY(BIcon.INFINITY, R.string.pc_tour_spotify_t, R.string.pc_tour_spotify_setup),
        YTM(BIcon.LINK, R.string.tour_ytm_t, R.string.pc_tour_ytm_b),
    }

    /** The steps while the pages show [mode]: the sign-ins are those of the services in it. */
    fun steps(mode: BrowseMode): List<Step> = Step.entries.filter {
        when (it) {
            Step.SPOTIFY -> mode == BrowseMode.SPOTIFY || mode == BrowseMode.UNIFIED
            Step.YTM -> mode != BrowseMode.LOCAL
            else -> true
        }
    }

    /** Whether it opens by itself, asked once a start: only the first time on a PC Siren is new on ([usedBefore]). */
    fun first(prefs: SharedPreferences, usedBefore: Boolean): Boolean {
        if (prefs.getBoolean(SEEN, false)) return false
        prefs.edit().putBoolean(SEEN, true).apply()
        return !usedBefore
    }

    /** Spotify is among what the pages show, and has no Client ID yet: its first setup comes after the tour. */
    fun needsSetup(app: PcApp): Boolean = Step.SPOTIFY in steps(app.browse.mode) && !app.auth.configured
}

/** The row of 설정 > 정보 that opens it again. */
internal fun tourRow(app: PcApp): Setting = Setting.Own(R.string.tour_title, R.string.pc_tour_row) {
    SettingRow(stringResource(R.string.tour_title), stringResource(R.string.pc_tour_row)) { WordButton(stringResource(R.string.pc_set_open)) { app.shell.tour = AppTour.Step.MUSIC } }
}

@Composable
internal fun AppTourDialog(app: PcApp, step: AppTour.Step) {
    val m = app.browse
    val look = LocalLook.current
    val steps = AppTour.steps(m.mode)
    val at = steps.indexOf(step).coerceAtLeast(0)
    val go = remember { FocusRequester() }
    /** What is done once it is shut. */
    var then by remember { mutableStateOf({}) }
    Dialog("tour", stringResource(R.string.tour_title), stringResource(R.string.pc_tour_step, at + 1, steps.size), null, { app.shell.tour = null; then() }, WIDE_DIALOG, first = go, beside = false) { dismiss ->
        // (one height for all of them: the buttons stay under the mouse)
        Column(Modifier.fillMaxWidth().heightIn(min = 300.dp).padding(horizontal = 10.dp)) {
            Row(Modifier.padding(top = 6.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).background(look.pick, SquircleShape), contentAlignment = Alignment.Center) { Icon(step.icon, look.accent, Modifier.size(22.dp)) }
                Words(stringResource(step.title), ink(Sizes.SECTION, look.text, STRONG), Modifier.padding(start = 14.dp), lines = 2)
            }
            StepBody(app, step)
        }
        Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            WordButton(stringResource(if (at == 0) R.string.tour_skip else R.string.tour_prev), Modifier.testTag(TAG_TOUR_BACK)) { if (at == 0) dismiss() else app.shell.tour = steps[at - 1] }
            Row(Modifier.weight(1f), Arrangement.Center) {
                for (i in steps.indices) Spacer(Modifier.padding(horizontal = 3.dp).size(6.dp).background(if (i == at) look.accent else look.soft, CircleShape))
            }
            val last = at == steps.lastIndex
            val setup = last && AppTour.needsSetup(app)
            if (setup) WordButton(stringResource(R.string.upd_later), Modifier.padding(end = 8.dp), onClick = dismiss)
            // (one button through all the steps: the keyboard stays on it, and Enter goes on)
            WordButton(stringResource(if (!last) R.string.tour_next else if (setup) R.string.setup_spotify else R.string.tour_done), Modifier.testTag(TAG_TOUR_NEXT).focusRequester(go), main = true) {
                if (!last) app.shell.tour = steps[at + 1]
                else { if (setup) then = { app.shell.leave(); m.open(Route.Settings("guide")) }; dismiss() }
            }
        }
    }
}

@Composable
private fun ColumnScope.StepBody(app: PcApp, step: AppTour.Step) {
    val m = app.browse
    val signed = m.refresh >= 0 && m.loggedIn()
    val said = when {
        step != AppTour.Step.SPOTIFY -> step.body
        signed -> R.string.pc_tour_spotify_in
        app.auth.configured -> R.string.pc_tour_spotify_connect
        else -> step.body
    }
    Words(stringResource(said), ink(Sizes.BODY, LocalLook.current.text, line = 1.5f), lines = 12)
    when (step) {
        AppTour.Step.MUSIC -> {
            val folders = app.folders.scan.collectAsState().value.folders.size
            val songs = app.folders.state.collectAsState().value.songs.size
            Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                WordButton(stringResource(R.string.net_add_folder), icon = BIcon.PLUS) { app.addFolder() }
                if (folders > 0) Note(stringResource(R.string.pc_tour_music_has, folders, songs), Modifier.padding(start = 12.dp))
            }
        }
        AppTour.Step.SERVERS -> WordButton(stringResource(R.string.pc_server_add), Modifier.padding(top = 16.dp), BIcon.PLUS) { app.shell.server = NEW }
        AppTour.Step.MAIN -> for (mode in listOf(BrowseMode.SPOTIFY, BrowseMode.YTM, BrowseMode.UNIFIED)) Pick(mode, m.mode == mode) { m.pickMode(mode) }
        AppTour.Step.SPOTIFY -> {
            if (!signed && app.auth.configured) WordButton(stringResource(R.string.connect_spotify), Modifier.padding(top = 16.dp)) { app.account.signIn() }
            var on by remember { mutableStateOf(YtmFallback.chosen(m.prefs)) }
            val name = stringResource(R.string.fallback_mode)
            SettingRow(name, stringResource(R.string.pc_tour_fallback_b), Modifier.padding(top = 10.dp), line = false) {
                Toggle(on, name) { on = it; YtmFallback.set(m.prefs, it); app.local.queueChanged() }
            }
        }
        AppTour.Step.YTM -> Column(Modifier.padding(top = 10.dp)) { YtmAccount(app, tour = true) }
        else -> {}
    }
}

/** One thing the pages can show: its mark, its name, and what it takes. */
@Composable
private fun Pick(mode: BrowseMode, picked: Boolean, onPick: () -> Unit) {
    val look = LocalLook.current
    val name = stringResource(when (mode) { BrowseMode.SPOTIFY -> R.string.nav_source_spotify; BrowseMode.YTM -> R.string.nav_source_ytm; else -> R.string.nav_source_all })
    val note = stringResource(when (mode) { BrowseMode.SPOTIFY -> R.string.tour_main_spotify; BrowseMode.YTM -> R.string.tour_main_ytm; else -> R.string.pc_tour_main_all })
    Row(Modifier.fillMaxWidth().padding(top = 8.dp).testTag(TAG_TOUR_PICK).semantics { selected = picked }.hit(onPick, mark = Mark.BUTTON)
        .background(if (picked) look.pick else look.soft, SquircleShape).border(1.5.dp, if (picked) look.accent else Color.Transparent, SquircleShape)
        .padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        val source = mode.source
        if (source != null) SourceBadge(source, Modifier.size(28.dp))
        else Box(Modifier.size(28.dp).background(look.accent, CircleShape), contentAlignment = Alignment.Center) { Icon(BIcon.UNIFIED, Color.White, Modifier.size(16.dp)) }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Words(name, ink(Sizes.BODY, look.text, STRONG))
            Words(note, ink(12.5f, look.text2), lines = 2)
        }
        if (picked) Icon(BIcon.CHECK, look.accent, Modifier.size(16.dp))
    }
}

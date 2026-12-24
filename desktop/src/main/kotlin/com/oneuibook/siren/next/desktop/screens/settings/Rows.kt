package com.oneuibook.siren.next.desktop.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.HomePrefs
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.UnifiedRow
import com.oneuibook.siren.next.browse.sourceName
import com.oneuibook.siren.next.core.ffi.coreVersion
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.PcUpdate
import com.oneuibook.siren.next.desktop.VERSION
import com.oneuibook.siren.next.desktop.design.IconButton
import com.oneuibook.siren.next.desktop.design.Note
import com.oneuibook.siren.next.desktop.design.Ordered
import com.oneuibook.siren.next.desktop.design.SettingHead
import com.oneuibook.siren.next.desktop.design.SettingRow
import com.oneuibook.siren.next.desktop.design.Toggle
import com.oneuibook.siren.next.desktop.design.WordButton
import com.oneuibook.siren.next.desktop.design.WordLink
import com.oneuibook.siren.next.desktop.design.Words
import com.oneuibook.siren.next.desktop.design.hit
import com.oneuibook.siren.next.desktop.design.ink
import com.oneuibook.siren.next.desktop.design.named
import com.oneuibook.siren.next.desktop.screens.pc.TAG_FOLDER
import com.oneuibook.siren.next.playback.PlayOrder
import com.oneuibook.siren.next.settings.AppPrefs
import com.oneuibook.siren.next.state.Source
import java.io.File

/** The user's folders, and what is going on in them. */
@Composable
internal fun MusicFolders(app: PcApp) {
    val scan by app.folders.scan.collectAsState()
    val lib by app.folders.state.collectAsState()
    for (f in scan.folders) SettingRow(File(f).name.ifEmpty { f }, f, Modifier.testTag(TAG_FOLDER), BIcon.STORAGE) {
        IconButton(BIcon.CLOSE, stringResource(R.string.pc_folder_out), ink = LocalLook.current.text2, size = 11) { app.folders.useFolders(app.folders.scan.value.folders - f) }
    }
    Row(Modifier.padding(top = 12.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        WordButton(stringResource(R.string.pc_folder_add), icon = BIcon.PLUS, main = scan.folders.isEmpty()) { app.addFolder() }
        if (scan.folders.isNotEmpty()) {
            WordButton(stringResource(R.string.pc_read_again), Modifier.padding(start = 8.dp), enabled = scan.unread == null) { app.folders.reload() }
            val left = scan.unread
            Note(if (left == null) stringResource(R.string.pc_songs, lib.songs.size) else if (left == 0) stringResource(R.string.pc_looking) else stringResource(R.string.pc_reading, left), Modifier.padding(start = 14.dp))
        }
    }
    Note(stringResource(R.string.pc_folders_note))
}

/** Which source a song plays from where more than one has it. */
@Composable
internal fun PlaysFrom(app: PcApp) {
    val prefs = app.browse.prefs
    Note(stringResource(R.string.play_order_note), Modifier.padding(bottom = 6.dp))
    Ordered(remember { PlayOrder.of(prefs).map { it.prefix } }, { stringResource(sourceName(Source.ofPrefix(it)!!)) }, { l -> PlayOrder.set(prefs, l.mapNotNull(Source::ofPrefix)) })
}

/** The app's colour. (A PC has none of the system's, and the wheel for one of one's own has not come over.) */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Accents(app: PcApp) {
    val m = app.browse
    val look = LocalLook.current
    val now by m.app.accentKey.collectAsState()
    SettingRow(stringResource(R.string.set_accent), stringResource(R.string.accent_note), line = false)
    FlowRow(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (k in AppPrefs.KEYS) if (k != "dynamic" && k != "custom") {
            val c = m.app.accent(app, look.dark, k, m.coverAccent)
            val name = stringResource(AppPrefs.LABELS[AppPrefs.KEYS.indexOf(k)])
            Box(Modifier.size(36.dp).hit({ m.app.setAccent(k) }, name).named(name).semantics { selected = k == now }.then(if (k == now) Modifier.border(2.dp, c, CircleShape) else Modifier), contentAlignment = Alignment.Center) {
                Box(Modifier.size(26.dp).background(c, CircleShape), contentAlignment = Alignment.Center) { if (k == now) Icon(BIcon.CHECK, Color.White, Modifier.size(14.dp)) }
            }
        }
    }
}

/** What home shows and in which order, the chosen mode's (the phone's HomeRowsSetting: there two lists, here one). */
@Composable
internal fun HomeRows(app: PcApp) {
    val m = app.browse
    var version by remember { mutableIntStateOf(0) }
    fun changed() { version++; m.refresh++ }
    @Composable fun Recap() {
        val name = stringResource(R.string.home_recap)
        SettingRow(name) { Toggle(version >= 0 && m.homePrefs.on("recap"), name) { m.homePrefs.set("recap", it); changed() } }
    }
    if (m.unified) {
        val home = m.unifiedHome
        val names = UnifiedRow.entries.associate { it.name to stringResource(it.title) }
        fun row(id: String) = UnifiedRow.valueOf(id)
        Recap()
        Ordered(remember(version) { home.order().map { it.name } }, { names.getValue(it) }, { l -> home.setOrder(l.map(::row)); changed() },
            note = { id -> row(id).source?.let { stringResource(sourceName(it)) } }, faint = { version >= 0 && !home.on(row(it)) }) { id ->
            Toggle(version >= 0 && home.on(row(id)), names.getValue(id), Modifier.padding(start = 10.dp)) { home.set(row(id), it); changed() }
        }
    } else {
        val hp = m.homePrefs
        val names = mapOf("recap" to R.string.home_recap, "recent" to R.string.home_recent, "today" to R.string.home_today, "newforyou" to R.string.home_new_for_you, "playlists" to R.string.home_playlists,
            "foryou" to R.string.home_heard, "liked" to R.string.lib_liked, "savedalbums" to R.string.exp_saved_albums, "artists" to R.string.home_artists, "artistrecords" to R.string.home_artist_records_rows,
            "newalbums" to R.string.exp_new_albums, "charts" to R.string.home_charts).mapValues { stringResource(it.value) }
        val order = remember(version) { hp.order() }
        Ordered(order, { names.getValue(it) }, { hp.setOrder(it); changed() }, faint = { version >= 0 && it in HomePrefs.ROWS && !hp.on(it) }) { id ->
            if (id in HomePrefs.ROWS) Toggle(version >= 0 && hp.on(id), names.getValue(id), Modifier.padding(start = 10.dp)) { hp.set(id, it); changed() }
        }
        SettingHead(stringResource(R.string.set_home_sections))
        for (id in HomePrefs.ROWS - order.toSet()) SettingRow(names.getValue(id)) { Toggle(version >= 0 && hp.on(id), names.getValue(id)) { hp.set(id, it); changed() } }
    }
    WordButton(stringResource(R.string.home_order_reset), Modifier.padding(top = 14.dp)) { if (m.unified) m.unifiedHome.resetOrder() else m.prefs.edit().remove("home_order").apply(); changed() }
}

// ---- this Siren

@Composable
internal fun ThisSiren(app: PcApp) {
    app.missing.takeIf { it.isNotEmpty() }?.let { Note(app.missingLine(it), Modifier.padding(bottom = 6.dp)) }
    app.notPlaced?.let { Note(it, Modifier.padding(bottom = 6.dp)) }
    SettingRow("Siren PC $VERSION", "core " + remember { runCatching { coreVersion() }.getOrDefault("?") } + "\n" + stringResource(R.string.pc_report_note)) {
        WordButton(stringResource(R.string.pc_report)) { copy(app.report()); app.say(app.getString(R.string.copied)) }
    }
}

/** What is known of newer versions, and what a press does about it. Nothing is fetched or replaced without one. */
@Composable
internal fun Updates(app: PcApp) {
    val step by app.update.step.collectAsState()
    val installed = app.home.installed
    val check = stringResource(R.string.upd_check)
    val again = stringResource(R.string.pc_set_check)
    when (val s = step) {
        PcUpdate.Step.Idle -> SettingRow(check) { WordButton(again) { app.update.look() } }
        PcUpdate.Step.Asking -> SettingRow(check, "…")
        PcUpdate.Step.Latest -> SettingRow(check, stringResource(R.string.upd_latest)) { WordButton(again) { app.update.look() } }
        is PcUpdate.Step.Found -> SettingRow(stringResource(R.string.upd_available, s.release.version), stringResource(R.string.pc_update_note)) {
            WordButton(if (installed) stringResource(R.string.pc_update_fetch, (s.release.bytes / 1_000_000).toInt()) else stringResource(R.string.pc_update_page), main = true) { if (installed) app.update.fetch(s.release) else app.web(s.release.page) }
        }
        is PcUpdate.Step.Fetching -> SettingRow(stringResource(R.string.upd_downloading), "${(s.done * 100).toInt()}%")
        is PcUpdate.Step.Ready -> SettingRow(stringResource(R.string.pc_update_ready, s.version)) {
            WordButton(stringResource(R.string.pc_update_restart), main = true) { if (!app.update.replace(app.tray.quit)) app.say(app.getString(R.string.pc_fell_back)) }
        }
        is PcUpdate.Step.Failed -> SettingRow(s.release?.let { stringResource(R.string.upd_available, it.version) } ?: check, stringResource(when (s.why) {
            PcUpdate.Why.REACH -> if (s.release == null) R.string.upd_failed else R.string.pc_update_broken
            PcUpdate.Why.WRONG -> R.string.pc_update_wrong
            PcUpdate.Why.ROOM -> R.string.pc_no_room
        })) { WordButton(stringResource(R.string.retry)) { s.release?.let { app.update.fetch(it) } ?: app.update.look() } }
    }
    if (!installed) return
    var auto by remember { mutableStateOf(app.prefs.getBoolean(PcUpdate.AUTO, true)) }
    val name = stringResource(R.string.upd_auto)
    SettingRow(name, stringResource(R.string.pc_update_note)) { Toggle(auto, name) { auto = it; app.prefs.edit().putBoolean(PcUpdate.AUTO, it).apply() } }
}

/** Onto this PC, or away from it. */
@Composable
internal fun Place(app: PcApp) {
    val home = app.home
    if (home.here == null) return
    if (home.installed) {
        SettingRow(stringResource(R.string.pc_leave_row), stringResource(R.string.pc_leave_row_note)) { WordButton(stringResource(R.string.pc_leave)) { runCatching { home.askToLeave() } } }
        return
    }
    val there = remember { home.version() }
    SettingRow(stringResource(R.string.pc_place), listOfNotNull(there?.let { stringResource(R.string.pc_place_over, it, VERSION) }, stringResource(R.string.pc_place_note)).joinToString("\n")) {
        WordButton(stringResource(R.string.pc_set_install), main = true) {
            if (!home.speakable()) app.say(app.getString(R.string.pc_place_name))
            else if (app.missing.isNotEmpty()) app.say(app.missingLine(app.missing))
            else if (home.root.apply { mkdirs() }.usableSpace < 1_500_000_000) app.say(app.getString(R.string.pc_no_room))
            else if (runCatching { home.start(home.here, "--place", "${ProcessHandle.current().pid()}") }.isSuccess) app.tray.quit()
        }
    }
}

@Composable
internal fun LabelTest(app: PcApp) {
    val said = app.label
    SettingRow(stringResource(R.string.pc_label), stringResource(R.string.pc_label_note) + if (said.isNullOrEmpty()) "" else "\n$said") {
        WordButton(stringResource(if (said == "") R.string.pc_label_reading else R.string.pc_set_try), enabled = said != "") { app.tryLabel() }
    }
}

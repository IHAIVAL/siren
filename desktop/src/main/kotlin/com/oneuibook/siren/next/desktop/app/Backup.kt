package com.oneuibook.siren.next.desktop.app

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BrowseMode
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.SearchScope
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.PcLanguage
import com.oneuibook.siren.next.settings.AppPrefs
import com.oneuibook.siren.next.settings.CanvasLook
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.settings.SettingsBackup
import com.oneuibook.siren.next.state.Source
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** The settings to a file and back: the phone's own file (docs/PC_FEATURES_PLAN.md 5.6), so that either reads the other's. */
internal fun PcApp.backup() = SettingsBackup(prefs, File(cacheDir, "lyrics"), filesDir)

/** Asks where, and writes them there. Not on the window's thread. */
internal fun PcApp.saveBackup() {
    val said = runCatching {
        val day = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)
        val f = windows.save(getString(R.string.backup_export), "siren-settings-$day.json", getString(R.string.pc_backup_kind), "json") ?: return
        // (a file that is there already goes only when the new one is whole)
        val part = File(f.path + ".part")
        try {
            val songs = part.outputStream().use { backup().writeTo(it) }
            Files.move(part.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING)
            songs
        } finally { part.delete() }
    }.getOrDefault(-1)
    say(when {
        said < 0 -> getString(R.string.action_failed)
        said > 0 -> getString(R.string.backup_saved_lyrics, said)
        else -> getString(R.string.backup_saved)
    })
}

/** Asks which, and takes what it holds. Not on the window's thread. */
internal fun PcApp.takeBackup() {
    val f = runCatching { windows.open(getString(R.string.backup_import), getString(R.string.pc_backup_kind), listOf("json")) }
        .getOrElse { say(getString(R.string.action_failed)); return }.firstOrNull() ?: return
    val got = runCatching { f.inputStream().use { backup().readFrom(it) } }.getOrNull() ?: run { say(getString(R.string.backup_bad_file)); return }
    main.post {
        settingsRestored()
        say(if (got.songs > 0) getString(R.string.backup_restored_lyrics, got.settings, got.songs) else getString(R.string.backup_restored, got.settings))
    }
}

/** The settings were put in from outside: what read them before reads them again, and the window is drawn anew. On the window's thread. */
internal fun PcApp.settingsRestored() {
    val p = prefs
    browse.app.run {
        setTheme(p.getString(AppPrefs.THEME, theme.value)!!)
        setAccent(p.getString(AppPrefs.ACCENT, accentKey.value)!!)
        setRgb(p.getInt(AppPrefs.ACCENT_RGB, rgb.value))
    }
    Looks.load(p)
    CanvasLook.load(p)
    val all = p.getBoolean(BrowseModel.PREF_UNIFIED, false)
    Source.ofPrefix(p.getString("source", "")!!)?.let { browse.pickSource(it) }
    if (all && browse.source != Source.LOCAL) browse.pickMode(BrowseMode.UNIFIED)
    SearchScope.of(p.getString(SearchScope.PREF, null))?.let { browse.search.pick(it) }
    // (the timing of the songs on the screen; the others' is read when they come)
    val shown = store.value.let { s -> listOfNotNull(s.track) + s.upNext }.map { it.id }
    for (id in shown) lyricOffsets.kept(id).let { (shift, start) -> lyricOffsets.putKept(id, shift, start) { it.run() } }
    local.soundChanged(); local.queueChanged()
    val l = p.getString(PcLanguage.PREF, language.now)!!
    if (l != language.now && l in PcLanguage.ALL) speak(l, keepLyrics = true)
    else { folders.regroup(); browse.refresh++ }
    // (the lyrics in the file are on the disk now: they are read from there, not looked for)
    lyrics.reset(store.value, false)
    if (browse.stack().lastOrNull() is Route.Settings || browse.stack().isEmpty() && browse.tab == Tab.SETTINGS) shell.settingsAgain = "storage"
    shell.anew++
}

package com.oneuibook.siren.next.desktop.screens.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.PcLibrary
import com.oneuibook.siren.next.desktop.PcTray
import com.oneuibook.siren.next.desktop.TEST_APP
import com.oneuibook.siren.next.desktop.Touch
import com.oneuibook.siren.next.desktop.screens.tour.tourRow
import com.oneuibook.siren.next.local.LocalSound
import com.oneuibook.siren.next.local.ReplayGain
import com.oneuibook.siren.next.settings.AppPrefs
import com.oneuibook.siren.next.spotify.soloist.SoloistView
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmFallback

/**
 * Everything there is to set on the PC, part by part, in one list: the pages are drawn from it and the search looks through it.
 * [guide]: the first setup of Spotify is asked for.
 */
internal fun settingsOf(app: PcApp, guide: Boolean): Map<Part, List<Settings>> {
    val m = app.browse
    val prefs = m.prefs
    /** The songs that play hear of it at once. */
    val heard: (Boolean) -> Unit = { app.local.soundChanged(); app.local.queueChanged() }
    return linkedMapOf(
        // (first: who has another Siren needs nothing of the long setup below)
        Part.ACCOUNTS to listOf(
            handoverRows(app),
            Settings(R.string.nav_source_spotify, Setting.Own(R.string.set_spotify_account, R.string.connect_spotify, R.string.reconnect, R.string.logout, R.string.guide_title) { SpotifyAccount(app, guide) }),
            *syncRows(app).toTypedArray(),
            *spotifyWebRows(app).toTypedArray(),
            Settings(R.string.nav_source_ytm, Setting.Own(R.string.set_ytm_account, R.string.ytm_signin, R.string.logout) { YtmAccount(app) })) + statsRows(app),
        Part.GENERAL to generalRows(app) + infoRows(app),
        Part.FOLDERS to listOf(Settings(null, Setting.Own(R.string.pc_folders, R.string.pc_folder_add, R.string.pc_read_again, R.string.pc_folders_note) { MusicFolders(app) })) + serverRows(app) +
            Settings(null, Setting.Switch(PcLibrary.MERGE, true, R.string.merge_discs, R.string.merge_discs_note) { app.folders.regroup() }),
        Part.LINK to linkRows(app),
        Part.PLAYBACK to listOf(
            Settings(R.string.play_order, Setting.Own(R.string.play_order, R.string.play_order_note) { PlaysFrom(app) },
                Setting.Switch(YtmFallback.PREF, true, R.string.fallback_mode, if (YtmAuth.signedIn) R.string.fallback_mode_note else R.string.fallback_needs_ytm, heard)),
            Settings(R.string.grp_listening,
                Setting.Amount(R.string.crossfade, LocalSound.XFADE_MAX_S, R.string.crossfade_note, now = { LocalSound.crossfadeMs(prefs) / 1000 }, says = { if (it <= 0) stringResource(R.string.eq_state_off) else stringResource(R.string.crossfade_s, it) }) {
                    prefs.edit().putInt(LocalSound.PREF_XFADE, it).apply(); heard(true)
                },
                Setting.Switch(LocalSound.PREF_GAPLESS, true, R.string.gapless, then = heard),
                Setting.Switch(LocalSound.PREF_FADE_PAUSE, false, R.string.fade_pause, then = heard),
                Setting.Switch(ReplayGain.PREF, ReplayGain.on(prefs), R.string.bpa_replaygain, then = heard),
                Setting.Choice(R.string.pc_set_level_by, listOf(ReplayGain.MODE_TRACK to R.string.rg_mode_track, ReplayGain.MODE_ALBUM to R.string.rg_mode_album), there = { ReplayGain.on(prefs) }, now = { ReplayGain.mode(prefs) }) {
                    prefs.edit().putString(ReplayGain.PREF_MODE, it).apply(); heard(true)
                },
                Setting.Switch(LocalSound.PREF_YTM_EVEN, LocalSound.ytmEven(prefs), R.string.ytm_even, R.string.ytm_even_note, heard))) + scrobbleRows(app),
        Part.SOUND to listOf(Settings(null, Setting.Own(R.string.sol_title, R.string.sol_off, R.string.sol_setup, R.string.sol_erase, R.string.sol_program) { Lossless(app) })) + soundRows(app, heard),
        Part.LYRICS to lyricsRows(app),
        Part.LOOK to listOf(Settings(null,
            Setting.Choice(R.string.set_theme, AppPrefs.THEMES.zip(listOf(R.string.theme_system, R.string.theme_light, R.string.theme_dark)), now = { m.app.theme.value }) { m.app.setTheme(it) },
            Setting.Own(R.string.set_accent, R.string.accent_note, R.string.accent_custom, R.string.accent_dynamic) { Accents(app) },
            *groundRows(app), zoomRow(app),
            Setting.Turn(R.string.pc_menu_auto, R.string.pc_menu_auto_note, { app.shell.autoHide }) { app.shell.autoHide(it) })) + textRows(app) + playerRows(app) + CoverRows(app) + VideoRows(app),
        Part.HOME to listOf(Settings(null, Setting.Own(R.string.set_home_sections, R.string.home_order, R.string.home_order_reset) { HomeRows(app) }), homeLookRows(app)),
        Part.WINDOW to listOf(Settings(null,
            Setting.Switch(PcTray.KEEP, false, R.string.pc_close_to_tray, R.string.pc_close_to_tray_note),
            Setting.Switch(Touch.AS_FINGER, false, R.string.pc_mouse_finger, R.string.pc_mouse_finger_note), keysRow(app))),
        Part.STORAGE to aheadRows(app) + storageRows(app) + backupRows(app),
        Part.ABOUT to listOf(
            Settings(null, Setting.Own(R.string.version, R.string.pc_report, R.string.pc_report_note) { ThisSiren(app) }, *newsRows(app), tourRow(app)),
            Settings(R.string.upd_group, Setting.Own(R.string.upd_check, R.string.upd_group, R.string.upd_auto, R.string.pc_update_note) { Updates(app) }),
            Settings(null, Setting.Own(R.string.pc_place, R.string.pc_leave_row, R.string.pc_place_note) { Place(app) }),
            Settings(R.string.licenses, Setting.Own(R.string.licenses, R.string.licenses_note, R.string.licenses_list, R.string.licenses_source, R.string.about_note) { LicenseRows(app) }),
            *(if (TEST_APP) arrayOf(Settings(R.string.pc_set_tests, Setting.Own(R.string.pc_label, R.string.pc_label_note) { LabelTest(app) })) else emptyArray())),
    )
}

/** What of [all] has every word of [query] somewhere in its name or in what is said of it; a part's name brings all that is in it. */
internal fun found(all: Map<Part, List<Settings>>, query: String, text: (Int) -> String): Map<Part, List<Settings>> {
    val words = query.lowercase().split(' ').filter { it.isNotEmpty() }
    fun has(said: List<Int>) = said.joinToString("\n", transform = text).lowercase().let { t -> words.all { it in t } }
    return all.mapValues { (part, groups) ->
        if (has(listOf(part.title))) groups else groups.mapNotNull { g ->
            val l = if (g.title != null && has(listOf(g.title))) g.all.toList() else g.all.filter { s -> has(listOfNotNull(s.name, s.note) + s.words) }
            if (l.isEmpty()) null else Settings(g.title, *l.toTypedArray())
        }
    }.filterValues { it.isNotEmpty() }
}

@Composable
internal fun words(l: SoloistView.Line): String {
    val with = l.with.map { if (it is SoloistView.Line) words(it) else it }
    return if (with.isEmpty()) stringResource(l.id) else stringResource(l.id, *with.toTypedArray())
}

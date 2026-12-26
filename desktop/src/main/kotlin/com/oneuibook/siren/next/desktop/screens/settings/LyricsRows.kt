package com.oneuibook.siren.next.desktop.screens.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.Note
import com.oneuibook.siren.next.desktop.design.Ordered
import com.oneuibook.siren.next.desktop.design.SettingRow
import com.oneuibook.siren.next.desktop.design.Toggle
import com.oneuibook.siren.next.desktop.design.WordButton
import com.oneuibook.siren.next.lyrics.LyricsTitle
import com.oneuibook.siren.next.lyrics.TransMemory
import com.oneuibook.siren.next.lyrics.VideoOcr
import com.oneuibook.siren.next.settings.LyricsPrefs
import com.oneuibook.siren.next.settings.providerName
import kotlin.math.roundToInt

/** Settings > Lyrics (the phone's LyricsSettings, without what only a phone has: the lock screen, the car). */
internal fun lyricsRows(app: PcApp): List<Settings> {
    val l = app.browse.lyrics
    return listOf(
        Settings(null,
            Setting.Turn(R.string.lyrics_online, R.string.lyrics_note, { l.online() }) { l.setOnline(it) },
            Setting.Turn(R.string.lyrics_ko_trans, R.string.lyrics_ko_trans_note, { l.koTrans() }) { l.setKoTrans(it); app.findLyricsAgain() }),
        Settings(R.string.lyrics_size, size(R.string.pc_whole, l, LyricsPrefs.Size.MAIN_PAGE), size(R.string.pc_panel, l, LyricsPrefs.Size.COVER_PAGE)),
        Settings(R.string.lyrics_group_sync, Setting.Own(R.string.lyrics_group_sync, R.string.lyrics_priority_note) { Sources(app, true) }),
        Settings(R.string.lyrics_group_fill, Setting.Own(R.string.lyrics_group_fill, R.string.lyrics_priority_note) { Sources(app, false) }),
        translateRows(app),
        Settings(R.string.pc_lyrics_video,
            Setting.Turn(R.string.lyrics_video_ocr, R.string.pc_lyrics_video_note, { app.prefs.getBoolean(VideoOcr.PREF_ENABLED, true) }) { app.prefs.edit().putBoolean(VideoOcr.PREF_ENABLED, it).apply() },
            Setting.Turn(R.string.lyrics_video_ocr_charging, R.string.pc_lyrics_video_mains, { app.prefs.getBoolean(VideoOcr.PREF_CHARGING, true) }) { app.prefs.edit().putBoolean(VideoOcr.PREF_CHARGING, it).apply() }),
        Settings(null, Setting.Own(R.string.lyrics_clear_cache, R.string.pc_lyrics_clear_note) { ClearLyrics(app) }))
}

/** What was kept with the old settings goes, and the songs at hand are looked up with the new ones. */
internal fun PcApp.findLyricsAgain() = lyrics.reset(store.value, true)

private fun size(name: Int, l: LyricsPrefs, s: LyricsPrefs.Size) =
    Setting.Amount(name, (LyricsPrefs.SP_MAX - LyricsPrefs.SP_MIN).roundToInt(), now = { (l.sp(s) - LyricsPrefs.SP_MIN).roundToInt() }, says = { "${LyricsPrefs.SP_MIN.roundToInt() + it}" }) { l.setSp(s, LyricsPrefs.SP_MIN + it) }

/** Who is asked for lyrics and in which order: those who time them, or those who fill in what is missing. */
@Composable
private fun Sources(app: PcApp, sync: Boolean) {
    val l = app.browse.lyrics
    var version by remember { mutableIntStateOf(0) }
    fun changed() { version++; app.findLyricsAgain() }
    Ordered(remember(version) { l.rows(sync) }, { providerName(it) }, { l.setRowOrder(sync, it); changed() }, faint = { version >= 0 && !l.rowOn(it) }) { id ->
        Toggle(version >= 0 && l.rowOn(id), providerName(id), Modifier.padding(start = 10.dp)) { l.setRow(id, it); changed() }
    }
    Note(stringResource(R.string.lyrics_priority_note), Modifier.padding(top = 6.dp))
}

@Composable
private fun ClearLyrics(app: PcApp) = SettingRow(stringResource(R.string.lyrics_clear_cache), stringResource(R.string.pc_lyrics_clear_note)) {
    WordButton(stringResource(R.string.pc_lyrics_clear)) {
        LyricsTitle.clear()
        TransMemory.clear()
        app.findLyricsAgain()
        app.say(app.getString(R.string.cleared))
    }
}

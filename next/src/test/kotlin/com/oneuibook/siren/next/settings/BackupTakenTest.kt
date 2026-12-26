package com.oneuibook.siren.next.settings

import android.content.Context
import com.oneuibook.siren.next.PlayActions
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.NavTabs
import com.oneuibook.siren.next.browse.SearchScope
import com.oneuibook.siren.next.playback.SongVideos
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/** The audit's APPSHELL-1: a settings backup is in use as it is read in, and nothing the app still held is written over it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupTakenTest {
    private val app = RuntimeEnvironment.getApplication() as SirenApp
    private val actions = object : PlayActions(app) {
        override fun openPlayer() {}
        override fun login() {}
    }

    @Test fun theSettingsInTheFileAreTheAppsAtOnce() {
        val m = app.browse
        val song = TrackId("ytm:abcdefghijk")
        app.lyricOffsets.follow(listOf(song))
        assertEquals(listOf("system", "red", Source.SPOTIFY, false), listOf(m.app.theme.value, m.app.accentKey.value, m.source, m.unified))
        // (another phone's file)
        val there = app.getSharedPreferences("bk_there", Context.MODE_PRIVATE)
        AppPrefs(there).apply { setTheme("dark"); setAccent("pink"); setRgb(0x123456) }
        val tabs = NavTabs(there).run { save(listOf("library", "home", "recap")); setCollapses(false); setSearchLeft(true); places.value }
        com.oneuibook.siren.next.lyrics.LyricOffsets(there).setShift(song, 750)
        there.edit().putString("source", Source.YTM.prefix).putBoolean("unified", true).putString(SearchScope.PREF, "ytm")
            .putString(SongVideos.PREF_MODE, "always").putBoolean(SongVideos.PREF_ON, true).commit()
        assertTrue("another order than here", tabs != m.nav.places.value)
        val file = ByteArrayOutputStream().also { SettingsBackup(there, null).writeTo(it, withLyrics = false) }.toByteArray()

        SettingsBackup(m.prefs, null).readFrom(ByteArrayInputStream(file))!!
        actions.settingsRestored()

        assertEquals(listOf("dark", "pink", 0xFF123456.toInt()), listOf(m.app.theme.value, m.app.accentKey.value, m.app.rgb.value))
        assertEquals(tabs, m.nav.places.value)
        assertEquals(false to true, m.nav.collapses.value to m.nav.searchLeft.value)
        assertEquals(Source.YTM to true, m.source to m.unified)
        assertEquals(SearchScope.YTM, m.search.picked)
        assertEquals(SongVideos.Mode.ALWAYS to true, app.videos.mode to app.videos.on)
        app.lyricOffsets.follow(listOf(song))
        assertEquals(750L, app.lyricOffsets.shiftOf(song))
        // (one of them changed afterwards leaves the others as they came)
        m.app.setTheme("light")
        assertEquals("pink", m.prefs.getString(AppPrefs.ACCENT, null))
    }
}

package com.oneuibook.siren.next.browse

import android.content.Context
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.ytm.YtmFallback
import com.oneuibook.siren.next.ytm.YtmFallback.Ahead
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmKind
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/**
 * 2.8.2, user 12-13 on b105 "그럼 재생 안되는 곡좀 미리 표기해주라니까" and "풀백 작동도 미리 표기": a song its list says
 * Spotify can't play is drawn faint with "재생 불가", and with YouTube Music's logo once 폴백 모드 is known to play it;
 * in a list's rows and an album page's.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-mdpi")
class AheadMarkTest {
    private fun song(i: Int, playable: Boolean? = null) = BrowseItem("track", "ah$i", "spotify:track:ah$i", "Song $i", "Artist", durationMs = 200_000, playable = playable)
    private fun ytm(i: Int) = YtmItem(YtmKind.SONG, "vid$i", "Song $i", "Artist", "Artist", durationMs = 200_000)

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }

    @Test fun whatAListSaysOfASongBeforeItIsPlayed() {
        YtmFallback.forgetLookups()
        val now = SystemClock.elapsedRealtime()
        song(1, true); song(2, false); song(3, false); song(4, false)
        YtmFallback.lookup(YtmFallback.wanted("spotify:track:ah2")!!, now, { listOf(ytm(2)) }, { emptyList() })
        YtmFallback.lookup(YtmFallback.wanted("spotify:track:ah3")!!, now, { listOf(ytm(2)) }, { emptyList() })
        assertEquals(Ahead.PLAYS, YtmFallback.ahead("spotify:track:ah1", true, now))
        assertEquals("found on YouTube Music", Ahead.STAND_IN, YtmFallback.ahead("spotify:track:ah2", true, now))
        assertEquals("on neither", Ahead.CANT, YtmFallback.ahead("spotify:track:ah3", true, now))
        assertEquals("not looked up yet", Ahead.LOOKING, YtmFallback.ahead("spotify:track:ah4", true, now))
        for (i in 2..4) assertEquals("폴백 모드 off: nothing else plays it", Ahead.CANT, YtmFallback.ahead("spotify:track:ah$i", false, now))
        assertEquals(Ahead.PLAYS, YtmFallback.ahead("spotify:track:ah1", false, now))
        // (a song Spotify passed over on this phone, whatever its list said)
        YtmFallback.noteCant("spotify:track:ah1")
        assertEquals(Ahead.LOOKING, YtmFallback.ahead("spotify:track:ah1", true, now))
    }

    @Test fun rowsWearTheMarkAndTakeItOnceTheSongIsFound() {
        YtmFallback.forgetLookups()
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.getSharedPreferences("siren", Context.MODE_PRIVATE).edit().putBoolean(YtmFallback.PREF, true).commit()
        // (폴백 모드 works signed in to YouTube Music only, user 12-13: the rows are a signed-in phone's)
        val signed = YtmFallback.signedIn
        YtmFallback.signedIn = { true }
        try { marksOf(act) } finally { YtmFallback.signedIn = signed }
    }

    private fun marksOf(act: ComponentActivity) {
        val asked = ArrayList<String>()
        YtmFallback.finder = { asked += it.uri }
        val now = SystemClock.elapsedRealtime()
        val songs = listOf(song(11, true), song(12, false), song(13, false), song(14, false), song(15, false))
        YtmFallback.lookup(YtmFallback.wanted("spotify:track:ah12")!!, now, { listOf(ytm(12)) }, { emptyList() })
        YtmFallback.lookup(YtmFallback.wanted("spotify:track:ah13")!!, now, { listOf(ytm(12)) }, { emptyList() })
        act.setContent {
            CompositionLocalProvider(LocalLook provides Look(dark = false)) {
                Column(Modifier.width(411.dp)) {
                    songs.take(4).forEach { TrackRow(it, false, {}) }
                    AlbumHead.Song(songs[4], 5, false, "Artist", false) {}
                }
            }
        }
        fun marks(): Pair<Int, Int> {
            ShadowLooper.idleMainLooper()
            val r = root(act.window.decorView)!!
            r.measureAndLayoutForTest()
            val tags = all(r.semanticsOwner.unmergedRootSemanticsNode).mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }
            return tags.count { it == TAG_AHEAD_YTM } to tags.count { it == TAG_AHEAD_CANT }
        }
        assertEquals("one found on YouTube Music, one on neither; two not known yet", 1 to 1, marks())
        assertEquals("the ones not looked up yet are asked for, once each", listOf("spotify:track:ah14", "spotify:track:ah15"), asked.sorted())
        // (the lookups end: the list's row and the album page's row take their marks without being opened again)
        YtmFallback.lookup(YtmFallback.wanted("spotify:track:ah14")!!, now, { listOf(ytm(14)) }, { emptyList() })
        YtmFallback.lookup(YtmFallback.wanted("spotify:track:ah15")!!, now, { listOf(ytm(15)) }, { emptyList() })
        assertEquals(3 to 1, marks())
        // (폴백 모드 off: nothing else will play them)
        act.getSharedPreferences("siren", Context.MODE_PRIVATE).edit().putBoolean(YtmFallback.PREF, false).commit()
        YtmFallback.noteCant("spotify:track:ah11")
        assertEquals(0 to 5, marks())
        YtmFallback.finder = null
    }
}

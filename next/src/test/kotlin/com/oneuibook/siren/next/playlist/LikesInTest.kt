package com.oneuibook.siren.next.playlist

import android.content.Context
import com.oneuibook.siren.next.browse.Fixtures
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmKind
import com.oneuibook.siren.next.ytm.YtmLibrary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

/** The likes given in the services' own apps come into the app's (UNIFIED_MODE_PLAN U4): once, only in, never back out. */
@RunWith(RobolectricTestRunner::class)
class LikesInTest {
    private lateinit var dir: File
    private lateinit var pl: UnifiedPlaylists
    private val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("likes_in", Context.MODE_PRIVATE)
    private val sent = ArrayList<Pair<String, Boolean>>()
    private val back = HashSet<String>()
    private var onYtm: YtmLibrary.Read? = null
    private var sends = true
    private var now = 1_000_000_000_000L

    private fun likes() = LikesIn(dir, prefs, pl, { onYtm }, { back::contains }, { sends }, { now })
    private fun sp(ids: String) = ids.map { Fixtures.track("$it", "T$it", "A") }
    private fun yt(ids: String, whole: Boolean = true) =
        YtmLibrary.Read(ids.map { YtmItem(kind = YtmKind.SONG, id = "video-$it-0000".take(11), title = "Y$it", artist = "B") }, whole)
    private fun liked() = pl.get(UnifiedPlaylists.LIKED_ID)?.tracks.orEmpty().joinToString("") { it.title.drop(1) }
    private fun takeBack(title: String) = pl.removeTrack(UnifiedPlaylists.LIKED_ID, pl.get(UnifiedPlaylists.LIKED_ID)!!.tracks.indexOfFirst { it.title == title })

    @Before fun setUp() {
        dir = File(RuntimeEnvironment.getApplication().filesDir, "likes_in").also { it.deleteRecursively(); it.mkdirs() }
        prefs.edit().clear().commit()
        pl = UnifiedPlaylists(dir, { "Liked" })
        pl.sync = object : UnifiedPlaylists.Sync {
            override fun liked(uri: String, on: Boolean) { sent += uri to on }
            override fun added(playlistId: String, uris: List<String>) {}
            override fun deleted(playlistId: String) {}
        }
    }

    @Test fun spotifysLikesComeInOnceAndLaterOnlyTheNewOnes() {
        assertEquals(3, likes().spotify(sp("abc")))
        assertEquals("abc", liked())
        assertEquals("the same list again", 0, likes().spotify(sp("abc")))
        assertEquals("one liked in Spotify's app", 1, likes().spotify(sp("dabc")))
        assertEquals("dabc", liked())
        assertTrue("nothing goes to Spotify", sent.isEmpty())
    }

    @Test fun aLikeTakenBackInSpotifysAppStaysAndOneTakenBackHereDoesNotReturn() {
        likes().spotify(sp("abc"))
        assertEquals(0, likes().spotify(sp("ac")))
        assertEquals("abc", liked())
        assertTrue(takeBack("Ta"))
        assertEquals(listOf("spotify:track:a" to false), sent)
        assertEquals("Spotify was not told yet", 0, likes().spotify(sp("ac")))
        assertEquals("bc", liked())
    }

    @Test fun anAppThatTookSpotifysLikesBeforeThisCatchesUp() {
        prefs.edit().putBoolean(UnifiedPlaylists.PREF_LIKES_TAKEN, true).commit()
        pl.importLiked(sp("abc").mapNotNull { UnifiedPlaylists.Entry.fromItem(com.oneuibook.siren.next.browse.Items.item(it)) })
        takeBack("Tb")
        back += "spotify:track:b"
        assertEquals(1, likes().spotify(sp("dabc")))
        assertEquals("dac", liked())
    }

    @Test fun withSendingOffTheFirstListOnlySaysWhatWasThere() {
        prefs.edit().putBoolean(UnifiedPlaylists.PREF_LIKES_TAKEN, true).commit()
        sends = false
        assertEquals("some of these may have been taken back here", 0, likes().spotify(sp("abc")))
        assertEquals(1, likes().spotify(sp("dabc")))
        assertEquals("d", liked())
    }

    @Test fun youTubeMusicsLikesComeInAboutOnceADay() {
        onYtm = yt("pq")
        assertTrue(likes().ytmDue(false))
        assertEquals(2, likes().ytm())
        assertEquals("pq", liked())
        assertFalse(likes().ytmDue(false))
        assertFalse(likes().ytmDue(true))
        now += LikesIn.YTM_SHOWN_MS
        assertTrue("the likes are on the screen", likes().ytmDue(true))
        assertFalse(likes().ytmDue(false))
        now += LikesIn.YTM_MS
        assertTrue(likes().ytmDue(false))
        assertTrue("nothing goes to YouTube Music", sent.isEmpty())
    }

    @Test fun aYouTubeMusicListThatStoppedShortForgetsNothing() {
        onYtm = yt("pqr")
        likes().ytm()
        takeBack("Yr")
        onYtm = yt("sp", whole = false)
        assertEquals(1, likes().ytm())
        onYtm = yt("spqr")
        assertEquals("r was here before", 0, likes().ytm())
        assertEquals("spq", liked())
    }

    @Test fun signedOutOrNotAnsweringReadsNothingAndIsAskedAgain() {
        assertEquals(0, likes().ytm())
        assertTrue(likes().ytmDue(false))
        onYtm = yt("p")
        likes().ytm()
        likes().ytmOut()
        assertTrue("another account", likes().ytmDue(false))
    }
}

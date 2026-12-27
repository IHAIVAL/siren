package com.oneuibook.siren.next.spotify

import android.content.Context
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.Fixtures
import com.oneuibook.siren.next.browse.Items
import com.oneuibook.siren.next.scrobble.Listens
import com.oneuibook.siren.next.state.PlayerStore
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.util.Locale

/**
 * User 2026-12-27 "언어가...?" (three screenshots, the phone as the remote of a PC): the album listed "어차피 저차피 (Acoustic)"
 * by 장범준, the mini player and the player said "Anyway" by Jang Beom June. One song has one name, in the app's language.
 */
@RunWith(RobolectricTestRunner::class)
class SongNamesTest {
    private val f = Fixtures("song_names")
    private val store = PlayerStore()
    private val asked = ArrayList<String>()
    private var mayAsk = true
    /** Once, while an answer is on its way. */
    private var meanwhile: (() -> Unit)? = null
    private var clock = 10_000L
    private val was = Locale.getDefault()

    /** Spotify's page: album "al" in Korean. */
    private val page = object : WebCatalog {
        override fun handles(path: String) = true
        override fun usable() = true
        override fun radio(seedUri: String): String? = null
        override fun ask(path: String, quick: Boolean): JSONObject? {
            synchronized(asked) { asked += path }
            meanwhile?.also { meanwhile = null }?.invoke()
            if (path != "/albums/al") return null
            val songs = Fixtures.page(Fixtures.track("s1", "정류장", "장범준", "al"), Fixtures.track("s2", "어차피 저차피 (Acoustic)", "장범준", "al"))
            return Fixtures.album("al", "나의 정원", "장범준").put("tracks", JSONObject(songs))
        }
    }

    init { f.spotify.web = page }

    private val names = SongNames(store, f.spotify, f.prefs, { it() }) { mayAsk }
    private val pb = SpotifyPlayback(store, f.api, f.prefs, NoDevice, io = { it() }, later = { _, _ -> }, clock = { clock })

    private object NoDevice : InAppDevice {
        override val ready = false
        override val deviceId: String? = null
        override val failed = false
        override fun togglePlay(wasPlaying: Boolean, fadeMs: Int) {}
        override fun next() {}
        override fun previous() {}
        override fun seek(ms: Long) {}
        override fun switchTrack(playingHere: Boolean, currentId: String, send: () -> Unit) {}
    }

    @After fun back() = Locale.setDefault(was)

    /** The PC went on to [id] by itself: `/me/player`, in English. */
    private fun moves(id: String, name: String, album: String = "al") {
        clock += 200_000
        pb.applyApi(JSONObject("""{"is_playing":true,"progress_ms":5000,"shuffle_state":false,"repeat_state":"off",
            "item":{"id":"$id","name":"$name","duration_ms":200000,"artists":[{"name":"Jang Beom June"}],"album":{"id":"$album","uri":"spotify:album:$album","name":"My Garden","images":[]}},
            "device":{"id":"PC","name":"ROG Ally","type":"Computer","is_active":true}}"""), clock)
    }

    private fun shown() = store.value.track!!.let { listOf(it.title, it.artist, it.album) }

    @Test fun aSongTheOtherDeviceMovesOnToIsCalledAsTheAlbumListsIt() {
        val row: BrowseItem = Items.of(f.spotify.get("/albums/al").getJSONObject("tracks").getJSONArray("items"))[1]
        // (the media card, the widget, the watch and the scrobbler all read the store; none may see the English name first)
        val seen = LinkedHashSet<String>()
        val listens = Listens(store, spotify = true) { clock }
        moves("s1", "Station"); seen += store.value.track!!.title; names.follow(store.value)
        moves("s2", "Anyway"); seen += store.value.track!!.title
        assertEquals(listOf(row.title, row.subtitle, "나의 정원"), shown())
        assertEquals("어차피 저차피 (Acoustic)", row.title)
        assertEquals(setOf("정류장", "어차피 저차피 (Acoustic)"), seen)
        assertEquals("the album was read once, by its page", listOf("/albums/al"), asked)
        assertTrue("and never from the developer API: ${f.sent}", f.sent.none { "/albums" in it })
        assertEquals("scrobbled as it was shown", listOf("정류장"), listens.heard)
    }

    /** CI 12-28: a song that played on while the language changed read its album's kept answer once more, just before that went, and kept the old name. */
    @Test fun aSongThatPlaysOnWhileTheLanguageChangesIsAskedForInTheNewOne() {
        names.speaks("ko-KR")
        moves("s2", "Anyway"); names.follow(store.value)
        val state = store.value
        val going = java.util.concurrent.atomic.AtomicBoolean(true)
        val plays = kotlin.concurrent.thread { while (going.get()) names.follow(state) }
        try {
            repeat(200) { i ->
                val before = synchronized(asked) { asked.size }
                assertTrue(names.speaks(if (i % 2 == 0) "ja-JP" else "ko-KR"))
                val end = System.nanoTime() + 2_000_000_000
                while (synchronized(asked) { asked.size } == before && System.nanoTime() < end) Thread.sleep(1)
                assertTrue("change ${i + 1}: not asked again", synchronized(asked) { asked.size } > before)
            }
        } finally { going.set(false); plays.join() }
    }

    /** CI 12-28, the test above at its 42nd change: an answer still on its way in the old language came after all was forgotten, and counted. */
    @Test fun anAnswerOnItsWayWhileTheLanguageChangesIsAskedForAgain() {
        names.speaks("ko-KR")
        moves("s2", "Anyway")
        meanwhile = { assertTrue(names.speaks("ja-JP")) }
        names.follow(store.value)
        assertEquals(listOf("/albums/al"), asked)
        names.follow(store.value)
        assertEquals("asked in the new language", listOf("/albums/al", "/albums/al"), asked)
        names.follow(store.value)
        assertEquals("and that one counts", 2, asked.size)
    }

    @Test fun anAlbumNobodyOpenedIsAskedForOnce() {
        moves("s2", "Anyway")
        assertEquals("nothing is known yet", "Anyway", shown()[0])
        names.follow(store.value)
        assertEquals(listOf("어차피 저차피 (Acoustic)", "장범준", "나의 정원"), shown())
        names.follow(store.value); moves("s2", "Anyway"); names.follow(store.value)
        assertEquals(listOf("/albums/al"), asked)
        // one the page does not have keeps the name it came with, and is not asked for again and again
        moves("x1", "Other", "none"); names.follow(store.value); names.follow(store.value)
        assertEquals("Other", shown()[0])
        assertEquals(listOf("/albums/al", "/albums/none"), asked)
        assertTrue(f.sent.none { "/albums" in it })
    }

    @Test fun nothingIsAskedForWhileNobodyLooks() {
        mayAsk = false
        moves("s2", "Anyway"); names.follow(store.value)
        assertTrue(asked.isEmpty())
        // on screen again
        mayAsk = true
        names.follow(store.value)
        assertEquals("어차피 저차피 (Acoustic)", shown()[0])
    }

    @Test fun anotherLanguageForgetsTheNamesAndAsksAgain() {
        assertFalse("the first start is no change", names.speaks("ko-KR"))
        assertFalse(names.speaks("ko-KR"))
        moves("s2", "Anyway"); names.follow(store.value)
        assertTrue(names.speaks("en-US"))
        assertEquals("what was kept is asked again", null, f.spotify.saved("/albums/al"))
        moves("s1", "Station")
        assertEquals("Station", shown()[0])
        names.follow(store.value)
        assertEquals(listOf("/albums/al", "/albums/al"), asked)
    }

    @Test fun theWebApiIsAskedInTheAppsLanguage() {
        val said = ArrayList<String?>()
        val http = Http { _, url, headers, _ ->
            if (url.startsWith(SpotifyApi.API)) said += headers["Accept-Language"]
            HttpResponse(200, if (url.startsWith(SpotifyApi.API)) "{}" else """{"access_token":"AT","refresh_token":"RT","expires_in":3600}""")
        }
        val prefs = (RuntimeEnvironment.getApplication() as Context).getSharedPreferences("song_names_api", Context.MODE_PRIVATE)
        val api = SpotifyApi(SpotifyAuth(prefs, http).also { it.switchClient("c"); f.signIn(it) }, prefs, http)
        for (l in listOf(Locale.KOREA, Locale.JAPAN, Locale.US)) { Locale.setDefault(l); api.call("GET", "/me/player") }
        assertEquals(listOf("ko-KR,ko;q=0.9,en;q=0.5", "ja-JP,ja;q=0.9,en;q=0.5", "en-US,en;q=0.9"), said)
    }
}

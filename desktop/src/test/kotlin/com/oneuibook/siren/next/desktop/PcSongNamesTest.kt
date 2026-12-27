package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.spotify.WebCatalog
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import java.awt.EventQueue
import java.util.concurrent.CopyOnWriteArrayList
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** One song has one name on the PC too, and an album of two discs says where the second begins (user 2026-12-27 "언어가...?" and its screenshots). */
class PcSongNamesTest : PcWindowRig() {
    private fun song(n: Int, name: String, disc: Int, no: Int) = """{"type":"track","id":"s$n","uri":"spotify:track:s$n","name":"$name","track_number":$no,"disc_number":$disc,
        "duration_ms":201000,"artists":[{"name":"장범준","id":"j","uri":"spotify:artist:j"}]}"""
    private val album = """{"type":"album","id":"al","uri":"spotify:album:al","name":"나의 정원","release_date":"2026-01-01","artists":[{"name":"장범준","id":"j","uri":"spotify:artist:j"}],
        "tracks":{"items":[${song(1, "정류장", 1, 1)},${song(2, "베짱이", 1, 2)},${song(3, "어차피 저차피 (Acoustic)", 2, 1)}],"total":3,"next":null}}"""
    private val pageAsked = CopyOnWriteArrayList<String>()
    private var spoken = ""

    private fun ui(f: () -> Unit) = EventQueue.invokeAndWait(f)
    private fun waitFor(what: String, done: () -> Boolean) { repeat(200) { if (done()) return; Thread.sleep(50) }; throw AssertionError(what) }
    @After fun asBefore() { if (app.language.now != spoken) ui { app.speak(spoken) } }

    private fun page() {
        app.browse.spotify.web = object : WebCatalog {
            override fun handles(path: String) = path == "/albums/al"
            override fun usable() = true
            override fun radio(seedUri: String): String? = null
            override fun ask(path: String, quick: Boolean): JSONObject? { pageAsked += path; return if (handles(path)) JSONObject(album) else null }
        }
    }

    /** What Spotify's players and the Web API say of it. */
    private fun plays(id: String, name: String) = ui { app.store.update { it.copy(track = Track(TrackId.of(Source.SPOTIFY, id), name, "Jang Beom June", "My Garden", 201_000, null, albumId = "al")) } }
    private fun shown() = app.store.value.track!!.let { listOf(it.title, it.artist, it.album) }

    @Test fun `a song is called as its album lists it, and in another language asked for again`() {
        signIn(); page()
        spoken = app.language.now
        plays("s3", "Anyway")
        waitFor("${shown()}") { shown() == listOf("어차피 저차피 (Acoustic)", "장범준", "나의 정원") }
        plays("s2", "Grasshopper")
        assertEquals("at once", "베짱이", shown()[0])
        assertEquals(listOf("/albums/al"), pageAsked.toList())
        ui { app.speak(if (java.util.Locale.getDefault().language == "ja") "en" else "ja") }
        waitFor("not asked again: $pageAsked") { plays("s2", "Grasshopper"); pageAsked.size == 2 }
        assertTrue("never from the developer API: $asked", asked.none { "/albums" in it })
    }

    @Test fun `each disc has its heading in the table`() {
        signIn(); page()
        ui { app.browse.open(Route.Detail(BrowseItem("album", "al", "spotify:album:al", "나의 정원"))) }
        fun head(n: Int) = findAll(words = app.getString(R.string.disc_n, n))
        shotUntil("discs") { head(2).isNotEmpty() }
        val second = head(2).single(); val first = head(1).single()
        assertTrue(first.top < findAll(words = "정류장").first().top)
        assertTrue(second.top > findAll(words = "베짱이").first().top && second.top < findAll(words = "어차피 저차피 (Acoustic)").first().top)
    }
}

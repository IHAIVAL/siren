package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.SearchState
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import java.awt.EventQueue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Liked songs first in the PC's search (user 12-27): over the top result, each once, and nothing asked for them. */
class PcSearchLikedTest : PcWindowRig() {
    private val names = listOf("踊り子", "怪獣の花唄", "napori", "不可幸力", "花占い", "東京フラッシュ")
    private fun art(id: String) = """[{"url":"https://i.scdn.co/image/$id","width":640,"height":640}]"""
    override val answers: Map<String, String> by lazy {
        val songs = names.mapIndexed { i, n -> """{"type":"track","id":"v$i","uri":"spotify:track:v$i","name":"$n","duration_ms":${201000 + i * 9000},"artists":[{"name":"Vaundy","id":"v","uri":"spotify:artist:v"}],
            "album":{"type":"album","id":"b$i","uri":"spotify:album:b$i","name":"$n","images":${art("b$i")},"artists":[{"name":"Vaundy"}]}}""" }
        super.answers + (SearchState.PATH + "vaundy" to """{"tracks":{"items":$songs},"albums":{"items":[]},
            "artists":{"items":[{"type":"artist","id":"v","uri":"spotify:artist:v","name":"Vaundy","images":${art("v")}}]},"playlists":{"items":[]}}""")
    }

    private fun like(id: String, title: String) = Entry(UnifiedPlaylists.SRC_SPOTIFY, id, "spotify:track:$id", title, "Vaundy", title, "https://i.scdn.co/image/b2", durationMs = 219_000)

    @Test fun `the liked songs stand over the top result and are not listed again`() {
        songs()
        signIn()
        EventQueue.invokeAndWait {
            app.playlists.importLiked(listOf(like("v2", "napori"), like("other", "빛나는 것")))
            app.browse.search.submit("vaundy"); app.browse.select(Tab.SEARCH)
        }
        shotUntil("search_liked") { findAll(words = "踊り子").isNotEmpty() }
        // (the library beside the page has the playlist of that name)
        val head = findAll(words = app.getString(R.string.lib_liked)).single { it.left > 280 }
        val napori = findAll(words = "napori")
        assertEquals("once", 1, napori.size)
        val card = find(words = app.getString(R.string.search_top))
        assertTrue("the heading, its songs, the card", head.bottom <= napori[0].top && napori[0].bottom <= card.top && find(words = "빛나는 것").bottom <= card.top)
        assertTrue("the others under them", find(words = "踊り子").top > napori[0].bottom)
        assertEquals("one search: $asked", 1, asked.count { "/search?type=track,artist" in it })
    }
}

package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.spotify.HttpResponse
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** N9: the song menu's requests (old trackMenu, addToPlaylistDialog, SpotifyRadio). */
@RunWith(RobolectricTestRunner::class)
class ItemMenuTest {
    private val song = Items.item(Fixtures.track("t1", "Supernova Love", "IVE"))!!

    @Test fun songKnowsItsAlbumAndFirstArtist() {
        assertEquals("spotify:album:al_t1", song.albumUri)
        assertEquals("spotify:artist:ar_IVE", song.artistUri)
        assertEquals("IVE", song.artistName)
    }

    @Test fun addToQueueSendsTheSongAndSaysSo() {
        val f = Fixtures("menu1")
        f.answers["POST /me/player/queue?uri=spotify%3Atrack%3At1"] = { HttpResponse(204, "") }
        f.model.menu.addToQueue(song)
        assertEquals(listOf("POST /me/player/queue?uri=spotify%3Atrack%3At1"), f.sent)
        assertEquals(R.string.added_to_queue, f.model.menu.notice)
    }

    @Test fun playlistPickerListsOwnAndCollaborativeOnly() {
        val f = Fixtures("menu2")
        f.ok("/me", """{"id":"me","display_name":"M"}""")
        f.model.loadProfile()
        val others = Fixtures.playlist("p2", "Theirs").put("owner", JSONObject().put("id", "else").put("display_name", "X"))
        val collab = Fixtures.playlist("p3", "Together").put("owner", JSONObject().put("id", "else")).put("collaborative", true)
        f.ok("/me/playlists?limit=50", Fixtures.page(Fixtures.playlist("p1", "Mine"), others, collab))
        assertEquals(listOf("p1", "p3"), f.model.menu.ownPlaylists().map { it.id })
    }

    /** Audit BROWSE1-5: the picker ended at the first 50 of the user's playlists. */
    @Test fun playlistPickerListsAllMyPlaylists() {
        val f = Fixtures("menu2b")
        f.ok("/me", """{"id":"me","display_name":"M"}""")
        f.model.loadProfile()
        val others = Fixtures.playlist("p60", "Theirs").put("owner", JSONObject().put("id", "else").put("display_name", "X"))
        val all = (1..120).map { if (it == 60) others else Fixtures.playlist("p$it", "Mine $it") }
        f.longList("/me/playlists", all) { it }
        assertEquals((1..120).filter { it != 60 }.map { "p$it" }, f.model.menu.ownPlaylists().map { it.id })
        assertEquals("a request a page", 3, f.sent.count { it.startsWith("GET /me/playlists") })
    }

    @Test fun addToPlaylistPostsUrisAndAsksForSignInWhenRefused() {
        val f = Fixtures("menu3")
        val pl = Items.item(Fixtures.playlist("p1", "Mine"))!!
        f.answers["POST /playlists/p1/items"] = { HttpResponse(201, """{"snapshot_id":"s"}""") }
        f.model.menu.addTo(pl, song)
        assertEquals(R.string.pl_added, f.model.menu.notice)
        f.answers["POST /playlists/p1/items"] = { HttpResponse(403, """{"error":{"status":403,"message":"Insufficient client scope"}}""") }
        f.model.menu.addTo(pl, song)
        assertEquals(R.string.pl_relogin_scope, f.model.menu.notice)
        assertEquals(2, f.sent.count { it == "POST /playlists/p1/items" })
    }

    @Test fun radioIsTheArtistsOwnRadioBySpotify() {
        val p = { id: String, name: String, owner: String -> JSONObject().put("id", id).put("name", name).put("owner", JSONObject().put("id", owner)) }
        val s = JSONObject().put("playlists", JSONObject().put("items", JSONArray()
            .put(p("37i9dQZF1E4aaaaaaaa", "IVE Radio mix", "someone"))
            .put(p("37i9dQZF1E4bbbbbbbb", "This is IVE radio hits", "spotify"))
            .put(p("37i9dQZF1E4cccccccc", "IVE Radio", "spotify"))))
        assertEquals("37i9dQZF1E4cccccccc", ItemMenu.pickArtistRadio(s, "IVE"))
        s.getJSONObject("playlists").getJSONArray("items").remove(2)
        assertEquals("37i9dQZF1E4bbbbbbbb", ItemMenu.pickArtistRadio(s, "ive"))
        assertNull(ItemMenu.pickArtistRadio(s, ""))
    }

    @Test fun shareLinksOnlySpotifyThings() {
        assertEquals("https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC", ItemMenu.webUrl("spotify:track:4uLU6hMCjMI75M1A2tKUQC"))
        assertNull(ItemMenu.webUrl("spotify:user:me:collection"))
        assertNull(ItemMenu.webUrl("local:file"))
    }
}

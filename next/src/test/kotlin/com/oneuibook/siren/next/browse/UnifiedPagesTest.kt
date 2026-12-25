package com.oneuibook.siren.next.browse

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.SpotifySync
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * The library while every source is one (UNIFIED_MODE_PLAN U4), on the real pages: a song two sources have is one row
 * with both marks and plays in the list's order, the playlists stand together without the copies, one service failing
 * leaves the rest, and a playlist is copied whole or not at all. (One test, in a JVM of its own: see [ListingRetryTest].)
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-night-xxhdpi")
class UnifiedPagesTest {
    private lateinit var act: ComponentActivity

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + if (n.config.isClearingSemantics) emptyList() else n.children.flatMap { all(it) }
    private fun settle() = repeat(60) { Thread.sleep(15); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); root(act.window.decorView)?.measureAndLayoutForTest() }
    private fun nodes() = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode).filter { it.layoutInfo.isPlaced }
    private fun texts() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
    /** Taps the row, chip or button that says [text] (the [n]-th of them). */
    private fun tap(text: String, n: Int = 0) {
        var at: SemanticsNode? = nodes().filter { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == text } == true }.getOrNull(n)
        while (at != null && at.config.getOrNull(SemanticsActions.OnClick) == null) at = at.parent
        assertTrue("no '$text' to tap in ${texts()}", at != null)
        at!!.config[SemanticsActions.OnClick].action!!.invoke()
        settle()
    }
    private fun shot(name: String) {
        val v = act.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        File(File("build/outputs/ui-screens").apply { mkdirs() }, "unified_$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun theLibraryIsEverySourcesAsOne() {
        val f = Fixtures("unified_pages")
        f.library()
        Images.fetch = Fixtures::fakeImage
        Images.dir = null
        val m = f.model
        val dir = File(f.ctx.filesDir, "unified_pages").also { it.deleteRecursively(); it.mkdirs() }
        val pls = UnifiedPlaylists(dir, { "Liked" })
        val sync = SpotifySync(dir, f.ctx.getSharedPreferences("unified_sync", android.content.Context.MODE_PRIVATE).also { it.edit().clear().commit() }, pls, object : SpotifySync.Api {
            override fun call(method: String, path: String, body: String?): JSONObject = if (method == "POST" && path == "/me/playlists") JSONObject().put("id", "COPY") else JSONObject()
        })
        fun yt(id: String, title: String, artist: String) = Entry.fromItem(BrowseItem(YTM_ROW, id, "ytm:$id", title, artist, "https://i/$id", artistName = artist))!!
        fun sp(id: String, title: String, artist: String) = Entry.fromItem(Items.item(Fixtures.track(id, title, artist)))!!
        pls.liked(true)
        pls.importLiked(listOf(sp("t1", "Supernova Love", "IVE"), yt("aaaaaaaaaaa", "Supernova Love", "IVE"), yt("bbbbbbbbbbb", "きゅうくらりん", "いよわ"), sp("t3", "アイドル", "YOASOBI")))
        pls.sync = sync
        val drive = pls.create("드라이브 공용", null)!!
        pls.addEntries(drive.id, listOf(sp("t1", "Supernova Love", "IVE"), yt("bbbbbbbbbbb", "きゅうくらりん", "いよわ")))
        sync.flush()
        assertEquals(drive.id, sync.appPlaylistOf("COPY"))
        m.playlists = pls
        m.sync = sync
        val files = { android.database.MatrixCursor(com.oneuibook.siren.next.local.PhoneLibrary.COLUMNS).apply { addRow(arrayOf<Any?>(1L, "Phone Song", "IVE", "IVE EP", 10L, 200_000L, 300L, 1, "IVE")) } }
        m.local = com.oneuibook.siren.next.local.PhoneLibrary(f.ctx, { it.run() }, f.prefs, rows = files, permitted = { true })
        // (played by the app: the file last, a YouTube Music song before it, and one of Spotify's Spotify tells of as well)
        RecapStore.reset()
        File(f.ctx.filesDir, RecapStore.FILE).delete()
        fun heard(id: String, title: String, artist: String, minutesAgo: Int) = RecapStore.record(f.ctx,
            com.oneuibook.siren.next.state.Track(com.oneuibook.siren.next.state.TrackId(id), title, artist, "", 200_000), System.currentTimeMillis() - minutesAgo * 60_000L)
        heard("spotify:t1", "Supernova Love", "IVE", 30); heard("ytm:bbbbbbbbbbb", "きゅうくらりん", "いよわ", 20); heard("local:1", "Phone Song", "IVE", 10)
        fun there(id: String, title: String, artist: String, minutesAgo: Int) = JSONObject().put("track", Fixtures.track(id, title, artist))
            .put("played_at", java.time.Instant.ofEpochMilli(System.currentTimeMillis() - minutesAgo * 60_000L).toString())
        f.ok("/me/player/recently-played?limit=50", JSONObject().put("items", JSONArray(listOf(there("t3", "アイドル", "YOASOBI", 15), there("t1", "Supernova Love", "IVE", 30)))).toString())
        f.ok("/me/playlists?limit=50", Fixtures.page(Fixtures.playlist("p2", "Workout"), Fixtures.playlist("COPY", "드라이브 공용"), Fixtures.playlist("p1", "Chill")))
        f.answers["/me/albums?limit=50"] = { HttpResponse(500, "{}") }
        m.pickMode(BrowseMode.UNIFIED)
        m.select(Tab.LIBRARY)

        val played = ArrayList<String>()
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { BrowseHost(m, object : BrowseActions {
            override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) { played += "context $contextUri" }
            override fun playUris(uris: List<String>, index: Int) { played += "uris $uris" }
            override fun playSongs(songs: List<Entry>, index: Int, uri: String, title: String, shuffle: Boolean) {
                played += "$uri '$title' ${songs.map { it.id }} from $index" + if (shuffle) " shuffled" else ""
            }
            override fun openPlayer() {}
            override fun login() {}
        }, Modifier.fillMaxSize(), PaddingValues(top = 32.dp, bottom = 80.dp), cover = listOf(0xFFD03A4A.toInt(), 0xFF3050C0.toInt())) }
        settle()
        shot("1_library")
        val liked = f.ctx.getString(R.string.lib_liked)
        assertTrue("Spotify's own kinds stand apart: ${texts()}", texts().containsAll(listOf(liked, "Spotify", f.ctx.getString(R.string.lib_shows))))
        fun scroll(dp: Int) {
            nodes().last { it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null && it.config.getOrNull(SemanticsActions.ScrollBy) != null }
                .config[SemanticsActions.ScrollBy].action!!.invoke(0f, dp * act.resources.displayMetrics.density)
            settle()
        }
        // (the songs added last are under the groups)
        scroll(600)
        assertEquals("the song two sources have is there once", 1, texts().count { it == "Supernova Love" })
        scroll(-2000)

        // ---- the phone's own songs, and what was played last of every source (3.16.0, UNIFIED_GAPS_PLAN 1 items 1 and 2)
        assertTrue("the phone's songs stand apart: ${texts()}", f.ctx.getString(R.string.source_local) in texts())
        tap(f.ctx.getString(R.string.all_songs))
        assertTrue("${texts()}", "Phone Song" in texts())
        m.back(); settle()
        val recent = f.ctx.getString(R.string.lib_recent)
        tap(recent)
        shot("1b_recent")
        val order = listOf("Phone Song", "アイドル", "きゅうくらりん", "Supernova Love")
        assertEquals("the last one first, whatever its source, what Spotify says was played elsewhere among them; one told of twice once", order, texts().filter { it in order })
        tap("きゅうくらりん")
        assertEquals("${UnifiedHome.HEARD_URI} '$recent' [1, t3, bbbbbbbbbbb, t1] from 2", played.last())
        m.back(); settle()

        // ---- the likes
        tap(liked)
        shot("2_liked")
        assertEquals(1, texts().count { it == "Supernova Love" })
        val marks = nodes().mapNotNull { it.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull() }
        assertTrue("with both marks, the one it plays from first: $marks", "Spotify, YouTube Music" in marks)
        tap("きゅうくらりん")
        assertEquals("siren:songs '$liked' [t1, bbbbbbbbbbb, t3] from 1", played.last())
        tap("YouTube Music")
        assertFalse("only that service's: ${texts()}", "アイドル" in texts())
        tap("Supernova Love")
        assertEquals("its own of the song plays", "siren:songs '$liked' [aaaaaaaaaaa, bbbbbbbbbbb] from 0", played.last())
        shot("3_liked_ytm")
        m.back()

        // ---- the playlists
        m.open(Route.Listing("플레이리스트", UnifiedPages.PLAYLISTS)); settle()
        shot("4_playlists")
        val names = texts().filter { it in setOf("드라이브 공용", "Workout", "Chill") }
        assertEquals("the app's own first, its copy on Spotify not listed", listOf("드라이브 공용", "Workout", "Chill"), names)
        assertTrue("${texts()}", "공용 · Spotify 1 · YouTube Music 1" in texts())
        tap("공용")
        assertFalse("Workout" in texts())
        m.back()

        // ---- one service's list does not come
        m.open(Route.Listing("앨범", UnifiedPages.ALBUMS)); settle()
        shot("5_albums_failed")
        assertTrue("says which: ${texts()}", f.ctx.getString(R.string.lib_source_failed, "Spotify") in texts())
        f.ok("/me/albums?limit=50", Fixtures.saved(Fixtures.album("al1", "strobo", "Vaundy"), key = "album"))
        tap(f.ctx.getString(R.string.retry))
        assertTrue("${texts()}", "strobo" in texts())
        assertFalse(f.ctx.getString(R.string.lib_source_failed, "Spotify") in texts())
        m.back()

        // ---- a playlist copied into a shared one: whole, or not at all
        val chill = Items.item(Fixtures.playlist("p1", "Chill"))!!
        fun part(next: String?, vararg t: JSONObject) = JSONObject().put("items", JSONArray(t.map { JSONObject().put("item", it) })).put("next", next ?: JSONObject.NULL).toString()
        f.ok("/playlists/p1/items?limit=50", part("https://api.spotify.com/v1/playlists/p1/items?limit=50&offset=50", Fixtures.track("c1", "One", "A")))
        f.answers["/playlists/p1/items?limit=50&offset=50"] = { HttpResponse(500, "{}") }
        m.bring(chill); settle()
        assertEquals("a part missing: nothing made", listOf(drive.id), pls.list().filter { !it.liked }.map { it.id })
        f.ok("/playlists/p1/items?limit=50&offset=50", part(null, Fixtures.track("c2", "Two", "B")))
        m.bring(chill); settle()
        val made = pls.list().first { it.name == "Chill" }
        assertEquals(listOf("spotify:track:c1", "spotify:track:c2"), made.tracks.map { it.uri })
    }
}

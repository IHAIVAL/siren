package com.oneuibook.siren.next.browse

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import android.view.View
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Before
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
 * N9: the browse pages drawn from fixture answers on a phone-wide window (pictures in build/outputs/ui-screens for a
 * look next to the old app's shots), and that each page put its loaded content on screen.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-night-xxhdpi")
class BrowseShotTest {
    private lateinit var f: Fixtures
    private val played = ArrayList<String>()
    private val actions = object : BrowseActions {
        override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) { played += contextUri }
        override fun playUris(uris: List<String>, index: Int) { played += uris[index] }
        override fun openPlayer() {}
        override fun login() {}
    }

    @Before fun setUp() {
        f = Fixtures("browse_shot")
        // (3.7.0: 플레이어 화면's preview has the seek bar's wave, which reads the time every frame: frames as the clock moves)
        com.oneuibook.siren.next.ui.Frames.pace(); com.oneuibook.siren.next.ui.Frames.fresh()
        f.library()
        Wrapped.today = { java.util.Calendar.getInstance().apply { set(2026, java.util.Calendar.DECEMBER, 5) } }
        Images.fetch = Fixtures::fakeImage
        Images.dir = null
        // the recap: all-time artists, Spotify's own recap playlist, and plays this app counted
        f.answers["/me/top/artists?limit=15&time_range=long_term"] = f.answers.getValue("/me/top/artists?limit=15&time_range=medium_term")
        val pls = org.json.JSONObject(f.answers.getValue("/me/playlists?limit=50")().body)
        pls.getJSONArray("items").put(Fixtures.playlist("rp", "Your Top Songs 2025").put("owner", JSONObject().put("id", "spotify").put("display_name", "Spotify")))
        f.ok("/me/playlists?limit=50", pls.toString())
        File(f.ctx.filesDir, RecapStore.FILE).delete(); RecapStore.reset()
        val songs = listOf("밤의 끝" to "검정치마", "Lemon" to "米津玄師", "Hype Boy" to "NewJeans", "春泥棒" to "ヨルシカ")
        songs.forEachIndexed { i, (t, ar) -> repeat(8 - i * 2) { RecapStore.record(f.ctx, com.oneuibook.siren.next.state.Track(
            com.oneuibook.siren.next.state.TrackId.of(com.oneuibook.siren.next.state.Source.LOCAL, "l$i"), t, ar, "Album $ar", 230_000, "https://i.scdn.co/image/al_t${i + 1}")) } }
    }

    /**
     * All pages in one activity: Compose's main dispatcher keeps the first test's Choreographer, so a second activity
     * in a later test never runs its effects under Robolectric.
     */
    @Test fun pages() {
        val m = f.model
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { BrowseHost(m, actions, Modifier.fillMaxSize(), PaddingValues(top = 32.dp, bottom = 80.dp), cover = listOf(0xFFD03A4A.toInt(), 0xFF3050C0.toInt())) }
        val al = Items.of(JSONArray().put(JSONObject(f.answers.getValue("/albums/al_t1")().body))).first()
        val ar = Items.of(JSONArray().put(JSONObject(f.answers.getValue("/artists/a1")().body))).first()
        val pages = listOf<Triple<String, Float, BrowseModel.() -> Unit>>(
            // (first: under Robolectric only the first page's own loading finishes in time)
            Triple("recap", 0.12f) { select(Tab.LIBRARY); open(Route.Recap(false)) },
            Triple("library", 0.08f) { back() },
            Triple("home", 0.12f) { select(Tab.HOME) },
            Triple("explore", 0.12f) { select(Tab.EXPLORE) },
            // (the genres' tiles fill the page; without them 0.004)
            Triple("search", 0.1f) { select(Tab.SEARCH) },
            Triple("album", 0.08f) { select(Tab.HOME); open(Route.Detail(al)) },
            Triple("artist", 0.2f) { back(); open(Route.Artist(ar)) },
            Triple("menu", 0.2f) { menu.open(Items.item(Fixtures.track("t1", "Supernova Love", "IVE"))!!) },
            Triple("account", 0.1f) { menu.close(); back(); accountOpen = true },
            Triple("settings", 0.1f) { accountOpen = false; open(Route.Settings("main")) },
            Triple("appearance", 0.1f) { open(Route.Settings("appearance")) },
            Triple("navbar", 0.1f) { back(); open(Route.Settings("navbar")) },
            // (3.7.0 S1: the looks' own pages)
            Triple("look_player", 0.1f) { back(); open(Route.Settings("look_player")) },
            Triple("look_cover", 0.1f) { back(); open(Route.Settings("look_cover")) },
            Triple("look_home", 0.1f) { back(); open(Route.Settings("look_home")) },
            Triple("lyrics_settings", 0.1f) { back(); open(Route.Settings("lyrics")) },
            Triple("scrobble", 0.1f) { back(); open(Route.Settings("scrobble")) },
            Triple("storage", 0.1f) { back(); open(Route.Settings("storage")) },
            // (2.0.0 b68 item 10: Spotify account with the stats group. Item 31's list of what was made ahead is not here:
            // like the gaps page it loads off the main thread, which Robolectric does not finish after the first page)
            Triple("spotify_account", 0.1f) { back(); open(Route.Settings("account")) },
            // (2.8.0: the 계정 page, a card per service, and the first-run guide's first card)
            Triple("accounts", 0.1f) { back(); open(Route.Settings("accounts")) },
            Triple("tour", 0.1f) { back(); open(Route.Settings("tour")) },
            Triple("recap_local", 0.12f) { back(); back(); open(Route.Recap(true)) },
        )
        val missing = ArrayList<String>()
        for ((name, least, go) in pages) {
            m.go()
            settle()
            val b = capture(act.window.decorView, name)
            if (drawn(b) <= least) missing += name
        }
        assertTrue("pages with too little drawn: $missing", missing.isEmpty())
    }

    private fun settle() = repeat(80) { Thread.sleep(15); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS) }

    private fun capture(v: View, name: String): Bitmap {
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        val dir = File("build/outputs/ui-screens").apply { mkdirs() }
        File(dir, "n9_$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp
    }

    /** Share of pixels clearly brighter than the page background: something was drawn there. */
    private fun drawn(b: Bitmap, top: Float = 0.15f, bottom: Float = 0.85f): Float {
        var n = 0; var all = 0
        for (y in (b.height * top).toInt() until (b.height * bottom).toInt() step 4) for (x in 0 until b.width step 4) {
            all++
            val c = b.getPixel(x, y)
            if ((c shr 16 and 255) + (c shr 8 and 255) + (c and 255) > 60) n++
        }
        return n.toFloat() / all
    }
}

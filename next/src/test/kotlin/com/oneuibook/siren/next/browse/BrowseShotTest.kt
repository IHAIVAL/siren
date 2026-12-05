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
        f.library()
        Wrapped.today = { java.util.Calendar.getInstance().apply { set(2026, java.util.Calendar.DECEMBER, 5) } }
        Images.fetch = Fixtures::fakeImage
        Images.dir = null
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
            Triple("library", 0.08f) { select(Tab.LIBRARY) },
            Triple("home", 0.12f) { select(Tab.HOME) },
            Triple("explore", 0.12f) { select(Tab.EXPLORE) },
            Triple("search", 0.12f) { select(Tab.SEARCH) },
            Triple("album", 0.08f) { select(Tab.HOME); open(Route.Detail(al)) },
            Triple("artist", 0.2f) { back(); open(Route.Artist(ar)) },
            Triple("menu", 0.2f) { menu.open(Items.item(Fixtures.track("t1", "Supernova Love", "IVE"))!!) },
            Triple("account", 0.1f) { menu.close(); back(); accountOpen = true },
            Triple("settings", 0.1f) { accountOpen = false; open(Route.Settings("main")) },
            Triple("appearance", 0.1f) { open(Route.Settings("appearance")) },
            Triple("navbar", 0.1f) { back(); open(Route.Settings("navbar")) },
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

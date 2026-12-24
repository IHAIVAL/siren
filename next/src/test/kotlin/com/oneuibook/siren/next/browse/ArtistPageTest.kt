package com.oneuibook.siren.next.browse

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.keep.ArtistKeep
import com.oneuibook.siren.next.keep.ColourKeep
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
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
import kotlin.math.abs

/**
 * ARTIST_PAGE_PLAN A3–A6, checked on what is drawn (one activity, its own JVM, as ListingRetryTest): Apple's photo and
 * logo on the artist page with its colour as the page's; shuffle · play · follow centred under it and doing what they
 * did; the name in big letters where Apple has no logo; a light page's dark text and dark accent (3:1 rule); the head
 * centred at the split's width; a kept record drawing the page's colour on the first frame with nothing asked of
 * Apple; the kept colours of a picture laying an album page's wash before its picture is read.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-night-xxhdpi")
class ArtistPageTest {
    private val played = ArrayList<String>()
    private val actions = object : BrowseActions {
        override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) { played += "ctx:$contextUri" }
        override fun playUris(uris: List<String>, index: Int) { played += "uris:" + uris.size }
        override fun openPlayer() {}
        override fun login() {}
    }
    private val asked = ArrayList<String>()
    private var page = "page_vaundy.html"
    private val original = ArtistArt.net
    private val originalFetch = Images.fetch

    @After fun back() { ArtistArt.net = original; Images.fetch = originalFetch; ArtistKeep.use(null); ColourKeep.use(null) }

    private fun res(n: String) = javaClass.classLoader!!.getResourceAsStream("apple-artist/$n")!!.readBytes()

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    // (nothing beneath a page that lies under another one: it stays made, but nobody can read or touch it, docs/ALBUM_STUTTER_PLAN.md S3)
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + if (n.config.isClearingSemantics) emptyList() else n.children.flatMap { all(it) }

    @Test fun artistPage() {
        val f = Fixtures("artist_page")
        f.library()
        Images.fetch = Fixtures::fakeImage
        Images.dir = null
        val keep = ArtistKeep(File(f.ctx.filesDir, "ap_keep").apply { deleteRecursively() }, File(f.ctx.cacheDir, "ap_keep").apply { deleteRecursively() })
        ArtistKeep.use(keep)
        val colours = ColourKeep(File(f.ctx.filesDir, "ap_colours.json").apply { delete() })
        ColourKeep.use(colours)
        ArtistArt.net = ArtistArt.Net { url, _ ->
            asked += url
            when {
                url.startsWith("https://itunes.apple.com/search?term=IVE") -> ArtistArt.Got(200, ("""{"results":[{"wrapperType":"artist","artistName":"IVE",""" +
                    """"artistLinkUrl":"https://music.apple.com/kr/artist/ive/1594159996?uo=4","artistId":1594159996}]}""").toByteArray())
                url.startsWith("https://itunes.apple.com/lookup?id=1594159996") -> ArtistArt.Got(200,
                    """{"results":[{"wrapperType":"track","trackName":"Supernova Love","collectionName":"Supernova Love - Single"}]}""".toByteArray())
                url.startsWith("https://music.apple.com/kr/artist/ive/1594159996") -> ArtistArt.Got(200, res(page))
                url.startsWith("https://is") -> ArtistArt.Got(200, Fixtures.fakeImage(url))
                else -> ArtistArt.Got(404, null)
            }
        }
        // (A8) a clip player that needs no surface, as the Canvas checks have
        val app = f.ctx as com.oneuibook.siren.next.SirenApp
        val clipsWas = app.clips
        val urls = ArrayList<String>()
        app.clips = object : com.oneuibook.siren.next.playback.ClipPlayers {
            override val needsSurface = false
            override fun make() = object : com.oneuibook.siren.next.playback.ClipPlayer {
                override fun open(file: File, surface: android.view.Surface?, firstFrame: () -> Unit) {}
                override fun openUrl(url: String, surface: android.view.Surface?, firstFrame: () -> Unit) { urls += url; firstFrame() }
                override fun play(on: Boolean) {}
                override val durationMs = 0L
                override fun release() {}
            }
            override fun frames(file: File, everyMs: Long, w: Int, h: Int): List<IntArray>? = null
        }
        // (Robolectric's network counts as a paid one: clips allowed on it for this check)
        val canvasWas = com.oneuibook.siren.next.settings.Looks.canvas
        com.oneuibook.siren.next.settings.Looks.setCanvas(f.prefs, com.oneuibook.siren.next.art.CanvasStore.Mode.ALWAYS)
        val m = f.model
        val split = SplitMove({ 1f }, 300f)
        var splitOn by mutableStateOf(false)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            CompositionLocalProvider(LocalSplitMove provides if (splitOn) split else null) {
                BrowseHost(m, actions, Modifier.fillMaxSize(), PaddingValues(top = 32.dp, bottom = 80.dp), cover = listOf(0xFFD03A4A.toInt(), 0xFF3050C0.toInt()))
            }
        }
        val d = act.resources.displayMetrics.density
        fun settle(n: Int = 80) = repeat(n) { Thread.sleep(15); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); root(act.window.decorView)?.measureAndLayoutForTest() }
        fun nodes() = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode)
        fun tag(t: String) = nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == t }
        fun click(t: String) {
            fun clickable(n: SemanticsNode): SemanticsNode? =
                if (n.config.getOrNull(SemanticsActions.OnClick) != null) n else n.children.firstNotNullOfOrNull { clickable(it) }
            clickable(tag(t)!!)!!.config[SemanticsActions.OnClick].action!!.invoke()
        }
        fun shot(name: String): Bitmap {
            val v = act.window.decorView
            val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(b))
            File(File("build/outputs/ui-screens").apply { mkdirs() }, "artist_$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            return b
        }
        fun near(c: Int, want: Int, tol: Int = 14) = abs((c shr 16 and 255) - (want shr 16 and 255)) <= tol &&
            abs((c shr 8 and 255) - (want shr 8 and 255)) <= tol && abs((c and 255) - (want and 255)) <= tol
        val problems = ArrayList<String>()
        fun check(id: String, ok: Boolean, detail: String) { if (!ok) problems += "$id: $detail" }
        fun cx(t: String) = tag(t)?.boundsInRoot?.center?.x?.div(d)
        val ar = Items.of(JSONArray().put(JSONObject(f.answers.getValue("/artists/a1")().body))).first()

        // ---- A3/A4: Apple's photo and logo, its colour as the page's, the buttons centred and working
        m.select(Tab.HOME)
        m.open(Route.Artist(ar))
        settle(160)
        val b1 = shot("apple")
        val rec = keep.get("a1")
        check("A1", rec?.found == true && rec.bg == 0xFFB31E23.toInt(), "record from Apple's page: $rec, asked $asked")
        check("A3 logo", tag(TAG_ARTIST_LOGO) != null && tag(TAG_ARTIST_NAME) == null, "logo shown instead of the name")
        val w = 411f
        for (t in listOf(TAG_ARTIST_SHUFFLE, TAG_ARTIST_PLAY, TAG_ARTIST_FOLLOW)) check("A3 $t", tag(t) != null, "button there")
        check("A3 centred", cx(TAG_ARTIST_PLAY)?.let { abs(it - w / 2) < 2f } == true && cx(TAG_ARTIST_LOGO)?.let { abs(it - w / 2) < 2f } == true,
            "play ${cx(TAG_ARTIST_PLAY)}, logo ${cx(TAG_ARTIST_LOGO)} of $w")
        check("A3 row", (cx(TAG_ARTIST_SHUFFLE) ?: 999f) < (cx(TAG_ARTIST_PLAY) ?: 0f) && (cx(TAG_ARTIST_PLAY) ?: 999f) < (cx(TAG_ARTIST_FOLLOW) ?: 0f),
            "shuffle · play · follow in one row")
        val playB = tag(TAG_ARTIST_PLAY)!!.boundsInRoot
        val logoB = tag(TAG_ARTIST_LOGO)!!.boundsInRoot
        check("A3 under", playB.top > logoB.bottom, "the buttons under the logo")
        // the page's colour: at the page's left margin under the head, Apple's bgColor (B31E23)
        val y = (playB.bottom + 40 * d).toInt()
        check("A4 colour", near(b1.getPixel((4 * d).toInt(), y), 0xFFB31E23.toInt()), "page at margin = #" + Integer.toHexString(b1.getPixel((4 * d).toInt(), y)))
        // key colour FFD83A has 3:1 on that red: the play button wears it
        check("A4 accent", near(b1.getPixel((playB.left + 6 * d).toInt(), playB.center.y.toInt()), 0xFFFFD83A.toInt(), 30),
            "play = #" + Integer.toHexString(b1.getPixel((playB.left + 6 * d).toInt(), playB.center.y.toInt())))
        check("A8 motion", urls == listOf("https://mvod.itunes.apple.com/itunes-assets/HLSMusic/vaundy/P1.m3u8"),
            "Apple's moving photo played from its address: $urls")
        played.clear()
        click(TAG_ARTIST_PLAY); click(TAG_ARTIST_SHUFFLE)
        check("A3 play", played == listOf("ctx:spotify:artist:a1", "uris:6"), "play the artist, shuffle its top songs: $played")
        // (merged with API_MIN_PLAN C2: whether the artist is followed comes from the kept list of followed artists, and
        // the fixture library follows a1, so the first tap unfollows and the second follows again)
        f.ok("DELETE /me/library?uris=spotify%3Aartist%3Aa1", "{}"); f.ok("PUT /me/library?uris=spotify%3Aartist%3Aa1", "{}")
        val before = f.sent.size
        click(TAG_ARTIST_FOLLOW); settle(20)
        val unfollow = f.sent.drop(before)
        val mid = f.sent.size
        click(TAG_ARTIST_FOLLOW); settle(20)
        check("A3 follow", unfollow.any { it.startsWith("DELETE /me/library?uris=") && it.contains("a1") } &&
            f.sent.drop(mid).any { it.startsWith("PUT /me/library?uris=") && it.contains("a1") }, "unfollow sent: $unfollow, follow sent: ${f.sent.drop(mid)}")

        // ---- A3 split: the head at the split's width, centred in it
        splitOn = true
        settle(30)
        shot("split")
        check("A3 split", cx(TAG_ARTIST_PLAY)?.let { abs(it - 150f) < 2f } == true, "play at ${cx(TAG_ARTIST_PLAY)} in a 300dp page")
        splitOn = false
        settle(20)

        // ---- A5: kept, the page's colour is there on the first frame, nothing asked of Apple
        m.back(); settle(30)
        asked.clear()
        m.open(Route.Artist(ar))
        settle(12)
        val b2 = shot("kept_first_frame")
        val y2 = (tag(TAG_ARTIST_PLAY)!!.boundsInRoot.bottom + 40 * d).toInt()
        check("A5 first frame", near(b2.getPixel((4 * d).toInt(), y2), 0xFFB31E23.toInt()), "first frame = #" + Integer.toHexString(b2.getPixel((4 * d).toInt(), y2)))
        settle(60)
        check("A5 nothing asked", asked.isEmpty(), "Apple asked again: $asked")

        // (12-2) the narrow page keeps the one column: no side-by-side head row
        check("12-2 narrow", tag(TAG_ARTIST_LATEST_HEAD) == null && tag(TAG_ARTIST_TOP_HEAD) == null,
            "a 411dp page has the plain popular-songs list")

        // ---- A3/A4 without a logo, a light page: the name, dark text, a dark accent; and (G12 12-1) the round head,
        // since this page has no wideArtwork
        m.back(); settle(30)
        keep.clear()
        val motions = urls.size
        page = "page_nologo.html"
        m.open(Route.Artist(ar))
        settle(160)
        val b3 = shot("nologo")
        check("A3 name", tag(TAG_ARTIST_NAME) != null && tag(TAG_ARTIST_LOGO) == null, "the name instead of a logo")
        check("A3 name centred", cx(TAG_ARTIST_NAME)?.let { abs(it - w / 2) < 2f } == true, "name at ${cx(TAG_ARTIST_NAME)}")
        // (12-1) the round photo and no photo across the page; its record says which shape it is
        check("12-1 shape kept", keep.get("a1")?.shape == ArtistKeep.SHAPE_ROUND, "round shape kept: " + keep.get("a1")?.shape)
        check("12-1 round", tag(TAG_ARTIST_ROUND) != null && tag(TAG_ARTIST_PHOTO) == null,
            "round photo ${tag(TAG_ARTIST_ROUND) != null}, full-width photo ${tag(TAG_ARTIST_PHOTO) != null}")
        val circle = tag(TAG_ARTIST_ROUND)?.boundsInRoot
        check("12-1 round centred", cx(TAG_ARTIST_ROUND)?.let { abs(it - w / 2) < 2f } == true, "circle at ${cx(TAG_ARTIST_ROUND)}")
        val wantSide = (w * ArtistLook.ROUND_PART).coerceIn(ArtistLook.ROUND_MIN.value, ArtistLook.ROUND_MAX.value)
        check("12-1 round size", circle != null && abs(circle.width / d - wantSide) < 2f && abs(circle.height / d - wantSide) < 2f,
            "circle ${circle?.width?.div(d)} x ${circle?.height?.div(d)} dp, wanted $wantSide")
        check("12-1 round order", circle != null && tag(TAG_ARTIST_NAME)!!.boundsInRoot.top >= circle.bottom - 1f &&
            tag(TAG_ARTIST_PLAY)!!.boundsInRoot.top > tag(TAG_ARTIST_NAME)!!.boundsInRoot.bottom - 1f, "name under the circle, the buttons under the name")
        // the buttons are the same row doing the same thing in both shapes
        played.clear()
        click(TAG_ARTIST_PLAY); click(TAG_ARTIST_SHUFFLE)
        check("12-1 round buttons", played == listOf("ctx:spotify:artist:a1", "uris:6"), "play and shuffle on the round head: $played")
        check("12-1 round row", (cx(TAG_ARTIST_SHUFFLE) ?: 999f) < (cx(TAG_ARTIST_PLAY) ?: 0f) && (cx(TAG_ARTIST_PLAY) ?: 999f) < (cx(TAG_ARTIST_FOLLOW) ?: 0f),
            "shuffle · play · follow in one row")
        val pb = tag(TAG_ARTIST_PLAY)!!.boundsInRoot
        val y3 = (pb.bottom + 40 * d).toInt()
        check("A4 light page", near(b3.getPixel((4 * d).toInt(), y3), 0xFFF0EEE8.toInt()), "page = #" + Integer.toHexString(b3.getPixel((4 * d).toInt(), y3)))
        // keyColor F3F1EA has no 3:1 on F0EEE8: textColor1 (1A1A1A) is the accent
        check("A4 contrast", near(b3.getPixel((pb.left + 6 * d).toInt(), pb.center.y.toInt()), 0xFF1A1A1A.toInt(), 30),
            "play = #" + Integer.toHexString(b3.getPixel((pb.left + 6 * d).toInt(), pb.center.y.toInt())))
        // the popular songs' titles read dark on it (some pixel of the first row darker than the page)
        val rowY = nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == "Supernova Love" } == true }?.boundsInRoot
        val dark = rowY != null && (rowY.left.toInt() until rowY.right.toInt() step 2).any { x -> val c = b3.getPixel(x, rowY.center.y.toInt()); (c shr 16 and 255) < 80 && (c and 255) < 80 }
        check("A4 text", dark, "a song title in dark letters on the light page ($rowY)")

        // ---- A6: an album page's wash from the kept colours, before (without) its picture
        m.back(); settle(30)
        // (a picture that never comes: the wash can only be the kept colours)
        Images.fetch = { u -> if (u.contains("never")) null else Fixtures.fakeImage(u) }
        val al = Items.of(JSONArray().put(JSONObject(f.answers.getValue("/albums/al_t1")().body).put("images", Fixtures.img("never")))).first()
        colours.put(al.bigImage ?: al.image!!, intArrayOf(0xFF10C040.toInt(), 0xFF10C040.toInt(), 0xFF10C040.toInt()))
        m.open(Route.Detail(al))
        settle(12)
        val b4 = shot("wash_kept")
        // (b83 album page design: the page's colour is the kept one; the cover now runs across the page's top, so the
        // colour is read just under it, beside the title, instead of at 200dp, which is inside the cover now)
        val hero = nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_ALBUM_HERO }?.boundsInRoot
        val c = b4.getPixel((20 * d).toInt(), ((hero?.bottom ?: (200 * d)) + 30 * d).toInt().coerceAtMost(b4.height - 1))
        check("A6 wash", (c shr 8 and 255) > (c shr 16 and 255) + 20 && (c shr 8 and 255) > (c and 255) + 20, "kept green wash on the first frame: #" + Integer.toHexString(c))

        // (A8) no moving photo where Apple has none
        check("A8 none", urls.size == motions, "a moving photo opened for an artist without one: $urls")
        app.clips = clipsWas
        com.oneuibook.siren.next.settings.Looks.setCanvas(f.prefs, canvasWas)
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

}

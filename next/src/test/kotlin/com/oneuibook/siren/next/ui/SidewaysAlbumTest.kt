package com.oneuibook.siren.next.ui

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.AlbumWash
import com.oneuibook.siren.next.browse.Fixtures
import com.oneuibook.siren.next.browse.Items
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.browse.TAG_ALBUM_HERO
import com.oneuibook.siren.next.browse.TAG_ALBUM_PLAY
import com.oneuibook.siren.next.browse.TAG_ALBUM_SHUFFLE
import com.oneuibook.siren.next.layout.Box as LBox
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/** An album and a Spotify playlist of [SONGS] songs in the whole app, and where their parts are, frame by frame. */
abstract class SidewaysPages : SmallMotionRig() {
    protected val m get() = app.browse
    protected val whole get() = LBox(0f, 0f, w, h)

    protected fun begin() {
        start(); settle(900)
        // (home's breathing glow and the song's clock stand still for the pictures)
        m.prefs.edit().putBoolean(AlbumWash.PREF, false).commit()
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }
        val songs = (1..SONGS).map { Fixtures.track("s$it", "Song number $it", "IVE", "al_t1") }
        f.ok("/albums/al_t1", Fixtures.album("al_t1", "Album Supernova Love", "IVE").put("tracks", JSONObject(Fixtures.page(*songs.toTypedArray()))).toString())
        val items = JSONArray(songs.map { JSONObject().put("item", it) })
        f.ok("/playlists/p1", Fixtures.playlist("p1", "드라이브").put("items", JSONObject().put("items", items).put("total", SONGS)).toString())
        f.ok("/playlists/p1/items?limit=50", JSONObject().put("items", items).toString())
    }

    protected fun openAlbum() = show(Items.of(JSONArray().put(JSONObject(f.answers.getValue("/albums/al_t1")().body))).first())
    protected fun openList() = show(Items.of(JSONArray().put(Fixtures.playlist("p1", "드라이브"))).first())
    private fun show(item: com.oneuibook.siren.next.browse.BrowseItem) {
        // (a window of two panes opens the player beside the pages by itself)
        if (motion.open.value > 0f) { motion.run(motion.open, 0f); settle(1200) }
        m.select(Tab.HOME); while (m.stack().isNotEmpty()) m.back()
        settle(600); m.open(Route.Detail(item)); settle(2000)
    }

    private fun placed(n: SemanticsNode): LBox = n.positionInRoot.let { LBox.ltwh(it.x / dd, it.y / dd, n.size.width / dd, n.size.height / dd) }
    /** Where all of the node tagged [tag] is, dp, also what is outside the window of it. */
    protected fun part(tag: String): LBox = partIfMade(tag) ?: error("no $tag")
    /** [part], null while its list has let it go. */
    protected fun partIfMade(tag: String): LBox? = nodes().lastOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == tag }?.let { placed(it) }
    private fun says(n: SemanticsNode, s: String) = n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == s } == true
    protected fun words(s: String): List<LBox> = nodes().filter { says(it, s) }.map { placed(it) }
    /** The name of song [i] in its list; null while it isn't made. */
    protected fun song(i: Int): LBox? = words("Song number $i").firstOrNull()
    /** The songs whose names are in sight between [t] and [b]. */
    protected fun songs(t: Float, b: Float): List<Int> = (1..SONGS).filter { i -> song(i)?.let { it.t >= t && it.b <= b } == true }

    /** The page's own parts and its first songs, null what isn't made now. */
    protected fun parts(album: Boolean): Map<String, LBox?> = linkedMapOf("cover" to partIfMade(TAG_ALBUM_HERO),
        "play" to (if (album) partIfMade(TAG_ALBUM_PLAY) else words(str(R.string.play)).firstOrNull())) +
        (if (album) mapOf("shuffle" to partIfMade(TAG_ALBUM_SHUFFLE)) else emptyMap()) + (1..5).associate { "song $it" to song(it) }

    companion object { const val SONGS = 14 }
}

/**
 * An album's and a playlist's page in two columns (user card 12-24 23:45 KST): on a phone on its side the first screen
 * shows songs beside the cover and no bar is over the play button; the cover and the buttons stay as the songs scroll,
 * by a finger on either; and so on a 폴드 울트라 and a tablet on their sides.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h1000dp-night-mdpi")
class SidewaysAlbumTest : SidewaysPages() {
    @Test fun twoColumns() {
        begin()
        device("phone", 891f, 411f); resize(891f, 411f)
        openAlbum(); page("phone, album", 4); openList(); page("phone, playlist", 4, album = false)
        device("fold_ultra_cover", 905f, 369f); resize(905f, 369f)
        openAlbum(); page("cover screen, album", 3); openList(); page("cover screen, playlist", 3, album = false)
        device("wide_fold_cover", 751f, 475f); resize(751f, 475f)
        openAlbum(); page("wide fold cover screen, album", 5)
        device("fold_ultra", 823f, 707f); resize(823f, 707f)
        openAlbum(); page("unfolded, album", 7); openList(); page("unfolded, playlist", 7, album = false)
        device("tablet", 1400f, 876f); resize(1400f, 876f)
        openAlbum(); page("tablet, album", 9)
        // (its songs' column is wide: the artists in a column of their own, as on the wide page)
        assertTrue("the artists' column: ${words("IVE")}", words("IVE").size > 3)
        turned()
    }

    private fun bars(): List<LBox> = Dock.drawn!!.let { listOfNotNull(it.pill, it.mini) }
    private fun apart(a: LBox, b: LBox) = a.r <= b.l + 0.01f || b.r <= a.l + 0.01f || a.b <= b.t + 0.01f || b.b <= a.t + 0.01f
    private fun play(album: Boolean): LBox = if (album) part(TAG_ALBUM_PLAY) else words(str(R.string.play)).first()

    private fun page(what: String, atLeast: Int, album: Boolean = true) {
        val before = look(whole)
        // (a bar at the right is over no song)
        val foot = bars().minOf { if (Dock.drawn!!.stand == null && it.t > h / 2f && it.r > song(1)!!.l) it.t else h }
        val seen = songs(0f, foot)
        assertTrue("$what: songs on the first screen $seen", seen.size >= atLeast && seen.first() == 1)
        val cover = part(TAG_ALBUM_HERO); val play = play(album); val first = song(1)!!
        for (b in bars()) assertTrue("$what: the bar $b is over neither the cover $cover nor play $play", apart(b, cover) && apart(b, play))
        assertTrue("$what: all of the cover and of play in the window", cover.t >= 0f && cover.b <= h && play.r <= w && play.b <= h && cover.w == cover.h)
        assertTrue("$what: the songs beside the cover", first.l > cover.r)
        if (album) assertTrue("$what: shuffle beside play", part(TAG_ALBUM_SHUFFLE).let { it.r <= play.l && abs(it.cy - play.cy) < 1f })

        // the songs scroll, the head stays
        fun moved(from: Pair<Float, Float>, dy: Float) {
            val y0 = song(5)?.t ?: error("$what: no fifth song")
            down(from); move(0f, dy, 10); val y1 = song(5)!!.t; taken(); settle(900)
            assertTrue("$what: a finger at $from moves the songs: $y0 to $y1", if (dy < 0) y1 < y0 - 40f else y1 > y0 + 40f)
            assertEquals("$what: the cover stays", cover, part(TAG_ALBUM_HERO)); assertEquals("$what: play stays", play, play(album))
        }
        moved(first.l + 60f to h * 0.6f, -120f)
        val scrolled = look(whole)
        // (nothing of the songs is seen through the names and the buttons, nor on the cover)
        for ((name, box) in listOf("cover" to cover, "play" to play)) {
            var off = 0
            before.each { x, y, c -> if (x > box.l + 1 && x < box.r - 1 && y > box.t + 1 && y < box.b - 1 && apart(c, scrolled.at(x, y)) > 12) off++ }
            assertEquals("$what: the $name looks the same", 0, off)
        }
        moved(cover.cx to cover.cy, 130f)
        // to the end: the last song is over the bar
        repeat(6) { down(first.l + 60f to h * 0.75f); move(0f, -h * 0.5f, 6); up(); settle(500) }
        settle(700)
        assertTrue("$what: the last song ${song(SONGS)} over $foot", song(SONGS)!!.b <= foot)
        assertEquals("$what: the cover stays", cover, part(TAG_ALBUM_HERO))
        repeat(6) { down(first.l + 60f to h * 0.35f); move(0f, h * 0.5f, 6); up(); settle(500) }
        settle(900)
        assertEquals("$what: at the top again", first.t, song(1)!!.t, 0.6f)

        // play plays, Back goes back
        f.sent.clear()
        press(play.cx to play.cy); settle(600)
        assertTrue("$what: played ${f.sent}", f.sent.any { it.startsWith("PUT /me/player/play") })
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }; settle(300)
        val back = nodes().last { n -> n.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it == "back" } == true }.boundsInRoot
        press(back.center.x / dd to back.center.y / dd); settle(1200)
        assertEquals("$what: back", 0, m.stack().size)
    }

    // turned upright and back: the songs seen stay
    private fun turned() {
        device("phone", 891f, 411f); resize(891f, 411f)
        openAlbum()
        val x = song(1)!!.l + 60f
        repeat(2) { down(x to 300f); move(0f, -200f, 10); taken(); settle(400) }
        val at = songs(80f, h).first()
        resize(411f, 891f)
        assertTrue("upright: song $at of ${songs(0f, h)}", at in songs(0f, h))
        resize(891f, 411f)
        assertTrue("on its side again: song $at of ${songs(0f, h)}", at in songs(0f, h))
        m.back(); settle(600)
    }
}

package com.oneuibook.siren.next.browse

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.ui.Frames
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The user's spec of 01-02, 11.2: a Siren playlist's songs on the phone picked several at a time, drawn to another place by
 * their handles (all that are picked together), moved without a drag too, and taken out together after one question; 11.4:
 * what is taken out of a playlist of the app's stays on Spotify. Pictures: SONG_EDIT_SHOTS.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-mdpi")
class SongEditPageTest {
    private lateinit var f: Fixtures
    private lateinit var pls: UnifiedPlaylists
    private lateinit var dir: File
    private lateinit var id: String
    private var act: ComponentActivity? = null
    private val played = ArrayList<Int>()
    private val told = ArrayList<String>()
    private val m get() = f.model

    @Before fun start() { Frames.fresh(); Frames.pace(); Images.fetch = Fixtures::fakeImage; Images.dir = null }
    @After fun end() { act?.setContent {}; org.robolectric.shadows.ShadowLooper.idleMainLooper(); act?.finish() }

    private val actions = object : BrowseActions {
        override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) { played += fallbackIndex }
        override fun playShared(id: String, index: Int, shuffle: Boolean) { played += index }
        override fun playUris(uris: List<String>, index: Int) { played += index }
        override fun openPlayer() {}
        override fun login() {}
    }

    private fun song(n: Int) = UnifiedPlaylists.Entry(id = "s$n", uri = "spotify:track:s$n", title = "곡 $n", artist = "가수 $n", art = "https://i.scdn.co/image/c$n")

    /** The page of a playlist of [n] songs, [likes]: the liked list. */
    private fun open(name: String, n: Int, likes: Boolean = false) {
        f = Fixtures(name)
        dir = File(f.ctx.filesDir, name).also { it.deleteRecursively(); it.mkdirs() }
        pls = UnifiedPlaylists(dir, { "좋아요 표시한 곡" })
        m.playlists = pls
        id = if (likes) { pls.liked(true); UnifiedPlaylists.LIKED_ID } else pls.create("드라이브", "")!!.id
        assertEquals(n, pls.addEntries(id, (1..n).map(::song)))
        // (a liked song goes to the top: as the others here, 1 first)
        if (likes && pls.get(id)!!.tracks.first().id != "s1") pls.moveTracks(id, (n - 1 downTo 0).toList().sorted(), 0)
        pls.sync = object : UnifiedPlaylists.Sync {
            override fun liked(uri: String, on: Boolean) { told += "liked $uri $on" }
            override fun added(playlistId: String, uris: List<String>) { told += "added" }
            override fun deleted(playlistId: String) { told += "deleted" }
        }
        m.select(Tab.SHARED)
        m.open(Route.Shared(id))
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act!!.setContent { BrowseHost(m, actions, Modifier.fillMaxSize(), PaddingValues(bottom = 80.dp)) }
        settle()
        until("the songs") { title(1) != null }
    }

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + if (n.config.isClearingSemantics) emptyList() else n.children.flatMap { all(it) }
    private fun nodes() = all(root(act!!.window.decorView)!!.also { it.measureAndLayoutForTest() }.semanticsOwner.unmergedRootSemanticsNode)
    private fun textsOf(l: List<SemanticsNode>) = l.flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
    private fun texts() = textsOf(nodes())
    private fun tagged(tag: String) = nodes().filter { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
    private fun one(tag: String) = tagged(tag).singleOrNull() ?: error("$tag: ${tagged(tag).size}; ${texts()}")
    private fun title(n: Int) = nodes().firstOrNull { l -> l.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == "곡 $n" } }
    /** The row of the song [n]. */
    private fun row(n: Int) = nodes().filter { it.config.getOrNull(SemanticsActions.OnClick) != null && "곡 $n" in textsOf(all(it)) }.minByOrNull { all(it).size } ?: error("no row $n in ${texts()}")
    private fun grip(n: Int) = all(row(n)).first { it.config.getOrNull(SemanticsProperties.TestTag) == SongEdit.TAG_GRIP }
    private fun order() = pls.get(id)!!.tracks.map { it.id.drop(1).toInt() }
    private fun picked() = m.songEdit!!.t.pickedPlaces().map { order()[it] }

    private fun settle() { repeat(3) { Frames.run(300); Frames.work(6) } }
    private fun until(what: String, ok: () -> Boolean) {
        repeat(60) { if (ok()) return; Frames.work(2); Frames.run(32) }
        throw AssertionError("never: $what\n${texts()}")
    }
    private fun tap(n: SemanticsNode) { n.config[SemanticsActions.OnClick].action!!.invoke(); settle() }
    private fun hold(n: SemanticsNode) { n.config[SemanticsActions.OnLongClick].action!!.invoke(); settle() }
    /** What can be tapped with the words [t] on it, or called so. */
    private fun said(t: String): SemanticsNode {
        val l = nodes().filter { it.config.getOrNull(SemanticsActions.OnClick) != null }
        return l.filter { t in textsOf(all(it)) }.minByOrNull { all(it).size } ?: l.firstOrNull { it.config[SemanticsActions.OnClick].label == t } ?: error("no $t in ${texts()}")
    }
    private fun does(n: SemanticsNode, what: String) { n.config[SemanticsActions.CustomActions].first { it.label == what }.action(); settle() }
    private fun edit(first: Int? = null) {
        if (first == null) tap(said(org.robolectric.RuntimeEnvironment.getApplication().getString(com.oneuibook.siren.next.R.string.a11y_more))) else hold(row(first))
        tap(said("여러 곡 선택"))
        assertNotNull("the songs are being edited", m.songEdit)
        toTop()
    }
    private fun toTop() { m.songEdit!!.t.list.requestScrollToItem(1, 0); settle() }

    private fun shot(name: String) {
        if (System.getenv("SONG_EDIT_SHOTS") == null) return
        val v = act!!.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
        File("build/outputs/ui-screens").apply { mkdirs() }.resolve("song_edit_$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun touch(k: Int, p: Offset, t0: Long) { act!!.window.decorView.dispatchTouchEvent(MotionEvent.obtain(t0, SystemClock.uptimeMillis(), k, p.x, p.y, 0)) }
    /** The handle of the song [n] held and taken to [y]; the finger is still down. */
    private fun carry(n: Int, y: Float): Pair<Offset, Long> {
        val from = grip(n).boundsInRoot.center
        val to = Offset(from.x, y)
        val t0 = SystemClock.uptimeMillis()
        touch(MotionEvent.ACTION_DOWN, from, t0); Frames.run(16)
        for (i in 1..12) { touch(MotionEvent.ACTION_MOVE, from + (to - from) * (i / 12f), t0); Frames.run(16) }
        return to to t0
    }
    private fun drop(at: Pair<Offset, Long>) { touch(MotionEvent.ACTION_UP, at.first, at.second); frames(20); settle() }
    /** [n] frames, the page laid out in each as on a device (Robolectric lays it out only when it is asked). */
    private fun frames(n: Int, seen: () -> Unit = {}) = repeat(n) { Frames.run(16); nodes(); seen() }
    /** Over the upper half of the song [n]'s row. */
    private fun over(n: Int) = row(n).boundsInRoot.let { it.top + it.height * 0.25f }

    @Test fun severalArePickedAndTakenOutAfterAQuestion() {
        open("se_out", 8)
        assertTrue("the songs play, no boxes", tagged(SongPick.TAG_BOX).isEmpty() && tagged(SongEdit.TAG_BAR).isEmpty())
        edit()
        assertTrue("nothing is picked yet", picked().isEmpty())
        tap(row(2)); tap(row(4)); tap(row(5)); tap(row(4))
        assertEquals("a tap picks and unpicks", listOf(2, 5), picked())
        tap(row(3))
        assertTrue("and plays nothing", played.isEmpty())
        assertTrue("the bar counts them: ${texts()}", "3곡 선택" in textsOf(all(one(SongEdit.TAG_BAR))) || texts().any { it.startsWith("3곡") })
        shot("picked")
        tap(one(SongEdit.TAG_OUT))
        assertEquals("not before the answer", 8, order().size)
        assertTrue("how many, and that Spotify keeps them: ${texts()}", "3곡을 뺄까요?" in texts() && "Spotify에서는 그대로예요 · 드라이브" in texts())
        shot("ask")
        tap(said("취소"))
        assertEquals((1..8).toList(), order())
        assertEquals("they stay picked", listOf(2, 3, 5), picked())
        tap(one(SongEdit.TAG_OUT))
        tap(said("플레이리스트에서 삭제"))
        assertEquals(listOf(1, 4, 6, 7, 8), order())
        assertTrue("nothing of it goes to Spotify: $told", told.isEmpty())
        assertTrue("the editing goes on, with nothing picked", picked().isEmpty())
        assertEquals("and it is in the file", listOf("s1", "s4", "s6", "s7", "s8"), UnifiedPlaylists(dir, { "" }).get(id)!!.tracks.map { it.id })
        // (all of them, and none)
        tap(one(SongEdit.TAG_ALL)); assertEquals(5, picked().size)
        tap(one(SongEdit.TAG_ALL)); assertTrue(picked().isEmpty())
        tap(said("완료"))
        assertNull(m.songEdit)
        tap(row(4))
        assertEquals("a tap plays again", listOf(1), played)
    }

    /** A key of a keyboard; Robolectric has no one to take the window out of its touch mode. */
    private fun key(code: Int, meta: Int = 0) {
        val root = View::class.java.getMethod("getViewRootImpl").invoke(act!!.window.decorView)!!
        root.javaClass.getDeclaredMethod("ensureTouchModeLocally", Boolean::class.javaPrimitiveType).apply { isAccessible = true }.invoke(root, false)
        for (a in 0..1) act!!.dispatchKeyEvent(android.view.KeyEvent(0, SystemClock.uptimeMillis(), a, code, 0, meta, 7, 0, 0, android.view.InputDevice.SOURCE_KEYBOARD))
        settle()
    }
    private val alt = android.view.KeyEvent.META_ALT_ON or android.view.KeyEvent.META_ALT_LEFT_ON
    private fun focus(n: SemanticsNode) { key(android.view.KeyEvent.KEYCODE_SHIFT_LEFT); n.config[androidx.compose.ui.semantics.SemanticsActions.RequestFocus].action!!.invoke(); settle() }
    private fun focused(words: List<String>) = nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.Focused) == true }?.let { n -> all(n).flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }.firstOrNull { it in words } }

    /** Alt with Up or Down moves the row the keyboard is at, and all that is picked with it. */
    @Test fun aKeyMovesThem() {
        Keys.here = true
        try {
            open("se_keys", 8)
            edit()
            val down = android.view.KeyEvent.KEYCODE_DPAD_DOWN; val up = android.view.KeyEvent.KEYCODE_DPAD_UP
            val titles = (1..8).map { "곡 $it" }
            fun at(n: Int) = nodes().last { it.config.getOrNull(SemanticsActions.RequestFocus) != null && "곡 $n" in textsOf(all(it)) }
            focus(at(2)); assertEquals("곡 2", focused(titles))
            key(down, alt); key(down, alt)
            assertEquals(listOf(1, 3, 4, 2, 5, 6, 7, 8), order()); assertEquals("곡 2", focused(titles))
            key(android.view.KeyEvent.KEYCODE_ENTER); tap(row(4))
            assertEquals(listOf(2, 4), picked().sorted())
            key(up, alt); assertEquals("both", listOf(1, 4, 2, 3, 5, 6, 7, 8), order())
        } finally { Keys.here = false }
    }

    @Test fun aRowIsDrawnByItsHandleAndTakesWhatIsPickedAlong() {
        open("se_drag", 12)
        edit(first = 3)
        assertEquals("from a song's own menu: it is picked", listOf(3), picked())
        toTop()
        // (one that is not picked goes alone; the rows between close up over its old place, and it stands where they made room)
        val tops = (1..5).associateWith { row(it).boundsInRoot.top }
        val a = carry(1, over(4))
        frames(15)
        assertEquals(1, tagged(SongEdit.TAG_HAND).size)
        for (n in 2..4) assertEquals("$n made room", tops.getValue(n - 1), row(n).boundsInRoot.top, 1f)
        assertEquals("5 stays", tops.getValue(5), row(5).boundsInRoot.top, 1f)
        assertEquals("nothing is moved while it is held", (1..12).toList(), order())
        // (let go: the rows that made room are where they belong already, and not one frame shows them elsewhere)
        touch(MotionEvent.ACTION_UP, a.first, a.second)
        frames(20) { for (n in 2..4) assertEquals("$n stays as the list takes its new order", tops.getValue(n - 1), row(n).boundsInRoot.top, 1f) }
        settle()
        assertEquals(listOf(2, 3, 4, 1, 5, 6, 7, 8, 9, 10, 11, 12), order())
        assertEquals(tops.getValue(4), row(1).boundsInRoot.top, 1f)
        assertTrue("the hand is empty", tagged(SongEdit.TAG_HAND).isEmpty() && m.songEdit!!.hand == null)
        assertEquals("the pick is the same song", listOf(3), picked())
        // (several that stand apart come together where one of them is put)
        tap(row(4)); tap(row(6))
        drop(carry(6, over(6)))
        assertEquals("let go over its own place: nothing changes", listOf(2, 3, 4, 1, 5, 6, 7, 8, 9, 10, 11, 12), order())
        val b = carry(6, over(2))
        shot("drag")
        drop(b)
        assertEquals(listOf(3, 4, 6, 2, 1, 5, 7, 8, 9, 10, 11, 12), order())
        assertEquals("they stay picked", listOf(3, 4, 6), picked())
        assertEquals("the order is in the file", order(), UnifiedPlaylists(dir, { "" }).get(id)!!.tracks.map { it.id.drop(1).toInt() })
        assertTrue(told.isEmpty() && played.isEmpty())
    }

    @Test fun theListGoesAlongAtItsEdgeAndStaysWhereItIsAfter() {
        open("se_edge", 40)
        edit()
        toTop()
        val t = m.songEdit!!.t
        val first = t.list.firstVisibleItemIndex to t.list.firstVisibleItemScrollOffset
        // (the first row on the screen is put elsewhere: the list does not run after it)
        drop(carry(1, over(5)))
        assertEquals(listOf(2, 3, 4, 5, 1), order().take(5))
        assertEquals("the page stays", first, t.list.firstVisibleItemIndex to t.list.firstVisibleItemScrollOffset)
        val at = carry(2, 800f)
        frames(90)
        assertTrue("gone on to ${t.list.firstVisibleItemIndex}", t.list.firstVisibleItemIndex > first.first + 8)
        val seen = t.list.firstVisibleItemIndex
        assertEquals("the row is still in the hand", 1, tagged(SongEdit.TAG_HAND).size)
        drop(at)
        assertTrue("put far down: ${order()}", order().indexOf(2) > 12)
        assertTrue(t.list.firstVisibleItemIndex in seen..seen + 3)
        assertEquals((1..40).toList(), order().sorted())
    }

    /** A long list is not read through as it opens or as a song of it moves: only the songs on the screen are made ([TableSong.item]). */
    @Test fun aLongListMakesOnlyWhatIsSeen() {
        var made = 0
        val songs = (1..3000).map { n -> TableSong(lazy { made++; song(n).toItem() }, "$n", "k$n") }
        val t = TrackTable().apply { rowDp = SongEdit.ROW_DP; take(songs); all() }
        val to = t.step(t.along("k1"), -1, false, TableDoes(play = { _, _ -> }))
        assertNull(to)
        t.none(); t.press("k5", ctrl = true)
        assertEquals(listOf(4), t.pickedPlaces())
        assertEquals(5, t.step(t.picked, 1, false, TableDoes(play = { _, _ -> }, move = { _, _ -> })))
        assertEquals(0, made)
    }

    @Test fun theBarAndTalkBackMoveThemWithoutADrag() {
        open("se_step", 8)
        edit()
        tap(row(2)); tap(row(5))
        tap(one(SongEdit.TAG_DOWN))
        assertEquals("together, one on from the last of them", listOf(1, 3, 4, 6, 2, 5, 7, 8), order())
        tap(one(SongEdit.TAG_UP))
        assertEquals(listOf(1, 3, 4, 2, 5, 6, 7, 8), order())
        hold(one(SongEdit.TAG_UP))
        assertEquals("held: all the way", listOf(2, 5, 1, 3, 4, 6, 7, 8), order())
        tap(one(SongEdit.TAG_UP))
        assertEquals("no further", listOf(2, 5, 1, 3, 4, 6, 7, 8), order())
        hold(one(SongEdit.TAG_DOWN))
        assertEquals(listOf(1, 3, 4, 6, 7, 8, 2, 5), order())
        toTop()
        does(row(3), "아래로 이동")
        assertEquals("a song of its own", listOf(1, 4, 3, 6, 7, 8, 2, 5), order())
        does(row(4), "위로 이동")
        assertEquals(listOf(4, 1, 3, 6, 7, 8, 2, 5), order())
        assertFalse("the first has no way up", row(4).config[SemanticsActions.CustomActions].any { it.label == "위로 이동" })
        assertEquals(listOf(2, 5), picked())
    }

    @Test fun backEndsTheEditingBeforeThePage() {
        open("se_back", 5)
        edit()
        tap(row(2))
        act!!.onBackPressedDispatcher.onBackPressed(); settle()
        assertNull(m.songEdit)
        assertTrue("the page is still there", title(1) != null && tagged(SongEdit.TAG_BAR).isEmpty())
        edit()
        assertTrue("a new start", picked().isEmpty())
        tap(one(SongEdit.TAG_CLOSE))
        assertNull(m.songEdit)
        // (another page on top ends it)
        edit()
        m.open(Route.Detail(BrowseItem("album", "al1", "spotify:album:al1", "An album", "D"))); settle()
        assertNull(m.songEdit)
        m.back(); settle()
        assertNull(m.songEdit)
    }

    /** Another of the user's devices changes the list meanwhile: what is picked and taken out is the songs, not their places. */
    @Test fun whatIsPickedIsTheSongsThemselves() {
        open("se_sync", 6)
        edit()
        tap(row(3)); tap(row(4))
        pls.removeTrack(id, 0); settle()
        assertEquals(listOf(3, 4), picked())
        tap(one(SongEdit.TAG_OUT))
        pls.moveTracks(id, listOf(4), 0); settle()
        assertEquals(listOf(6, 2, 3, 4, 5), order())
        tap(said("플레이리스트에서 삭제"))
        assertEquals(listOf(6, 2, 5), order())
        // (emptied elsewhere: there is nothing to edit)
        pls.removeTracks(id, listOf(0, 1, 2)); settle()
        assertTrue(tagged(SongEdit.TAG_BAR).isEmpty())
    }

    /** The likes are Spotify's too: taken out of their list they are taken back there, and the question says so. */
    @Test fun likesTakenOutAreTakenBack() {
        open("se_likes", 4, likes = true)
        edit()
        val two = order().take(2)
        two.forEach { tap(row(it)) }
        tap(one(SongEdit.TAG_OUT))
        assertTrue("${texts()}", "좋아요가 취소돼요 · 좋아요 표시한 곡" in texts())
        assertTrue(told.isEmpty())
        tap(said("플레이리스트에서 삭제"))
        assertEquals(two.map { "liked spotify:track:s$it false" }.sorted(), told.sorted())
        assertEquals(2, order().size)
    }
}

package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.TAG_LINK_QUERY
import com.oneuibook.siren.next.lyrics.Genius
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsCand
import com.oneuibook.siren.next.lyrics.LyricsHttp
import com.oneuibook.siren.next.lyrics.LyricsLink
import com.oneuibook.siren.next.lyrics.LyricsPins
import com.oneuibook.siren.next.lyrics.LyricsQuery
import com.oneuibook.siren.next.lyrics.Namuwiki
import com.oneuibook.siren.next.lyrics.SyncProvider
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Collections
import java.util.concurrent.Executors

/**
 * The fields of "가사 직접 연결" (user 12-24 "검색창을 최대로 하고 버튼으로 만들어, 이게 저리 길 필요가 있나"): the words
 * "가사 제공처에서 찾기" beside the search field left it 60 % of the sheet and cut the song's title. Pictures in
 * build/outputs/ui-screens/linkfield_<name>.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LyricsLinkFieldTest : BehaviourRig() {
    override val likedIo = java.util.concurrent.Executor { }
    @Before fun fresh() = Frames.fresh()

    private val song = Track(TrackId("spotify:idea"), "イデアが溢れて眠れない", "Vaundy", "replica", 214_000, artUrl = "https://example.invalid/idea.png")
    private val words = "Vaundy イデアが溢れて眠れない"
    private val asked: MutableList<String> = Collections.synchronizedList(ArrayList())

    /** The sheet of [song] over the app; what its search asks for goes into [asked]. */
    private fun sheet(w0: Float = 391f, h0: Float = 960f) {
        boot(w0, h0)
        val http = LyricsHttp { _, _, _ -> null }
        val one = object : SyncProvider {
            override val id = "linked"
            override val name = "Linked"
            override fun lookup(q: LyricsQuery, wantKorean: Boolean): Lyrics? = null
            override fun candidates(keyword: String, q: LyricsQuery?): List<LyricsCand> { asked += keyword; return listOf(LyricsCand(id, "1", song.title, song.artist, 214_000, true)) }
            override fun load(c: LyricsCand, wantKorean: Boolean): Lyrics? = null
        }
        app.lyricsLink = LyricsLink(LyricsPins(File(app.cacheDir, "linkfield")), listOf(one), Namuwiki(http, null), Genius(http), http, Executors.newFixedThreadPool(2),
            auto = { null }, wantKo = { true })
        app.linking = song
        settle(1200)
    }

    private val d get() = act.resources.displayMetrics.density
    private fun box(n: SemanticsNode) = n.boundsInRoot.let { Rect(it.left / d, it.top / d, it.right / d, it.bottom / d) }
    private fun written(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Text)?.map { it.text }.orEmpty()
    private fun query() = nodes().last { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_LINK_QUERY }
    /** What can be tapped and is called [name], whether that is written on it or only said. */
    private fun button(name: String) = nodes().last { n -> n.config.getOrNull(SemanticsActions.OnClick) != null &&
        (name in written(n) || n.children.any { name in written(it) } || n.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(name) == true) }
    private fun tapOn(n: SemanticsNode) = box(n).center.let { tap(it.x, it.y) }
    private fun until(ok: () -> Boolean) { var n = 0; while (!ok() && n++ < 40) { Thread.sleep(25); settle(200) } }
    private fun picture(name: String) = File(File("build/outputs/ui-screens").apply { mkdirs() }, "linkfield_$name.png").outputStream().use { shot().compress(Bitmap.CompressFormat.PNG, 100, it) }

    /** The field from one margin of the sheet to the button, the button to the other, both as tall. */
    private fun wide(name: String, left: Float, right: Float) {
        val f = box(query())
        val b = box(button(act.getString(R.string.lyrics_hook_search)))
        assertEquals("$name: the field starts at the sheet's margin", left + 16f, f.left, 0.6f)
        assertEquals("$name: the button ends at the other", right - 16f, b.right, 0.6f)
        assertTrue("$name: a small button, not a line of words: ${b.width}dp", b.width <= 56.6f)
        assertEquals("$name: the field has all the rest", b.left - 8f, f.right, 0.6f)
        assertEquals("$name: one height", f.height, b.height, 0.6f)
        assertEquals("$name: one line", f.center.y, b.center.y, 0.6f)
        // (its words are said, not written: nothing on the sheet has them for a text)
        assertTrue(name, nodes().none { act.getString(R.string.lyrics_hook_search) in written(it) })
        // the song's words, end to end: the field's room for them is what its side, the ✕ and the margin by it leave
        // (232dp of them, which a phone 360dp wide has not beside any button)
        val line = ArrayList<TextLayoutResult>().also { query().config[SemanticsActions.GetTextLayoutResult].action!!.invoke(it) }.single()
        assertEquals(words, line.layoutInput.text.text)
        val long = (line.getLineRight(0) - line.getLineLeft(0)) / d
        val room = f.width - 14f - 40f - 6f
        if (right - left >= 391f) assertTrue("$name: the title is seen whole, ${long}dp in ${room}dp", long <= room)
    }

    /** On the phone's window, a narrower one and an unfolded one (all within the test's own, which holds the widest). */
    private fun looks(name: String) {
        sheet()
        wide(name, 0f, 391f)
        picture(name)
        for ((w1, h1) in listOf(360f to 780f, 932f to 860f)) {
            resize(w1, h1)
            val s = minOf(w1, 640f)
            wide("$name $w1", (w1 - s) / 2f, (w1 + s) / 2f)
        }
    }

    @Config(sdk = [35], qualifiers = "ko-w932dp-h960dp-notnight-400dpi") @Test fun korean() = looks("ko")
    @Config(sdk = [35], qualifiers = "ja-w932dp-h960dp-night-400dpi") @Test fun japanese() = looks("ja")
    @Config(sdk = [35], qualifiers = "en-w932dp-h960dp-night-400dpi") @Test fun english() = looks("en")

    private fun root(v: View): View? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-notnight-400dpi")
    @Test fun theButtonAndTheKeyboardsKeySearchTheSame() {
        sheet()
        val row = song.title + " — " + song.artist
        tapOn(button(act.getString(R.string.lyrics_hook_search)))
        until { textAt(row) != null }
        assertEquals(listOf(words), asked.toList())
        assertNotNull("what was found is listed", textAt(row))
        picture("ko_found")
        Frames.front(act.window.decorView); settle(200)
        query().config[SemanticsActions.RequestFocus].action!!.invoke(); settle(400)
        val how = EditorInfo()
        val keys = root(act.window.decorView)!!.onCreateInputConnection(how)!!
        assertEquals("the keyboard shows its search key", EditorInfo.IME_ACTION_SEARCH, how.imeOptions and EditorInfo.IME_MASK_ACTION)
        keys.performEditorAction(EditorInfo.IME_ACTION_SEARCH)
        until { asked.size > 1 }
        assertEquals("the key asks for the same", listOf(words, words), asked.toList())
    }

    /** The keyboard would stand over what is found: it goes down as a search starts. */
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-notnight-400dpi")
    @Test fun aSearchPutsTheKeyboardAway() {
        sheet()
        Frames.front(act.window.decorView); settle(200)
        val board = act.getSystemService(InputMethodManager::class.java)
        val imm = shadowOf(board)
        val ways = listOf<Pair<String, () -> Unit>>(
            "the button" to { tapOn(button(act.getString(R.string.lyrics_hook_search))) },
            "the keyboard's key" to { root(act.window.decorView)!!.onCreateInputConnection(EditorInfo())!!.performEditorAction(EditorInfo.IME_ACTION_SEARCH); settle(400) },
        )
        for ((i, way) in ways.withIndex()) {
            tap(box(query()).left + 60f, box(query()).center.y)
            assertEquals("${way.first}: typed in", true, query().config.getOrNull(SemanticsProperties.Focused))
            // (Robolectric's window never has the focus of its own that the field waits for to raise the keyboard)
            board.showSoftInput(act.window.decorView.findFocus(), 0); settle(200)
            assertTrue("${way.first}: up while it is typed in", imm.isSoftInputVisible)
            way.second()
            until { asked.size > i }
            assertEquals(way.first, i + 1, asked.size)
            assertFalse("${way.first}: down as it searches", imm.isSoftInputVisible)
        }
    }

    /** The other fields of the sheet have the same button, with their one short word on it. */
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-notnight-400dpi")
    @Test fun theOtherFieldsHaveTheSameButton() {
        sheet()
        for (r in listOf(R.string.lyrics_hook_link_paste, R.string.lyrics_hook_address, R.string.lyrics_hook_paste)) {
            val name = act.getString(r)
            tapOn(button(name))
            val b = box(button(act.getString(R.string.lyrics_hook_link)))
            assertEquals("$name: at the margin", 391f - 16f, b.right, 0.6f)
            assertEquals("$name: as tall as a field", 56f, b.height, 0.6f)
            assertTrue("$name: ${b.width}dp", b.width in 55.4f..72f)
            picture("ko_" + act.resources.getResourceEntryName(r).removePrefix("lyrics_hook_"))
        }
    }
}

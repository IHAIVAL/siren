package com.oneuibook.siren.next.browse

import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.ui.BehaviourRig
import com.oneuibook.siren.next.ui.Dock
import com.oneuibook.siren.next.ui.Frames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The bottom bar's search field (docs/SEARCH_FIELD_PLAN.md 4.1, 4.2) in the whole app, typed in as a keyboard does it:
 * through the field's input connection, 한글 and かな put together letter by letter. What is being put together is never
 * written over, so nothing breaks off or comes twice; ✕ takes the letters away and, on the empty field, leaves.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-night-xxhdpi")
class SearchFieldTest : BehaviourRig() {
    override val likedIo = java.util.concurrent.Executor { }
    @Before fun fresh() = Frames.fresh()

    private val s get() = app.browse.search
    private fun field() = nodes().lastOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == Dock.TAG_SEARCH_FIELD }
    private fun focused() = field()?.config?.getOrNull(SemanticsProperties.Focused) == true
    private fun texts() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
    private fun clear() {
        // (drawn once: where the bar stands is known from its drawing)
        act.window.decorView.draw(android.graphics.Canvas(android.graphics.Bitmap.createBitmap(8, 8, android.graphics.Bitmap.Config.ARGB_8888)))
        val p = Dock.drawn!!.pill; tap(p.r - 20f, p.cy)
    }

    private fun compose(v: View): View? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) compose(v.getChildAt(i))?.let { return it }
        return null
    }

    /** The keyboard's way into the field; asked for again after the field was written into, as the system does then. */
    private fun keyboard(): InputConnection = compose(act.window.decorView)!!.onCreateInputConnection(EditorInfo()).also { assertNotNull("no input connection", it) }

    /** Letters as they are put together: each step takes the place of the one before. */
    private fun InputConnection.puts(vararg steps: String) = steps.forEach { t ->
        setComposingText(t, 1); Frames.run(32)
    }

    private fun open() {
        boot(411f, 891f)
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }
        app.browse.select(Tab.SEARCH)
        Frames.front(act.window.decorView)
        settle(800)
        assertTrue("the field has the focus", focused())
    }

    @Test fun lettersPutTogetherStayWhole() {
        open()
        val k = keyboard()
        k.puts("ㅂ", "바", "반")
        assertEquals("반", s.text)
        assertNotNull("still being put together", s.field.composition)
        // (the search looked at what is there so far, and wrote nothing back)
        settle(800)
        assertEquals("반", s.text)
        assertNotNull("still, after the preview's searches", s.field.composition)
        k.puts("발")
        k.commitText("발", 1); k.puts("ㄹ", "라", "랃", "라드"); k.finishComposingText(); Frames.run(32)
        assertEquals("발라드", s.text)
        assertNull(s.field.composition)
        // a letter taken apart again, then かな turned into 漢字
        k.deleteSurroundingText(3, 0); Frames.run(32)
        assertEquals("", s.text)
        k.puts("お", "おd", "おど", "おどr", "おどり"); k.commitText("踊り", 1); Frames.run(32)
        assertEquals("踊り", s.text)

        // Enter while a letter is still open: searched as it stands, once, and the field keeps it
        k.puts("ㄱ", "고")
        val runs = s.run
        k.performEditorAction(EditorInfo.IME_ACTION_SEARCH); settle(400)
        assertEquals("踊り고", s.committed)
        assertEquals("踊り고", s.text)
        assertEquals(runs + 1, s.run)
        // (until 2027-01-02 it stayed, for which the system may bring the keyboard up again over the results)
        assertTrue("the field is left until the next touch", !focused())
    }

    @Test fun theClearButtonTakesTheLettersAndThenLeaves() {
        open()
        keyboard().puts("ㅂ", "바", "반")
        clear()
        assertEquals("the letters, the open one too, are gone", "", s.text)
        assertNull(s.field.composition)
        assertEquals(Tab.SEARCH, app.browse.tab)
        assertTrue("ready for the next letters", focused())
        // what comes next starts clean
        keyboard().puts("ㄴ", "나")
        assertEquals("나", s.text)
        // after a search sent too: gone, and the field is typed in again
        s.submit("Vaundy"); settle(400)
        clear()
        assertEquals("", s.text); assertNull(s.committed)
        assertEquals(Tab.SEARCH, app.browse.tab)
        clear()
        assertEquals("the empty field closes", Tab.HOME, app.browse.tab)
        assertNull(field())
    }

    @Test fun aPickGoesOnThroughTheClearButton() {
        open()
        app.browse.pickSongsFor(UnifiedPlaylists.Playlist("upl1", "Drive")); settle(600)
        val pick = app.browse.songPick!!
        pick.picked += UnifiedPlaylists.Entry(id = "t9", uri = "spotify:track:t9", title = "One", artist = "A")
        keyboard().puts("ㄱ")
        clear()
        assertEquals("", s.text)
        assertTrue("the same pick with its song", app.browse.songPick === pick && pick.count == 1)
    }

    /** A term picked from outside while a letter is open takes the field's place whole. */
    @Test fun aTermPickedTakesThePlaceOfWhatIsTyped() {
        open()
        val k = keyboard()
        k.puts("ㅂ", "바")
        s.submit("Vaundy"); settle(400)
        assertEquals("Vaundy", s.text); assertEquals("Vaundy", s.committed)
        assertNull(s.field.composition)
        assertEquals("the caret at its end", 6, s.field.selection.end)
        // the same term again: nothing is written, the caret stays where the person put it
        s.field.edit { selection = androidx.compose.ui.text.TextRange(2) }
        s.submit("Vaundy"); settle(200)
        assertEquals(2, s.field.selection.end)
        // one more letter: the term is not the one sent any more
        keyboard().commitText("x", 1); Frames.run(48)
        assertEquals("Vaxundy", s.text); assertNull(s.committed)
    }

    @Test fun theLabelSaysWhereItLooks() {
        open()
        for ((scope, label) in listOf(SearchScope.ALL to R.string.search_in_all, SearchScope.LOCAL to R.string.search_in_local,
            SearchScope.SPOTIFY to R.string.search_in_spotify, SearchScope.YTM to R.string.search_in_ytm)) {
            s.pick(scope); settle(300)
            assertTrue("$scope: ${texts()}", act.getString(label) in texts())
        }
    }

    /** R10: neither the focus, the letters nor the ✕ composes the bar again. */
    @Test fun theBarIsNotComposedForTheField() {
        open(); settle(1500)
        // (a cover that comes late composes the bar too: once nothing has for a while)
        var bars = Composed.bars
        var still = 0
        while (still < 20) { settle(50); Thread.sleep(20); if (Composed.bars == bars) still++ else { bars = Composed.bars; still = 0 } }
        val k = keyboard()
        k.puts("ㅂ", "바", "반"); Frames.run(300)
        k.commitText("반", 1); Frames.run(300)
        s.type(""); Frames.run(300)
        assertEquals(0, Composed.bars - bars)
    }

    /** Folded, unfolded and turned while a letter is open: the letters, the open one and the focus stay, and it goes on from there. */
    @Test fun lettersPutTogetherStayWhenTheWindowChanges() {
        open()
        keyboard().puts("ㅂ", "바", "반")
        for ((w1, h1) in listOf(891f to 411f, 411f to 891f, 750f to 872f, 872f to 750f, 411f to 891f)) {
            resize(w1, h1)
            assertEquals("$w1 x $h1", "반", s.text)
            assertNotNull("still being put together in $w1 x $h1", s.field.composition)
            assertTrue("still written in, $w1 x $h1", focused())
        }
        val k = keyboard()
        k.puts("발"); k.commitText("발", 1); k.puts("ㄹ", "라"); k.finishComposingText(); Frames.run(32)
        assertEquals("발라", s.text)
    }
}

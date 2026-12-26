package com.oneuibook.siren.next.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerEventType
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BrowseMode
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.TAG_PREVIEW_CARD
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.browse.UnifiedRow
import com.oneuibook.siren.next.desktop.app.report
import com.oneuibook.siren.next.desktop.screens.preview.SongWheel
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.preview.PreviewFeed
import com.oneuibook.siren.next.preview.TAG_PREVIEW
import com.oneuibook.siren.next.preview.TAG_PREVIEW_NEXT
import com.oneuibook.siren.next.preview.TAG_PREVIEW_PICTURE
import java.awt.EventQueue
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 미리듣기 in the PC's window (docs/PREVIEW_FEED_PLAN.md 2.2 to 2.4), with the user's own files in the core's engine beside the real player. */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class PreviewTest : PcWindowRig() {
    private val mixed = CopyOnWriteArrayList<FakeOutput>()
    override fun output() = SongOut { rate, ahead, place -> FakeOutput(place ?: "스피커", rate, ahead).also { mixed += it } }

    private val feed: PreviewFeed get() = app.browse.preview!!
    private val shown: String get() = feed.current!!.key
    private val sounds: Boolean get() = app.store.value.playback.playing
    private fun ui(f: () -> Unit) = EventQueue.invokeAndWait(f)
    private fun until(what: String, ok: () -> Boolean) {
        val end = System.nanoTime() + 15_000_000_000
        while (!ok()) { if (System.nanoTime() > end) throw AssertionError("never: $what; ${feed.load} at ${feed.at} of ${feed.songs.size}, playing ${feed.playing}, held ${feed.held}, player $sounds; ${app.previews.line()}"); pass(0.1f) }
    }

    /** The third of an album plays, and 미리듣기 is opened from the left menu. */
    private fun opened() {
        songs()
        // (a song of these tests is shorter than what is heard of one)
        ui { app.browse.pickMode(BrowseMode.LOCAL); feed.goesOn(false); app.play.playLocal(app.library.songs.take(5), 2) }
        until("the player's song") { sounds && app.store.value.playback.positionMs > 200 }
        pass(0.3f)
        press(words = app.getString(R.string.preview_title))
        until("a preview") { feed.playing }
    }

    private fun queue() = listOfNotNull(app.store.value.track?.id) + app.store.value.upNext.map { it.id }

    @Test fun `opened from the left menu it sounds in the player's stead, and the player goes on where it was`() {
        songs()
        ui { app.browse.pickMode(BrowseMode.LOCAL); feed.goesOn(false); app.play.playLocal(app.library.songs.take(5), 2) }
        until("the player's song") { sounds && app.store.value.playback.positionMs > 200 }
        val was = queue()
        press(words = app.getString(R.string.preview_title))
        until("a preview") { feed.playing }
        shot("preview", 0.6f)
        assertEquals(Tab.PREVIEW, app.browse.tab)
        find(TAG_PREVIEW); find(TAG_PREVIEW_NEXT)
        assertFalse("the player's song waits", sounds)
        assertEquals("nothing of the queue moved", was, queue())
        val stood = app.store.value.playback.positionMs
        until("it is heard") { mixed.any { o -> !o.closed && o.sounded.takeLast(400).any { abs(it) > 0.01f } } }
        assertEquals(stood, app.store.value.playback.positionMs)
        press(words = app.getString(R.string.tab_home))
        until("the player's song goes on") { sounds }
        assertFalse(feed.playing)
        assertEquals(was, queue())
        assertTrue("$stood ms, then ${app.store.value.playback.positionMs}", app.store.value.playback.positionMs in stood - 600..stood + 3000)
        assertTrue(app.report(), "own file" in app.previews.line() && "previews: " in app.report())
    }

    @Test fun `the arrows and the wheel bring the songs, Space holds the one shown and Enter plays it`() {
        opened()
        val was = queue()
        val first = shown
        assertTrue(key(Key.DirectionDown))
        assertEquals(1, feed.at)
        until("the next one") { feed.playing }
        pass(0.6f)
        assertTrue(key(Key.DirectionUp))
        assertEquals(first, shown)
        pass(0.6f)
        // (two notches at once are one push, and a push the other way is another)
        val at = find(TAG_PREVIEW_PICTURE).center
        mouse(PointerEventType.Move, at.x, at.y)
        mouse(PointerEventType.Scroll, at.x, at.y, wheel = 1f); mouse(PointerEventType.Scroll, at.x, at.y, wheel = 1f)
        assertEquals(1, feed.at)
        pass(1f)
        assertEquals("the page stands where the feed is", 1, feed.at)
        until("the next one") { feed.playing }
        assertTrue(key(Key.Spacebar))
        assertTrue(feed.held && !feed.playing && !sounds)
        assertTrue(key(Key.Spacebar))
        until("it goes on") { feed.playing && !sounds }
        val whole = Entry.fromItem(feed.current!!.item)!!.toTrack()!!.id
        assertTrue(key(Key.Enter))
        until("the whole song") { app.store.value.track?.id == whole && sounds }
        assertFalse(feed.playing)
        assertEquals("what was to come after it is still there", was.drop(1), app.store.value.upNext.map { t -> t.id }.takeLast(was.size - 1))
        // (elsewhere the keys are the player's)
        ui { app.browse.select(Tab.HOME) }
        pass(0.5f)
        assertTrue(key(Key.Spacebar))
        until("the player stands") { !sounds }
    }

    @Test fun `the player over the whole window and a window put away silence it, and the player's own play button wins`() {
        opened()
        ui { app.shell.whole(true) }
        until("it is quiet under the player") { !feed.playing }
        assertFalse(sounds)
        ui { app.shell.whole(false) }
        until("it goes on") { feed.playing }
        ui { app.visible = false }
        assertFalse(feed.playing)
        ui { app.visible = true }
        until("it goes on") { feed.playing }
        // (▶ in the bar below, or on the keyboard: after the player settled)
        pass(1.6f)
        Thread.sleep(1500)
        ui { app.toggle() }
        until("the player's song") { sounds && !feed.playing }
        assertTrue(feed.held)
        assertTrue("the next one silences it again", key(Key.DirectionDown))
        until("a preview") { feed.playing && !sounds }
    }

    @Test fun `it is as loud as the player, also while it sounds, and stands when the output is gone`() {
        opened()
        ui { app.loud.set(0f, true) }
        until("nothing is heard of it") { mixed.last { !it.closed }.sounded.let { s -> s.size > 9600 && s.takeLast(4800).all { abs(it) < 0.001f } } }
        assertTrue(feed.playing)
        ui { app.loud.set(1f, true) }
        until("it is heard") { mixed.last { !it.closed }.sounded.takeLast(4800).any { abs(it) > 0.01f } }
        ui { app.voices.onNoOutput() }
        assertTrue(feed.held && !feed.playing)
        ui { app.browse.select(Tab.HOME) }
        pass(1f)
        assertFalse("the player's song does not go on by itself", sounds)
    }

    @Test fun `home has no card of it here, nor do its settings offer one`() {
        songs()
        ui { app.browse.pickMode(BrowseMode.UNIFIED) }
        shot("preview_home", 1f)
        assertTrue(findAll(TAG_PREVIEW_CARD).isEmpty())
        ui { app.browse.open(Route.Settings("look_home")) }
        pass(0.8f)
        // (the one in the left menu)
        assertEquals(1, findAll(words = app.getString(R.string.preview_title)).size)
        assertTrue("the phone's place for it stays", UnifiedRow.PREVIEW in app.browse.unifiedHome.order())
    }

    @Test fun `a narrow page has one column and no way back of its own`() {
        opened()
        ui { scene.close(); scene = window(860, 640) }
        until("a preview") { feed.playing }
        shot("preview_narrow", 1f)
        assertTrue(findAll(TAG_PREVIEW_PICTURE).isNotEmpty())
        val page = find(TAG_PREVIEW)
        assertEquals(0, findAll(words = app.getString(R.string.a11y_back)).count { page.contains(it.center) })
    }

    @Test fun `a notch is a song, a touchpad's parts add up to one, and its run-out is not another`() {
        var now = 1000L
        val steps = ArrayList<Int>()
        val w = SongWheel({ now }) { steps += it }
        w.turn(1f); assertEquals(listOf(1), steps)
        now += 100; w.turn(1f); assertEquals("on its way", 1, steps.size)
        now += 400; w.turn(-1f); assertEquals(listOf(1, -1), steps)
        steps.clear(); now += 1000
        repeat(5) { w.turn(0.25f); now += 16 }
        assertEquals(listOf(1), steps)
        repeat(60) { w.turn(0.1f); now += 16 }
        assertEquals("the run-out", listOf(1), steps)
        now += 400
        repeat(4) { w.turn(-0.3f); now += 16 }
        assertEquals(listOf(1, -1), steps)
        steps.clear(); now += 1000
        w.turn(0.5f); now += 400; w.turn(0.5f)
        assertNotEquals("two small ones far apart are no push", 1, steps.size)
    }
}

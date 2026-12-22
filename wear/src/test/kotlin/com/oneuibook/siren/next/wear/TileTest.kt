package com.oneuibook.siren.next.wear

import android.os.Looper
import android.os.SystemClock
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.DeviceParametersBuilders
import androidx.wear.protolayout.LayoutElementBuilders as L
import androidx.wear.protolayout.ModifiersBuilders
import com.oneuibook.siren.next.watch.WatchAsk
import com.oneuibook.siren.next.watch.WatchNow
import com.oneuibook.siren.next.watch.WatchPicture
import com.oneuibook.siren.next.watch.WatchWire
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.TimeUnit

/** The tile: one short look at the phone and no more, and never an old song shown as playing. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TileTest {
    private class Made : Phone {
        val asked = ArrayList<WatchAsk>()
        var on: ((String, ByteArray) -> Unit)? = null
        var lost: Phone.Lost? = null
        override fun listen(on: (String, ByteArray) -> Unit) { this.on = on }
        override fun unlisten() { on = null }
        override fun send(ask: WatchAsk, failed: (Phone.Lost) -> Unit) { asked += ask; lost?.let(failed) }
    }
    private val phone = Made()
    private var appOpen = false
    private var seen: Glance.Seen? = null
    private val song = WatchNow("a", "A", "x", playing = true, positionMs = 10_000, durationMs = 60_000)

    private fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS)
    private fun look(before: WatchNow? = null, have: String = "", press: String? = null) {
        phone.asked.clear(); seen = null
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch { seen = Glance(phone, SystemClock::elapsedRealtime) { appOpen }.look(450, before, have, press) }
    }
    private fun tell(n: WatchNow) = phone.on!!(WatchWire.NOW, n.bytes())
    private fun art(k: String) = phone.on!!(WatchWire.ART, WatchPicture(k, byteArrayOf(1)).bytes())

    @Test fun aLookAsksOnceAndSaysGoodbye() {
        look()
        val o = phone.asked.single()
        assertEquals(listOf(WatchAsk.OPEN, 1L, 450), listOf(o.what, o.arg, o.px))
        art("a"); assertNull(seen); tell(song); pass(0)
        assertEquals("a", seen!!.now!!.key); assertEquals("a", seen!!.picture!!.key); assertTrue(seen!!.settled)
        assertEquals(listOf(WatchAsk.OPEN, WatchAsk.CLOSE), phone.asked.map { it.what }); assertNull(phone.on)
        pass(10 * 60_000); assertEquals(2, phone.asked.size)
        // the picture it already has is not waited for; a missing one only for a moment
        look(have = "a"); tell(song); pass(0); assertEquals("a", seen!!.now!!.key)
        look(have = "z"); tell(song); pass(100); assertNull(seen); pass(Glance.PICTURE_MS); assertNull(seen!!.picture)
        // the open app keeps its line
        appOpen = true; look(have = "a"); tell(song); pass(0); assertEquals(listOf(WatchAsk.OPEN), phone.asked.map { it.what })
    }

    @Test fun aTappedButtonIsWaitedForUntilItShows() {
        look(song, "a", WatchAsk.TOGGLE); assertEquals(listOf(WatchAsk.OPEN, WatchAsk.TOGGLE), phone.asked.map { it.what })
        tell(song); pass(300); assertNull(seen); tell(song.copy(playing = false)); pass(0); assertFalse(seen!!.now!!.playing); assertTrue(seen!!.settled)
        look(song, "a", WatchAsk.NEXT); tell(song); pass(300); assertNull(seen)
        art("b"); tell(song.copy(key = "b")); pass(0); assertEquals("b", seen!!.now!!.key); assertEquals("b", seen!!.picture!!.key)
        look(song, "a", WatchAsk.NEXT); tell(song); pass(Glance.PRESS_MS + 1); assertFalse(seen!!.settled); assertEquals("a", seen!!.now!!.key)
    }

    @Test fun itSaysWhyThereIsNothing() {
        look(song); pass(Glance.ANSWER_MS + 1); assertNull(seen!!.now); assertEquals(WatchModel.Link.NO_ANSWER, seen!!.why)
        phone.lost = Phone.Lost.NO_PHONE; look(song); pass(0); assertNull(seen!!.now); assertEquals(WatchModel.Link.NO_PHONE, seen!!.why)
    }

    private val dev = DeviceParametersBuilders.DeviceParameters.Builder().setScreenWidthDp(216).setScreenHeightDp(216).setScreenDensity(2f).setFontScale(1f).build()
    private fun tileLook() = TileLook(RuntimeEnvironment.getApplication(), dev)
    private fun draw(n: WatchNow?, why: WatchModel.Link = WatchModel.Link.OK) = SirenTile.draw(tileLook(), Glance.Seen(n, null, why, true), true, 1_000_000).tileTimeline!!.timelineEntries

    private fun all(x: Any?): List<Any> = when (x) {
        is L.Box -> listOf(x) + x.contents.flatMap(::all)
        is L.Column -> listOf(x) + x.contents.flatMap(::all)
        is L.Row -> listOf(x) + x.contents.flatMap(::all)
        null -> emptyList()
        else -> listOf(x)
    }
    private fun texts(e: androidx.wear.protolayout.TimelineBuilders.TimelineEntry) = all(e.layout!!.root).filterIsInstance<L.Text>().map { it.text!!.value }
    private fun taps(e: androidx.wear.protolayout.TimelineBuilders.TimelineEntry): List<ModifiersBuilders.Clickable> = all(e.layout!!.root).filterIsInstance<L.Box>().mapNotNull { it.modifiers?.clickable }

    @Test fun aSongIsShownOnlyAsLongAsItCanBePlaying() {
        RuntimeEnvironment.setQualifiers("+ko-rKR-w216dp-h216dp-round-xhdpi")
        val (now, old) = draw(song)
        assertEquals(1_000_000 + 50_000L, now.validity!!.endMillis); assertNull(old.validity)
        assertEquals(listOf("A", "x"), texts(now)); assertEquals(listOf("눌러서 지금 곡 보기"), texts(old))
        val t = taps(now)
        assertTrue(t[0].onClick is ActionBuilders.LaunchAction)
        assertEquals(listOf(WatchAsk.PREVIOUS, WatchAsk.TOGGLE, WatchAsk.NEXT).map { "$it:1000000" }, t.drop(1).map { it.id }); assertTrue(t.drop(1).all { it.onClick is ActionBuilders.LoadAction })
        assertEquals("again", taps(old).single().id)
        assertEquals(SirenTile.PAUSED_MS, draw(song.copy(playing = false))[0].validity!!.endMillis - 1_000_000)
        assertEquals(listOf("폰에서 Siren을 열어 주세요"), texts(draw(null, WatchModel.Link.NO_ANSWER).single()))
        assertEquals(listOf("재생 중인 곡이 없습니다"), texts(draw(WatchNow()).single()))
    }

    @Test fun everyPictureTheTileNamesIsGiven() {
        val r = tileLook().resources("v", null, 0xFF305080.toInt())
        val given = r.idToImageMapping.keys
        for (n in listOf(song, song.copy(playing = false))) for (e in draw(n)) for (i in all(e.layout!!.root).filterIsInstance<L.Image>()) assertTrue("${i.resourceId!!.value}", i.resourceId!!.value in given)
        // (what the system carries over in one go is under 1 MB)
        val size = r.idToImageMapping.values.sumOf { it.inlineResource!!.data.size }
        assertTrue("$size", size < 300_000)
    }

    @Test fun whatWasSeenIsKeptForTheNextLook() {
        val m = TileMemo(RuntimeEnvironment.getApplication())
        m.write(song, WatchPicture("a", byteArrayOf(5))); m.tapped("next:1"); m.write(null, null)
        val k = TileMemo(RuntimeEnvironment.getApplication()).read()
        assertEquals(song, k.now); assertEquals("a", k.picture!!.key); assertEquals("next:1", k.tap)
    }
}

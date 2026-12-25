package com.oneuibook.siren.next.browse

import android.content.ComponentName
import android.os.Looper
import com.oneuibook.siren.next.PlayActions
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.output.FakeWired
import com.oneuibook.siren.next.playback.PlaybackService
import com.oneuibook.siren.next.ui.Frames
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmKind
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Audit 12-25 BROWSE1-1: an album's "다음에 재생", from the menu's own row down to the core: its songs play in their order. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlayNextOrderTest {
    private val app = RuntimeEnvironment.getApplication() as SirenApp
    private val menu get() = app.browse.menu
    private val actions = object : PlayActions(app) {
        override fun openPlayer() {}
        override fun login() {}
    }
    private fun id(n: String) = n.padEnd(11, '_')
    private fun item(n: String) = Ytm.item(YtmItem(YtmKind.SONG, id(n), n, "", "A", durationMs = 200_000))
    private fun next() = app.store.value.upNext.map { it.title }

    @Before fun plays() {
        FakeWired.ownSessions()
        shadowOf(app).declareComponentUnbindable(ComponentName(app, PlaybackService::class.java))
        app.play.playLocal(listOf("1", "2", "3").map { LocalSong.ofYtm(id(it), it, "A", "", 200_000, "") }, 0, null, "Mix")
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(listOf("2", "3"), next().take(2))
    }

    /** What the last step left for the main thread is done: the next test's page would wait for it for good ([Frames.fresh]). */
    @After fun rest() { shadowOf(Looper.getMainLooper()).idle(); Frames.fresh() }

    @Test fun anAlbumPutNextPlaysInItsOrder() {
        menu.enqueueAll(actions, listOf("a", "b", "c").map(::item), true)
        assertEquals(listOf("a", "b", "c", "2", "3"), next().take(5))
        menu.enqueueAll(actions, listOf("d", "e").map(::item), false)
        assertEquals(listOf("a", "b", "c", "d", "e", "2", "3"), next().take(7))
    }

    /** One song after the other, each put next, is the very next: the last one pressed plays first, as before. */
    @Test fun oneSongAtATimeIsAsItWas() {
        for (n in listOf("a", "b", "c")) menu.enqueue(actions, item(n), true)
        assertEquals(listOf("c", "b", "a", "2", "3"), next().take(5))
    }
}

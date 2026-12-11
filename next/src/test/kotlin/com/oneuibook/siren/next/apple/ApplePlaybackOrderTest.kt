package com.oneuibook.siren.next.apple

import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.PlayerStore
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 2.5.2 B-2: requests to the Apple Music page in order (a late answer can't overwrite a newer one), started / signed in /
 * playable told apart, and the page's renderer or sign-in going away while it plays.
 */
@RunWith(RobolectricTestRunner::class)
class ApplePlaybackOrderTest {

    /** A page whose answers come when the test says (the real page answers whenever MusicKit does). */
    private class SlowPage : ApplePage {
        override var authorized = true
        override var kitUp = true
        val waiting = ArrayList<() -> Unit>()
        val sent = ArrayList<Pair<String, Any?>>()
        val open = ArrayList<Pair<String, (JSONObject?, String?) -> Unit>>()
        override fun whenReady(r: () -> Unit) { if (kitUp) r() else waiting.add(r) }
        override fun command(name: String, arg: Any?, cb: ((JSONObject?, String?) -> Unit)?) {
            sent.add(name to arg)
            if (cb != null) open.add(name to cb)
        }
        fun answer(name: String, err: String? = null) {
            val i = open.indexOfFirst { it.first == name }
            open.removeAt(i).second(null, err)
        }
        fun queues() = sent.filter { it.first == "queue" }.map { (it.second as JSONObject).getJSONArray("songs").getString(0) }
    }

    private class Rig {
        val store = PlayerStore()
        val page = SlowPage()
        var now = 1000L
        val p = ApplePlayback(store, page, { now }) { _, _ -> }
        val failed = ArrayList<Pair<Boolean, String>>()
        init { p.onFailed = { signed, code -> failed.add(signed to code) } }
    }

    private fun t(id: String, dur: Long = 200_000) = Track(TrackId.of(Source.APPLE, "songs:$id"), "Song $id", "Artist", "Album", dur, "https://x/$id.jpg")
    private val ctx = PlayContext(ContextKind.NONE)
    private fun report(id: String, playing: Boolean = true, pos: Long = 0) =
        JSONObject("""{"playing":$playing,"pos":$pos,"item":{"id":"$id","type":"songs","name":"Song $id","dur":200000}}""")

    @Test fun aLateRefusalOfAnOlderQueueDoesNotStopTheNewerSong() {
        val r = Rig()
        r.p.play(listOf(t("1")), 0, null, ctx)
        r.p.play(listOf(t("2")), 0, null, ctx)
        // the first queue's refusal comes after the second was asked for
        r.page.answer("queue", "timeout")
        assertTrue(r.store.value.playback.playing)
        assertEquals("apple:songs:2", r.store.value.track!!.id.value)
        assertTrue(r.failed.isEmpty())
        // the newer one's refusal still counts
        r.page.answer("queue", "nokit")
        assertFalse(r.store.value.playback.playing)
        assertEquals(listOf(true to "queue/nokit"), r.failed)
    }

    @Test fun whileTheQueueIsHandedOverTheSongBeforesReportsAreNotWritten() {
        val r = Rig()
        r.p.play(listOf(t("1"), t("2")), 0, null, ctx)
        r.page.answer("queue")
        r.p.onState(report("1", pos = 50_000))
        r.p.play(listOf(t("5")), 0, null, ctx)
        r.now = 2000
        // still the old song, from before the page took the new queue
        r.p.onState(report("1", pos = 51_000))
        assertEquals("apple:songs:5", r.store.value.track!!.id.value)
        assertEquals(0L, r.store.value.playback.positionMs)
        assertEquals(ApplePlayback.Phase.QUEUEING, r.p.phase(true))
        // the page names the new song: written (a jump past the drift allowance), and the handing over is done
        r.p.onState(report("5", pos = 30_000))
        assertEquals(30_000L, r.store.value.playback.positionMs)
        assertEquals(ApplePlayback.Phase.PLAYABLE, r.p.phase(true))
    }

    @Test fun anErrorOfTheSongBeforeIsOnlyNotedWhileTheNewOneIsHandedOver() {
        val r = Rig()
        r.p.play(listOf(t("1")), 0, null, ctx)
        r.p.onError("CONTENT_UNAVAILABLE")
        assertTrue(r.store.value.playback.playing)
        assertTrue(r.failed.isEmpty())
        assertEquals("play/CONTENT_UNAVAILABLE", r.p.problemLine())
        r.page.answer("queue")
        r.p.onError("CONTENT_UNAVAILABLE")
        assertFalse(r.store.value.playback.playing)
        assertEquals(1, r.failed.size)
    }

    @Test fun twoPlaysWhileThePageStartsSendOnlyTheLatest() {
        val r = Rig()
        r.page.kitUp = false
        r.p.play(listOf(t("1")), 0, null, ctx)
        r.p.play(listOf(t("2")), 0, null, ctx)
        r.page.kitUp = true
        r.page.waiting.forEach { it() }
        assertEquals(listOf("2"), r.page.queues())
    }

    @Test fun anotherSourceStartingWhileThePageStartsSendsNothing() {
        val r = Rig()
        r.page.kitUp = false
        r.p.play(listOf(t("1")), 0, null, ctx)
        r.p.yieldToOther()
        r.page.waiting.forEach { it() }
        assertTrue(r.page.queues().isEmpty())
    }

    @Test fun aQueueAnsweredAfterAnotherSourceStartedIsPaused() {
        val r = Rig()
        r.p.play(listOf(t("1")), 0, null, ctx)
        r.p.yieldToOther()
        r.page.sent.clear()
        // MusicKit starts a queue it was handed whatever happened since: it is stopped again
        r.page.answer("queue")
        // (yieldToOther already sent a pause; the answer's own pause is the guard for the page that started anyway)
        assertEquals(listOf<Pair<String, Any?>>("pause" to null), r.page.sent)
    }

    @Test fun thePageSoundingWhileAnotherSourcePlaysIsToldToStopAtMostEveryFewSeconds() {
        val r = Rig()
        r.p.play(listOf(t("1")), 0, null, ctx)
        r.page.answer("queue")
        r.p.yieldToOther()
        r.page.sent.clear()
        r.p.onState(report("1"))
        r.now += 1000
        r.p.onState(report("1"))
        assertEquals(1, r.page.sent.count { it.first == "pause" })
        r.now += ApplePlayback.HUSH_MS
        r.p.onState(report("1"))
        assertEquals(2, r.page.sent.count { it.first == "pause" })
        // a paused page is left alone
        r.now += ApplePlayback.HUSH_MS
        r.p.onState(report("1", playing = false))
        assertEquals(2, r.page.sent.count { it.first == "pause" })
    }

    @Test fun whenThePageGoesAwayThePlayerShowsPausedAndPlayHandsTheQueueBackFromWhereItWas() {
        val r = Rig()
        r.p.play(listOf(t("1"), t("2")), 1, null, ctx)
        r.page.answer("queue")
        r.p.onState(report("2", pos = 40_000))
        r.now += 5000
        r.p.onPageGone()
        val st = r.store.value
        assertFalse(st.playback.playing)
        assertEquals(45_000L, st.playback.positionMs)
        assertEquals(listOf(true to "page/gone"), r.failed)
        assertEquals(ApplePlayback.Phase.NO_PAGE, r.p.phase(true))
        // reports from a page coming back do not move the player until ▶
        r.p.onState(report("1", playing = false))
        assertEquals("apple:songs:2", r.store.value.track!!.id.value)
        r.page.sent.clear()
        r.p.toggle()
        val q = r.page.sent.single { it.first == "queue" }.second as JSONObject
        assertEquals(1, q.getInt("startWith"))
        assertTrue(r.store.value.playback.playing)
        r.page.answer("queue")
        assertEquals("seek" to 45_000L, r.page.sent.last())
    }

    @Test fun thePageGoingAwayWhileAnotherSourcePlaysChangesNothing() {
        val r = Rig()
        r.p.play(listOf(t("1")), 0, null, ctx)
        r.page.answer("queue")
        r.p.yieldToOther()
        val before = r.store.value
        r.p.onPageGone()
        assertEquals(before, r.store.value)
        assertTrue(r.failed.isEmpty())
    }

    @Test fun losingTheSignInWhilePlayingShowsPausedAndAsksToSignIn() {
        val r = Rig()
        r.p.play(listOf(t("1")), 0, null, ctx)
        r.page.answer("queue")
        r.page.authorized = false
        r.p.onAuthLost()
        assertFalse(r.store.value.playback.playing)
        assertEquals(listOf(false to "auth/lost"), r.failed)
        assertEquals(ApplePlayback.Phase.SIGNED_OUT, r.p.phase(true))
    }

    @Test fun playBeforeMusicKitAnswersWaitsForIt() {
        val r = Rig()
        r.p.play(listOf(t("1")), 0, null, ctx)
        r.page.answer("queue")
        r.p.toggle()   // pause
        r.page.kitUp = false
        r.page.sent.clear()
        r.p.toggle()   // ▶ before the (restarted) page's MusicKit is up
        assertTrue(r.page.sent.isEmpty())
        r.page.kitUp = true
        r.page.waiting.forEach { it() }
        assertEquals(listOf<Pair<String, Any?>>("play" to null), r.page.sent)
    }

    @Test fun onlyTheLatestPlaysRefusalPutsThePlayerBackToPaused() {
        val r = Rig()
        r.p.play(listOf(t("1")), 0, null, ctx)
        r.page.answer("queue")
        r.p.toggle(); r.p.toggle()          // pause, ▶ (1)
        r.p.toggle(); r.p.toggle()          // pause, ▶ (2)
        r.page.answer("play", "noweb")      // ▶ (1) refused late
        assertTrue(r.store.value.playback.playing)
        r.page.answer("play", "noweb")      // ▶ (2) refused
        assertFalse(r.store.value.playback.playing)
        assertEquals(listOf(true to "play/noweb"), r.failed)
    }

    @Test fun phases() {
        fun ph(started: Boolean, kit: Boolean, auth: Boolean, owner: Boolean, pending: Boolean, requeue: Boolean) =
            ApplePlayback.phaseOf(started, kit, auth, owner, pending, requeue)
        assertEquals(ApplePlayback.Phase.NO_PAGE, ph(false, true, true, true, false, false))
        assertEquals(ApplePlayback.Phase.NO_PAGE, ph(true, true, true, true, false, true))
        assertEquals(ApplePlayback.Phase.LOADING, ph(true, false, false, false, false, false))
        assertEquals(ApplePlayback.Phase.SIGNED_OUT, ph(true, true, false, true, false, false))
        assertEquals(ApplePlayback.Phase.READY, ph(true, true, true, false, false, false))
        assertEquals(ApplePlayback.Phase.QUEUEING, ph(true, true, true, true, true, false))
        assertEquals(ApplePlayback.Phase.PLAYABLE, ph(true, true, true, true, false, false))
    }

    @Test fun theRendererComesBackByItselfOnlyAFewTimes() {
        assertTrue(AppleMusic.restartAllowed(0))
        assertTrue(AppleMusic.restartAllowed(AppleMusic.RESTARTS_MAX - 1))
        assertFalse(AppleMusic.restartAllowed(AppleMusic.RESTARTS_MAX))
    }
}

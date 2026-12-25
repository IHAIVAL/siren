package com.oneuibook.siren.next.watch.install

import android.content.Context
import android.os.Looper
import com.oneuibook.siren.next.watch.WatchOffer
import com.oneuibook.siren.next.watch.WatchSeen
import com.oneuibook.siren.next.watch.WatchTold
import com.oneuibook.siren.next.watch.WatchTold.How
import com.oneuibook.siren.next.watch.install.WatchUpdate.Notice
import com.oneuibook.siren.next.watch.install.WatchUpdate.Stage
import com.oneuibook.siren.next.watch.install.WatchUpdate.Why
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.util.concurrent.TimeUnit

/** 폰을 올리면 워치 앱도 (user 12-25 00:27 KST "ㅇㅇ"): when the watch's Siren goes along, what is sent, and what is said when it does not. */
@RunWith(RobolectricTestRunner::class)
class WatchUpdateTest {
    private val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("watch", Context.MODE_PRIVATE)
    private val sent = ArrayList<Pair<String, WatchOffer?>>()
    private var arrives = CompletableDeferred(true)
    private var given = false
    private var watches: List<WatchSeen> = listOf(WatchSeen("Watch7", 199, true, "n1"))
    private var inside = true
    private var byHand = false
    private var apk: Pair<WatchApk?, WatchApk.Wrong?> = WatchApk(byteArrayOf(1, 2, 3, 4), "io.github.ihaival.siren.next", 200) to null

    private val way = object : WatchUpdate.Way {
        override suspend fun send(node: String, path: String, apk: ByteArray): Boolean {
            sent += node to WatchOffer.of(path)
            try { return arrives.await() } catch (e: kotlinx.coroutines.CancellationException) { given = true; throw e }
        }
    }
    /** This app started (again). */
    private fun started(mine: Long = 200) = WatchUpdate(way, { inside }, { apk }, { watches }, { byHand }, mine, prefs, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate), Dispatchers.Main)
    private fun pass(ms: Long = 50) = shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS)
    private fun WatchUpdate.says(how: How, build: Long = 199, word: String = "", node: String = "n1") { told(node, WatchTold(how, word), build); pass() }

    @Test fun afterThePhonesUpdateTheWatchGoesAlong() {
        arrives = CompletableDeferred()
        val u = started(); u.follow(); pass(1_000)
        assertEquals("the app's own start goes first", 0, sent.size)
        pass(5_000)
        assertEquals(listOf("n1" to WatchOffer(200, 4, "9f64a747e1b97f131fabb6b447296c9b6f0201e79fb3c5356e6c77e89b6a806a")), sent)
        assertEquals(Stage.Sending, u.stage.value); assertTrue(u.busy)
        arrives.complete(true); pass()
        assertEquals("sent is not installed", Stage.Installing, u.stage.value); assertTrue(u.busy)
        u.says(How.HERE); assertEquals(Stage.Installing, u.stage.value)
        u.says(How.IN); assertEquals("the older one's word does not end it", Stage.Installing, u.stage.value)
        watches = listOf(WatchSeen("Watch7", 200, true, "n1"))
        u.says(How.IN, 200)
        assertEquals(Stage.Done, u.stage.value); assertFalse(u.busy); assertNull(u.notice.value)
        assertEquals("Done", u.last)
        // and nothing more, at this start or a later one, until the phone's next update
        u.follow(); started().follow(); pass(60_000); assertEquals(1, sent.size)
        apk = WatchApk(byteArrayOf(1), "p", 201) to null
        started(201).follow(); pass(6_000); assertEquals(listOf(200L, 201L), sent.map { it.second!!.build })
    }

    @Test fun nothingIsSentWhereNothingIsToBe() {
        inside = false; started().follow(); pass(6_000)
        inside = true; byHand = true; started().follow(); pass(6_000)
        byHand = false; watches = emptyList(); started().follow(); pass(6_000)
        watches = listOf(WatchSeen("Watch7", null)); started().follow(); pass(6_000)
        assertEquals(0, sent.size)
        // (it was away, or not known yet: the next start finds it)
        watches = listOf(WatchSeen("Watch7", 199, true, "n1")); started().follow(); pass(6_000)
        assertEquals(1, sent.size)
        prefs.edit().clear().apply(); sent.clear()
        watches = listOf(WatchSeen("Watch7", 201, true, "n1")); started().follow(); pass(6_000)
        assertEquals("never an older one over a newer", 0, sent.size)
    }

    @Test fun aWatchAppFromBeforeThisIsToldOfOnce() {
        watches = listOf(WatchSeen("Watch7", 196))
        val u = started(); u.follow(); pass(6_000)
        assertEquals(Notice.BY_HAND, u.notice.value); assertEquals(0, sent.size)
        u.noticed()
        val again = started(); again.follow(); pass(6_000)
        assertNull("once for a build of the phone's", again.notice.value)
    }

    @Test fun whereTheWatchAsks() {
        val u = started(); u.follow(); pass(6_000)
        u.says(How.LATER); assertEquals(Stage.Later, u.stage.value)
        assertFalse("it goes on without this app", u.busy)
        pass(3600_000); assertEquals(Stage.Later, u.stage.value)
        u.says(How.HERE); u.says(How.TAP)
        assertEquals(Stage.Tap, u.stage.value); assertEquals(Notice.TAP, u.notice.value)
        u.noticed(); u.says(How.DECLINED)
        assertEquals(Stage.Failed(Why.DECLINED), u.stage.value)
        assertNull("the user's own no needs no window", u.notice.value)
        started().follow(); pass(6_000); assertEquals("nor another try", 1, sent.size)
    }

    @Test fun sentAndNoWord() {
        val u = started(); u.follow(); pass(6_000)
        assertEquals(Stage.Installing, u.stage.value)
        pass(60_000); assertEquals(Stage.Quiet, u.stage.value); assertFalse(u.busy)
        u.says(How.IN, 200); assertEquals(Stage.Done, u.stage.value)
    }

    @Test fun cutOnTheWayItIsTriedAgainAtTheNextStarts() {
        arrives = CompletableDeferred(false)
        repeat(2) {
            val u = started(); u.follow(); pass(6_000)
            assertEquals("its reason may still come", Stage.Sending, u.stage.value)
            pass(9_000); assertEquals(Stage.Failed(Why.CUT), u.stage.value); assertNull(u.notice.value)
        }
        val u = started(); u.follow(); pass(15_000)
        assertEquals(Notice.FAILED, u.notice.value)
        started().follow(); pass(15_000); assertEquals(3, sent.size)
    }

    @Test fun thisAppGoneEachTimeBeforeTheWatchHadIt() {
        arrives = CompletableDeferred()
        repeat(4) { started().follow(); pass(6_000) }
        assertEquals("no more than this", 3, sent.size)
        // (while Siren is open on the watch it has it all, and is only reminded)
        prefs.edit().clear().apply(); sent.clear(); arrives = CompletableDeferred(false)
        repeat(5) { val u = started(); u.follow(); pass(6_000); u.says(How.LATER); assertNull(u.notice.value) }
        assertEquals(5, sent.size)
    }

    @Test fun theWatchWantsItNot() {
        arrives = CompletableDeferred(false)
        val u = started(); u.follow(); pass(6_000)
        u.says(How.BARRED)
        assertEquals(Stage.Failed(Why.BY_HAND), u.stage.value); assertEquals(Notice.BY_HAND, u.notice.value)
        prefs.edit().clear().apply()
        // (it was put there meanwhile: the word that it runs there ends it as well)
        val v = started(); v.follow(); pass(6_000)
        watches = listOf(WatchSeen("Watch7", 200, true, "n1")); v.says(How.IN, 200)
        assertEquals(Stage.Done, v.stage.value)
    }

    @Test fun aRefusalSaysTheSystemsWordAndNoMore() {
        val u = started(); u.follow(); pass(6_000)
        u.says(How.REFUSED, word = "INSTALL_FAILED_INVALID_APK: /data/app/x said no")
        assertEquals(Stage.Failed(Why.REFUSED, "INSTALL_FAILED_INVALID_APK"), u.stage.value); assertEquals(Notice.FAILED, u.notice.value)
    }

    @Test fun anAppThatIsNotRightIsNotSent() {
        apk = null to WatchApk.Wrong.CHANGED
        val u = started(); u.start(); pass()
        assertEquals(Stage.Failed(Why.BAD_APK, "CHANGED"), u.stage.value); assertEquals(0, sent.size)
    }

    @Test fun byTheUsersOwnTap() {
        prefs.edit().putLong(WatchUpdate.SETTLED, 200).apply()
        arrives = CompletableDeferred()
        val u = started(); u.start(); pass()
        assertEquals("at once, settled or not", 1, sent.size)
        u.says(How.HERE, node = "another"); assertEquals("another watch's word is not this one's", Stage.Sending, u.stage.value)
        pass(10 * 60_000L); assertTrue("given up", given)
        pass(8_000); assertEquals(Stage.Failed(Why.CUT), u.stage.value); assertNull(u.notice.value)
        u.seen(); assertEquals(Stage.Idle, u.stage.value)
        // whoever looks at the page while it goes sees it going
        arrives = CompletableDeferred(true); u.start(); pass(); u.seen(); assertEquals(Stage.Installing, u.stage.value)
        u.says(How.TAP); assertEquals(Stage.Tap, u.stage.value); assertNull("the page says it", u.notice.value)
    }
}

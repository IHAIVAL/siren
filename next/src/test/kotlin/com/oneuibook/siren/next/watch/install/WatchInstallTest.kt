package com.oneuibook.siren.next.watch.install

import android.os.Looper
import android.os.SystemClock
import com.oneuibook.siren.next.core.ffi.WatchApp
import com.oneuibook.siren.next.core.ffi.WatchKey
import com.oneuibook.siren.next.core.ffi.WatchListener
import com.oneuibook.siren.next.core.ffi.WatchPut
import com.oneuibook.siren.next.core.ffi.WatchStep
import com.oneuibook.siren.next.core.ffi.WatchTrouble
import com.oneuibook.siren.next.watch.WatchSaid
import com.oneuibook.siren.next.watch.install.WatchInstall.Note
import com.oneuibook.siren.next.watch.install.WatchInstall.Stage
import com.oneuibook.siren.next.watch.install.WatchInstall.Why
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.net.InetAddress
import java.util.concurrent.TimeUnit

/** 폰에서 워치 앱 설치: the order of it, what the page is told at each step, and what it says when something goes wrong. */
@RunWith(RobolectricTestRunner::class)
class WatchInstallTest {
    private val pairAt = Place.of("192.168.0.12:37000")!!
    private val connectAt = Place.of("192.168.0.12:41000")!!

    private inner class Places : WatchPlaces {
        override val pairing = MutableStateFlow<Place?>(null)
        override val ready = MutableStateFlow<Map<String, Place>>(emptyMap())
        var on = false
        override fun start() { on = true }
        override fun stop() { on = false; pairing.value = null; ready.value = emptyMap() }
    }
    /** The core's side: what it was asked, and what comes of it. */
    private inner class Adb : WatchAdb {
        val asked = ArrayList<String>()
        var pairs: () -> String = { NAME }
        var puts: () -> WatchPut = { WatchPut(null, true, true) }
        var app: WatchApp? = null
        override fun pair(at: Place, code: String): String { asked += "pair ${at.port} $code"; return pairs() }
        override fun put(at: Place, app: WatchApp, heard: WatchListener): WatchPut {
            asked += "put ${at.port}" + (if (app.anew) " anew" else "") + (if (app.switchOff) "" else " left on")
            this.app = app
            val done = puts()
            for (s in listOf(WatchStep.Connected, WatchStep.Sent(2u), WatchStep.Sent(4u), WatchStep.Installing, WatchStep.Opening, WatchStep.SwitchingOff)) { assertTrue(heard.goesOn()); heard.step(s) }
            return done
        }
    }
    private val places = Places()
    private val adb = Adb()
    private val said = MutableStateFlow<WatchSaid?>(null)
    private var friend: String? = null
    private var apk: Pair<WatchApk?, WatchApk.Wrong?> = WatchApk(byteArrayOf(1, 2, 3, 4), "io.github.ihaival.siren.next", 190) to null
    private val main = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val install = WatchInstall(places, adb, { true }, { apk }, { null }, said, main, Dispatchers.Main, SystemClock::elapsedRealtime, { friend }, { friend = it })
    private val seen = ArrayList<Stage>()

    init { main.launch { install.stage.collect { seen += it } } }
    private fun pass(ms: Long = 50) = shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS)
    private val now get() = install.stage.value

    /** To where the digits are asked for. */
    private fun shown() { install.start(); pass(); places.pairing.value = pairAt; pass() }
    /** The watch, its pairing done, says where it takes connections. */
    private fun listed() { places.ready.value = mapOf("adb-OTHER-phone1" to Place.of("192.168.0.9:5")!!, NAME to connectAt); pass() }

    @Test fun theFirstInstall() {
        install.start(); pass()
        assertEquals(Stage.Looking(), now); assertTrue(places.on)
        places.pairing.value = pairAt; pass()
        assertTrue(now is Stage.Code)
        assertFalse(install.code("12345")); assertTrue(install.code("123 456")); pass()
        assertEquals("its own name's address is waited for", Stage.Connecting(), now)
        places.ready.value = mapOf("adb-OTHER-phone1" to Place.of("192.168.0.9:5")!!); pass()
        assertEquals(Stage.Connecting(), now)
        listed()
        assertEquals(listOf("pair 37000 123456", "put 41000"), adb.asked)
        assertEquals(listOf(Stage.Sending(0), Stage.Sending(50), Stage.Sending(100), Stage.Installing, Stage.Opening, Stage.SwitchingOff, Stage.Sent()), seen.dropWhile { it !is Stage.Sending })
        assertEquals(190L, adb.app!!.build); assertEquals(4, adb.app!!.apk.size)
        assertEquals("the watch is known from now on", NAME, friend)
        assertFalse("seen going off", install.leftOn.value)
        // adb's word is not enough: the watch's Siren has to say it, and that it is this build
        pass(30_000); assertEquals(Stage.Sent(quiet = true), now)
        said.value = WatchSaid(189, SystemClock.elapsedRealtime()); pass(); assertEquals(Stage.Sent(quiet = true), now)
        said.value = WatchSaid(190, SystemClock.elapsedRealtime()); pass(); assertEquals(Stage.Installed, now)
        assertFalse("nothing is looked for any more", places.on)
    }

    @Test fun whatTheOldOneSaidBeforeIsNoAnswer() {
        pass(10_000)
        said.value = WatchSaid(190, SystemClock.elapsedRealtime()); pass(1000)
        shown(); install.code("123456"); pass(); listed()
        assertEquals(Stage.Sent(), now)
    }

    @Test fun aWatchThatKnowsThisPhoneAsksNoDigits() {
        friend = NAME
        install.start(); pass(); listed()
        assertEquals(listOf("put 41000"), adb.asked); assertEquals(Stage.Sent(), now)
    }

    @Test fun aWatchThatForgotThisPhoneIsPairedWithAgain() {
        friend = NAME
        adb.puts = { throw WatchTrouble.UnknownPhone() }
        install.start(); pass(); listed()
        assertEquals(Stage.Looking(Note.FORGOTTEN), now); assertNull(friend)
        adb.puts = { WatchPut(183, true, true) }
        places.pairing.value = pairAt; pass(); install.code("222222"); pass()
        assertEquals(listOf("put 41000", "pair 37000 222222", "put 41000"), adb.asked); assertEquals(Stage.Sent(), now)
    }

    /** The watch's pairing answers a moment before the rest of it knows the key. */
    @Test fun aWatchJustPairedWithIsGivenAMoment() {
        var times = 0
        adb.puts = { if (times++ < 3) throw WatchTrouble.UnknownPhone() else WatchPut(null, true, true) }
        shown(); install.code("123456"); pass(); listed(); pass(5000)
        assertEquals(4, adb.asked.count { it == "put 41000" }); assertEquals(Stage.Sent(), now); assertEquals(NAME, friend)
    }

    @Test fun wrongDigitsAreAskedForAgain() {
        adb.pairs = { throw WatchTrouble.WrongCode() }
        shown(); val first = now as Stage.Code
        install.code("000000"); pass()
        val again = now as Stage.Code
        assertEquals(Note.WRONG_CODE, again.note); assertTrue("an empty place to type", again.turn != first.turn)
        // the watch closed its pairing screen meanwhile, and shows another
        places.pairing.value = null; pass(); assertEquals(Stage.Looking(Note.CLOSED), now)
        adb.pairs = { NAME }
        places.pairing.value = Place.of("192.168.0.12:37001")!!; pass()
        install.code("123456"); pass()
        assertEquals("pair 37001 123456", adb.asked.last())
    }

    @Test fun digitsTypedBeforeTheyAreAskedForAreNotKept() {
        install.start(); pass(); install.code("111111"); places.pairing.value = pairAt; pass()
        assertTrue(now is Stage.Code); assertTrue(adb.asked.isEmpty())
    }

    @Test fun nothingFoundTheAddressesAreTyped() {
        install.start(); pass(19_000); assertEquals(Stage.Looking(), now)
        pass(2000); assertEquals(Stage.Looking(long = true), now)
        assertFalse(install.address("192.168.0.300:1")); assertFalse(install.address("192.168.0.3")); assertTrue(install.address(" 192.168.0.12:37000 ")); pass()
        install.code("123456"); pass()
        assertEquals(Stage.Connecting(), now); pass(16_000); assertEquals(Stage.Connecting(long = true), now)
        install.address("192.168.0.12:41000"); pass()
        assertEquals(listOf("pair 37000 123456", "put 41000"), adb.asked)
    }

    @Test fun nothingIsSentThatIsNotOurs() {
        for ((wrong, why) in listOf(WatchApk.Wrong.NOT_INSIDE to Why.NOT_INSIDE, WatchApk.Wrong.CHANGED to Why.BAD_APK, WatchApk.Wrong.KEY to Why.BAD_APK, WatchApk.Wrong.OLD_PHONE to Why.OLD_PHONE)) {
            apk = null to wrong
            install.start(); pass()
            assertEquals(Stage.Failed(why, wrong.name), now); assertFalse(places.on)
        }
        assertTrue(adb.asked.isEmpty())
    }

    @Test fun whatTheWatchSaysNoTo() {
        friend = NAME
        for ((t, s) in listOf(
            WatchTrouble.Newer(200) to Stage.Failed(Why.NEWER),
            WatchTrouble.OtherKey() to Stage.Failed(Why.OTHER_KEY),
            WatchTrouble.Refused("INSTALL_FAILED_INSUFFICIENT_STORAGE") to Stage.Failed(Why.FULL, "INSTALL_FAILED_INSUFFICIENT_STORAGE"),
            WatchTrouble.Refused("INSTALL_FAILED_VERIFICATION_FAILURE: call 010-0000 now") to Stage.Failed(Why.REFUSED, "INSTALL_FAILED_VERIFICATION_FAILURE"),
            WatchTrouble.Refused("whatever it likes to say") to Stage.Failed(Why.REFUSED),
            WatchTrouble.Cut("sending") to Stage.Failed(Why.CUT),
            WatchTrouble.NoKey() to Stage.Failed(Why.NO_KEY),
        )) {
            adb.puts = { throw t }
            install.start(); pass(); listed()
            assertEquals(s, now); assertTrue("the user is told to switch it off", install.leftOn.value); assertEquals(NAME, friend)
        }
        // (only the user's own tap takes the watch's Siren away)
        assertTrue(adb.asked.none { "anew" in it })
        adb.puts = { WatchPut(200, true, false) }
        install.switchOff.value = false
        install.start(anew = true); pass(); listed()
        assertEquals("put 41000 anew left on", adb.asked.last()); assertTrue(install.leftOn.value)
    }

    @Test fun whatIsNoWatchIsForgotten() {
        friend = NAME
        adb.puts = { throw WatchTrouble.NotAWatch() }
        install.start(); pass(); listed()
        assertEquals(Stage.Failed(Why.NOT_A_WATCH), now); assertNull(friend)
    }

    @Test fun leavingThePageEndsIt() {
        shown(); install.stop(); pass()
        assertEquals(Stage.Idle, now); assertFalse(places.on)
        install.code("123456"); places.pairing.value = pairAt; pass(60_000)
        assertEquals(Stage.Idle, now); assertTrue(adb.asked.isEmpty())
        // (and in the middle of the core's call: it hears that nobody wants it any more, and nothing of it is shown)
        friend = NAME
        var heard: WatchListener? = null
        val slow = object : WatchAdb {
            override fun pair(at: Place, code: String) = NAME
            override fun put(at: Place, app: WatchApp, heard2: WatchListener): WatchPut { heard = heard2; heard2.step(WatchStep.Connected); return WatchPut(null, true, true) }
        }
        val i = WatchInstall(places, slow, { true }, { apk }, { null }, said, main, Dispatchers.Main, SystemClock::elapsedRealtime, { friend }, { friend = it })
        i.start(); pass(); listed(); assertEquals(Stage.Sent(), i.stage.value)
        i.stop(); assertFalse(heard!!.goesOn()); heard!!.step(WatchStep.Installing); pass(); assertEquals(Stage.Idle, i.stage.value)
    }

    /** The core itself, called as the app calls it: only a home's addresses, and nobody there is nobody there. */
    @Test fun theCoreIsAsked() {
        val key = object : WatchKey {
            override fun certificate() = byteArrayOf(1)
            override fun line() = "x Siren".toByteArray()
            override fun sign(message: ByteArray): ByteArray? = null
        }
        val app = WatchApp("io.github.ihaival.siren.next", 1, byteArrayOf(1), false, true)
        val heard = object : WatchListener { override fun goesOn() = true; override fun step(now: WatchStep) {} }
        assertThrows(WatchTrouble.Outside::class.java) { CoreAdb(key).pair(Place(InetAddress.getByName("8.8.8.8"), 37000), "123456") }
        assertThrows(WatchTrouble.Outside::class.java) { CoreAdb(key).put(Place(InetAddress.getByName("8.8.8.8"), 37000), app, heard) }
        assertThrows(WatchTrouble.Unreached::class.java) { CoreAdb(key).put(Place(InetAddress.getByName("127.0.0.1"), 1), app, heard) }
    }

    private companion object { const val NAME = "adb-R5MADEUP-x7Qw2e" }
}

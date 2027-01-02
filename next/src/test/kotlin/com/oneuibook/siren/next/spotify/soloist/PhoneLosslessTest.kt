package com.oneuibook.siren.next.spotify.soloist

import android.content.Context
import android.os.Looper
import com.oneuibook.siren.next.local.Focus
import com.oneuibook.siren.next.local.LocalPlayback
import com.oneuibook.siren.next.output.WiredLossless
import com.oneuibook.siren.next.settings.SettingsBackup
import com.oneuibook.siren.next.spotify.Device
import com.oneuibook.siren.next.spotify.SdkState
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist.Step
import com.oneuibook.siren.next.state.Quality
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import kotlin.concurrent.thread

/** What the phone has around Soloist (PhoneLossless.kt): its switch, the audio focus and the Wi-Fi, when it rests, what the core is told. */
@RunWith(RobolectricTestRunner::class)
class PhoneLosslessTest {
    private val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("lossless_test", Context.MODE_PRIVATE)
    private val phone = FakePhone()
    private val web = FakeWeb(phone.connectName)
    private val window = Window()
    private val minute = 60_000L
    private var clock = 0L
    /** What waits for long (ten minutes, the looks at the clock) goes by [clock], the rest by the window. */
    private val waits = mutableListOf<Pair<Long, () -> Unit>>()
    private val later: (Long, () -> Unit) -> Unit = { ms, f -> if (ms >= minute) synchronized(waits) { waits += clock + ms to f } else window.later(ms, f) }
    private fun goes(ms: Long) { clock += ms; while (true) { val w = synchronized(waits) { waits.filter { it.first <= clock }.minByOrNull { it.first }?.also { waits -= it } } ?: break; w.second() } }

    private var changed: (Int) -> Unit = {}
    private val asked = mutableListOf<String>()
    private var granted = true
    private val wifi = mutableListOf<Boolean>()
    private val lossless = PhoneLossless(prefs, phone, web, { listOf(Device("web", phone.connectName, "Computer"), Device("sol_1", phone.connectName, "Speaker")) }, { true }, later, { clock },
        { c -> changed = c; object : Focus { override fun request(): Boolean { asked += "request"; return granted }; override fun abandon() { asked += "abandon" } } }, wifi::add,
        SoloistTimes(login = 60, again = listOf(20, 30), looks = listOf(10, 10), looksLater = 30, answer = 200))

    private val hand = mutableListOf<String>()
    private var here = true
    private var playing = false
    private var othersPlay = false
    private val came = mutableListOf<String>()
    private val told = mutableListOf<String>()
    private val goesOn = mutableListOf<Boolean>()
    init {
        lossless.tells(object : PhoneLossless.App {
            override val here get() = this@PhoneLosslessTest.here
            override val playing get() = this@PhoneLosslessTest.playing
            override val othersPlay get() = this@PhoneLosslessTest.othersPlay
            override fun pause() { hand += "pause" }
            override fun play() { hand += "play" }
            override fun came(song: String, lossless: Boolean) { came += "$song $lossless" }
        }, object : OneSpotifyDevice.Listener {
            override fun onReady(deviceId: String) { told += "ready $deviceId" }
            override fun onMoved(from: String, id: String, going: Boolean) { told += "moved $from $id"; goesOn += going }
            override fun onState(state: SdkState) { playing = !state.paused; told += "${state.trackId} ${if (state.paused) "stands" else "plays"}" }
            override fun onNoState() { playing = false; told += "nothing" }
        })
    }

    @After fun end() { lossless.one.close(); WiredLossless.spotify(false); WiredLossless.evened(false); prefs.edit().clear().commit() }

    private fun last(s: String) = window.wait("\"$s\" as the last of $told") { told.lastOrNull() == s }
    private fun open(on: Boolean = true) {
        phone.hasProgram = true; phone.hasKey = true; phone.hasAccount = true
        prefs.edit().putBoolean(PhoneLossless.PREF, on).commit()
        lossless.screen(true)
        lossless.begin()
    }
    private fun ready(): FakePlayer { open(); last("ready sol_1"); return phone.player!! }

    @Test fun `with the switch off everything is the web player's, as it ever was`() {
        open(on = false)
        web.arrives("web1"); web.plays("a")
        assertEquals(listOf("ready web1", "a plays"), told)
        val d = lossless.device
        d.wake(); d.seek(5); d.next(); d.togglePlay(true, 300); d.togglePlay(false, 0)
        assertEquals("the web player gets each command and nothing else", listOf("seek 5", "next", "pause", "play"), web.did)
        assertEquals("the page has the focus and the Wi-Fi from its browser", listOf(emptyList<String>(), emptyList<Boolean>()), listOf(asked, wifi))
        assertEquals(listOf(Quality.SPOTIFY_WEB, Quality.SPOTIFY_WEB, "web1", phone.connectName), listOf(lossless.quality.value, lossless.one.quality, d.deviceId, d.connectName))
        lossless.screen(false); goes(60 * minute); lossless.sleep(); lossless.screen(true)
        window.pass(50)
        // (as today: a page that is made anew has no id until it is there)
        web.deviceId = null
        assertNull(d.deviceId)
        val off = thread { d.restart() }
        off.join(2000)
        assertEquals("on the thread that asked", listOf("restart"), web.did.drop(4))
        assertNull("nothing of Soloist's ran", phone.player)
        assertEquals("and nothing of it was looked for but what lies there", listOf("begin"), phone.did)
        assertFalse(lossless.busy)
    }

    @Test fun `the switch is kept on this phone, in no backup, and taking all away puts it off`() {
        phone.hasProgram = true; phone.hasKey = true; phone.hasAccount = true
        lossless.screen(true)
        lossless.begin()
        lossless.use(true)
        assertTrue(prefs.getBoolean(PhoneLossless.PREF, false) && WiredLossless.state.value.spotify)
        web.arrives("web1")
        window.wait("the change") { "moved web1 sol_1" in told }
        assertEquals("sol_1", prefs.getString(PhoneLossless.PREF_ID, ""))
        for (k in listOf(PhoneLossless.PREF, PhoneLossless.PREF_ID, PhoneLossless.PREF_EVEN)) assertFalse(k, SettingsBackup.allowed(k, "x"))
        lossless.erase()
        window.wait("its end") { "erase" in phone.did && lossless.soloist.job == null }
        assertFalse(prefs.getBoolean(PhoneLossless.PREF, true) || WiredLossless.state.value.spotify || lossless.soloist.on)
        assertEquals("", prefs.getString(PhoneLossless.PREF_ID, ""))
    }

    @Test fun `the evening out of loudness is off at first, kept, and begins the player anew with its song`() {
        val first = ready()
        first.plays("a"); last("a plays")
        assertTrue("as it comes" in lossless.report() && !WiredLossless.state.value.evened)
        lossless.even(true)
        // (a song asked for in the meantime waits for it: the web player would not be evened out, nor lossless)
        lossless.device.wake()
        last("moved sol_1 sol_1")
        assertEquals(listOf(false, true), phone.evened)
        assertEquals("the web player is not called back", listOf("rest"), web.did)
        assertTrue(phone.player !== first && first.exit != null && lossless.one.hifi)
        assertTrue(prefs.getBoolean(PhoneLossless.PREF_EVEN, false) && WiredLossless.state.value.evened && "evened by Spotify" in lossless.report())

        // (left alone, the song that played goes on)
        phone.player!!.plays("a"); last("a plays")
        goesOn.clear()
        lossless.even(false)
        last("moved sol_1 sol_1")
        assertEquals(listOf(true), goesOn)
        // (and one that stands stays so)
        phone.player!!.plays("a", status = "paused"); last("a stands")
        goesOn.clear(); told.clear()
        lossless.even(true)
        last("moved sol_1 sol_1")
        assertEquals(listOf(false), goesOn)
    }

    @Test fun `what was chosen for the loudness holds from the app's start, and while it rests`() {
        prefs.edit().putBoolean(PhoneLossless.PREF_EVEN, true).commit()
        ready()
        assertEquals(listOf(true), phone.evened)
        lossless.screen(false); goes(10 * minute)
        assertTrue(lossless.soloist.resting)
        lossless.even(false)
        window.pass(50)
        assertTrue("nobody needs it: it is not started for this", lossless.soloist.resting && phone.evened.size == 1)
        lossless.screen(true)
        window.wait("the next") { phone.evened == listOf(true, false) }
    }

    @Test fun `it holds the focus and the Wi-Fi while it plays, and only then`() {
        val p = ready()
        assertEquals(emptyList<String>(), asked)
        p.plays("a"); last("a plays")
        assertEquals(listOf(listOf("request"), listOf(true)), listOf(asked, wifi))
        p.plays("b"); last("b plays")
        assertEquals("once for all its songs", listOf("request"), asked)
        p.plays("b", status = "paused"); last("b stands")
        assertEquals("the focus stays, as for the user's own songs", listOf(listOf("request"), listOf(true, false)), listOf(asked, wifi))
        p.plays("b"); last("b plays")
        p.says("""{"type":"device_changed","is_active":false}"""); last("nothing")
        assertEquals("another device has it", listOf("request", "request", "abandon"), asked)
        assertEquals(listOf(true, false, true, false), wifi)
    }

    @Test fun `what else sounds is answered as by the user's own songs`() {
        val p = ready()
        p.plays("a"); last("a plays")
        changed(LocalPlayback.LOSS_TRANSIENT)
        assertEquals(listOf("pause"), hand)
        p.plays("a", status = "paused"); last("a stands")
        changed(LocalPlayback.GAIN)
        assertEquals("a call that is over", listOf("pause", "play"), hand)
        changed(LocalPlayback.GAIN)
        assertEquals("once", 2, hand.size)

        p.plays("a"); last("a plays")
        changed(LocalPlayback.LOSS)
        p.plays("a", status = "paused"); last("a stands")
        changed(LocalPlayback.GAIN)
        assertEquals("for good: another app's music", listOf("pause", "play", "pause"), hand)

        p.plays("a"); last("a plays")
        prefs.edit().putBoolean(LocalPlayback.PREF_RESUME, false).commit()
        changed(LocalPlayback.LOSS_TRANSIENT)
        p.plays("a", status = "paused"); last("a stands")
        changed(LocalPlayback.GAIN)
        assertEquals("the user's setting", listOf("pause", "play", "pause", "pause"), hand)

        granted = false
        p.plays("a"); last("a plays")
        assertEquals("a call that gives the sound to nobody", 5, hand.size)
        changed(-3)
        assertEquals("a short word over it: Android turns it down", 5, hand.size)
    }

    /** User 01-02 on two devices that play for themselves: the phone began while the tablet was in a call. */
    @Test fun `the end of a call does not take the playback back from another Siren`() {
        val p = ready()
        p.plays("a"); last("a plays")
        changed(LocalPlayback.LOSS_TRANSIENT)
        p.plays("a", status = "paused"); last("a stands")
        othersPlay = true
        changed(LocalPlayback.GAIN)
        othersPlay = false
        changed(LocalPlayback.GAIN)
        assertEquals(listOf("pause"), hand)
    }

    @Test fun `a pause the user made himself is not undone when another's sound ends`() {
        val p = ready()
        p.plays("a"); last("a plays")
        p.plays("a", status = "paused"); last("a stands")
        changed(LocalPlayback.LOSS_TRANSIENT); changed(LocalPlayback.GAIN)
        assertEquals(emptyList<String>(), hand)
    }

    @Test fun `what the song comes in may be told after it began`() {
        val p = ready()
        assertNull(lossless.quality.value)
        p.plays("a", tier = ""); last("a plays")
        assertNull(lossless.quality.value)
        assertEquals("nothing is made of what is not known", emptyList<String>(), came)
        val n = told.size
        p.plays("a")
        window.wait("it") { told.size > n }
        assertEquals("FLAC", lossless.quality.value!!.codec)
        assertEquals(listOf("a true"), came)
        p.plays("b", tier = "high"); last("b plays")
        assertEquals("Vorbis" to 160, lossless.quality.value!!.let { it.codec to it.kbps })
        assertEquals(listOf("a true", "b false"), came)
    }

    @Test fun `it rests when nobody needs it, and the core's own threads bring it back`() {
        val first = ready()
        lossless.screen(false)
        goes(10 * minute)
        assertTrue(lossless.soloist.resting)
        assertFalse("nothing holds Siren awake for it", lossless.busy)
        window.wait("its end") { first.exit != null }
        assertEquals("the web player is not called back for a rest", listOf("rest"), web.did)
        assertEquals("the core still knows this phone", "sol_1", lossless.device.deviceId)
        assertTrue("on, at rest" in lossless.report())

        // (a press on the headphones: the core asks on a thread of its own)
        val core = thread { lossless.device.wake(); lossless.device.restart() }
        Thread.sleep(50)
        window.wait("the answer") { !core.isAlive }
        last("moved sol_1 sol_1")
        assertTrue(phone.player !== first && lossless.one.hifi)
        assertEquals("one start for both", listOf("rest") to 2, web.did to phone.did.count { it == "play" })

        lossless.sleep()
        assertTrue("Siren sleeps in a moment", lossless.soloist.resting)
        window.wait("its end") { phone.player!!.exit != null }
    }

    @Test fun `the core's restart waits for the window, and the web player has the song when Soloist does not come`() {
        val p = ready()
        p.plays("a"); last("a plays")
        phone.ends = 1
        p.over.complete(1)
        window.wait("its end") { !lossless.soloist.ready }
        val t = thread { lossless.device.restart() }
        window.wait("its answer") { !t.isAlive }
        assertTrue("connect" in web.did)
        assertFalse(lossless.one.hifi)
        web.arrives("web2")
        last("moved sol_1 web2")
    }

    @Test fun `a pause with no fade is told at once, and a fade is left to the rules`() {
        val p = ready()
        p.plays("a"); last("a plays")
        lossless.device.togglePlay(true, 0)
        window.wait("the command") { p.commands().lastOrNull() == "pause" }
        p.plays("a", status = "paused"); last("a stands")
        lossless.device.togglePlay(false, 0)
        window.wait("the command") { p.commands().lastOrNull() == "resume" || p.commands().lastOrNull() == "play" }
    }

    @Test fun `the report has steps and numbers, and nothing of what is private`() {
        val p = ready()
        p.plays("secret"); last("secret plays")
        val r = lossless.report()
        assertTrue(r, "on, step READY, in use soloist" in r && "FLAC 24 bit" in r && "listed: " in r)
        for (never in listOf("secret", "Song", "sol_1", "spotify:", phone.connectName, "Fold6")) assertFalse("$never in $r", never in r)
    }
}

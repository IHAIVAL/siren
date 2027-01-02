package com.oneuibook.siren.next.output

import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.os.Looper
import com.oneuibook.siren.next.local.LocalVoice
import com.oneuibook.siren.next.local.SongOut
import com.oneuibook.siren.next.output.SignalFacts.Offer
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

/** Android's side of 유선 무손실 made up: a USB device [usb] with [offers], what was asked of it in [log]. */
internal class FakeWired(@Volatile var usb: Int? = 7, @Volatile var offers: List<Offer> = RHODIUM, val log: MutableList<String> = CopyOnWriteArrayList()) : WiredLossless.Phone {
    /** It takes what it is asked for. */
    @Volatile var takes = true
    @Volatile var held: Offer? = null
    /** What it says to an output it does not offer ([ExactTest]). */
    @Volatile var forced: (Offer) -> Boolean = { true }
    private var told: (Int) -> Unit = {}
    var moved: () -> Unit = {}

    override fun usb() = usb
    override fun offers(device: Int) = offers
    override fun chosen(device: Int) = held
    override fun choose(device: Int, o: Offer): Boolean { log += "choose ${o.hz}"; if (takes) held = o; return takes }
    override fun force(device: Int, o: Offer): Boolean { log += "force ${o.hz} ${SignalPath.bits(o.encoding)}${if (o.exact) " exact" else ""}"; return forced(o).also { if (it) held = o } }
    override fun clear(device: Int): Boolean { log += "clear"; held = null; return true }
    override fun plugged() = listOfNotNull(usb)
    override fun watch(moved: () -> Unit, chosen: (Int) -> Unit) { this.moved = moved; told = chosen }

    /** Another app asks for [o] on the same device. */
    fun another(o: Offer?) { held = o; told(usb ?: 0) }

    companion object {
        /** What the 폴드 울트라 offered for the Rhodium DAC, 12-24. */
        val RHODIUM = listOf(44_100, 48_000, 96_000, 192_000, 384_000).flatMap { hz ->
            listOf(AudioFormat.ENCODING_PCM_16BIT, AudioFormat.ENCODING_PCM_24BIT_PACKED, AudioFormat.ENCODING_PCM_32BIT).map { Offer(hz, it, 2, false) }
        }
        val prefs get() = RuntimeEnvironment.getApplication().getSharedPreferences("wired_test", Context.MODE_PRIVATE)

        /** The mode with [phone], the switch [on], a song of the user's own shown. */
        fun start(phone: FakeWired?, on: Boolean = true, here: () -> Boolean = { true }, changed: () -> Unit = {}) {
            prefs.edit().putBoolean(WiredLossless.PREF, on).commit()
            if (phone != null) ownSessions()
            WiredLossless.start(phone, prefs, here, changed)
            quiet()
        }

        /**
         * The on-device songs' output has one thread for the whole run of tests: once a test before let something sound, it
         * still looks when the mode is switched on ([SongOut.recheck]), and takes back what a test that plays nothing has
         * asked for by itself. Here it has looked, and sleeps again. (In the app nobody but that thread asks.)
         */
        private fun quiet() {
            HardwareOut.io.submit {}.get(5, TimeUnit.SECONDS)
            val output = Thread.getAllStackTraces().keys.filter { it.name == "siren-output" && it.isAlive }
            val until = System.nanoTime() + 2_000_000_000
            // (it sounds: it looks many times a second anyway)
            while (SongOut.rateNow() == 0 && output.any { it.state != Thread.State.WAITING } && System.nanoTime() < until) { Thread.sleep(1); shadowOf(Looper.getMainLooper()).idle() }
        }

        /**
         * A phone never gives an audio session's number twice; the made up one counts from 1 again in every test, and the
         * equalizer's session and the mode's own, each kept from the test that needed it first, could be the same.
         * Also for a test whose songs open the app's real sound: the mode's own number comes from the first such test.
         */
        fun ownSessions() {
            val app = RuntimeEnvironment.getApplication()
            LocalVoice.session(app)
            // (the output keeps the app of the first test that let something sound, and takes its own number from that one)
            SongOut.attach(app)
            val first = SongOut::class.java.getDeclaredField("app").apply { isAccessible = true }.get(null) as Context
            for (c in setOf(app, first)) (c.getSystemService(Context.AUDIO_SERVICE) as AudioManager).let { am -> repeat(100) { am.generateAudioSessionId() } }
        }

        /** The switch off and what was asked for taken back, then no such Android: nothing of it stays for the next test. */
        fun end() {
            WiredLossless.set(false)
            val until = System.nanoTime() + 1_000_000_000
            while (WiredLossless.acting && System.nanoTime() < until) { Thread.sleep(5); shadowOf(Looper.getMainLooper()).idle() }
            WiredLossless.take(null)
            start(null, on = false)
            HardwareOut.test = null
        }
    }
}

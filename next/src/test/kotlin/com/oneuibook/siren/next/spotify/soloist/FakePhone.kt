package com.oneuibook.siren.next.spotify.soloist

import com.oneuibook.siren.next.spotify.Device
import com.oneuibook.siren.next.spotify.SdkState
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import java.io.IOException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.PriorityBlockingQueue
import java.util.concurrent.atomic.AtomicLong

/**
 * A phone's side of Soloist as docs/SOLOIST_PHONE_SIREN_PLAN.md has it, all in memory (no program, no file, no socket): its
 * file is fetched only, a new account comes to the player that runs as ever, and its level is the sound engine's.
 */
class FakePhone : SoloistHost {
    override val connectName = "Siren (Galaxy Z Fold6)"
    @Volatile override var hasProgram = false
    @Volatile override var hasNew = false
    @Volatile override var hasKey = false
    /** The session in its data folder: an account signed in once. */
    @Volatile var hasAccount = false
    val did = CopyOnWriteArrayList<String>()
    /** What the next player does instead of running: ends with that code, or is not started at all. */
    @Volatile var ends: Int? = null
    /** The day its file was made: it runs for 90. */
    @Volatile var built = "2026-12-23"
    @Volatile var refuses: IOException? = null
    @Volatile var player: FakePlayer? = null
    /** The key as it was handed over, and the very bytes, for whether they were wiped. */
    @Volatile var key: String? = null
    @Volatile var keyBytes: ByteArray? = null
    /** Spotify's server: the parts it gives before the file is all here. */
    @Volatile var gives: () -> SoloistTrouble? = { null }

    @Volatile override var leveled = false
    /** How each player was started: whether Spotify evens out the loudness. */
    val evened = CopyOnWriteArrayList<Boolean>()

    override fun begin() { did += "begin" }

    override fun fetch() = object : SoloistHost.Fetching {
        override fun run(said: (Float) -> Unit): SoloistTrouble? { did += "fetch"; said(0.5f); return gives() }
        override fun stop() { did += "fetch stopped" }
    }
    override fun takeFetched(): SoloistTrouble? { did += "take"; hasNew = true; return null }
    override fun dropFetched() { did += "drop" }
    override fun swap(): Boolean { did += if (player?.let { it.exit == null } == true) "swap under the one that runs" else "swap"; hasNew = false; hasProgram = true; return true }
    override fun version() = if (hasProgram) SoloistText.version("soloist 2.1.1.8 (built $built)") else null
    override fun saveKey(key: ByteArray): SoloistTrouble? { this.key = String(key, Charsets.US_ASCII); keyBytes = key; hasKey = true; return null }
    override fun erase(): Boolean { did += "erase"; hasProgram = false; hasNew = false; hasKey = false; hasAccount = false; return true }

    override fun play(): SoloistHost.Player {
        refuses?.let { throw it }
        did += "play"; evened += leveled
        return FakePlayer(this).also { p -> player = p; ends?.let(p.over::complete) }
    }

    /** Whether [pair] is a wait of its own, given up by [SpotifySoloist.stopPairing]; else the next player that runs waits. */
    @Volatile var waits = false
    override fun pair(): SoloistHost.Program? {
        if (waits) { did += "wait"; return FakePlayer(this) }
        did += "forget the account"; hasAccount = false; return null
    }
}

class FakePlayer(private val phone: FakePhone) : SoloistHost.Player {
    val over = CompletableFuture<Int>()
    override val exit: Int? get() = over.getNow(null)
    override fun drain(): Int = over.get()
    override fun stop() { over.complete(143) }
    override fun close() { stop(); announced = null }

    @Volatile private var said: ((String) -> Unit)? = null
    /** Its socket is there. */
    val talks: Boolean get() = said != null
    @Volatile var level = -1f
    val sent = CopyOnWriteArrayList<String>()
    /** Whether the phone tells the network of it; null: it has not said how it stands, or is gone. */
    @Volatile var announced: Boolean? = null

    override fun socket(said: (String) -> Unit, gone: () -> Unit): SoloistHost.Socket {
        this.said = said
        says("""{"type":"auth_state","logged_in":${phone.hasAccount},"is_active":false}""")
        return object : SoloistHost.Socket {
            override fun send(text: String): Boolean { sent += text; return exit == null }
            override fun close() {}
        }
    }
    override fun level(k: Float) { level = k }
    override fun account(there: Boolean) { announced = !there }

    fun says(text: String) = said!!.invoke(text)
    /** The user picked this phone in Spotify's app. */
    fun picked() { phone.hasAccount = true; says("""{"type":"auth_state","logged_in":true,"is_active":false}""") }
    fun plays(song: String, status: String = "playing", tier: String = "lossless") = says("""{"type":"playback_state","status":"$status","audio_quality":{"tier":"$tier","source_bit_depth":24},
        "item":{"uri":"spotify:track:$song","decorations":{"identity":{"name":"Song $song"},"playback":{"duration_ms":210000}}},"position":{"position_ms":1000,"speed":1.0},"is_active":true}""")
    fun commands(): List<String> = sent.map { t -> JSONObject(t).let { o -> assertEquals("command", o.getString("type")); o.getString("command") + if (o.has("position_ms")) " ${o.getLong("position_ms")}" else "" } }
}

/** A web player that can leave Spotify's list of devices and come back, as [InAppWeb] asks. */
class FakeWeb(override val connectName: String) : InAppWeb {
    val did = mutableListOf<String>()
    override var listener: InAppListener = object : InAppListener {}
    override var resting = false
    override var connecting = false
    override var deviceId: String? = null
    override val ready get() = deviceId != null
    override val failed = false
    override fun rest() { did += "rest"; resting = true; deviceId = null }
    override fun connect() { did += "connect"; resting = false; connecting = true; deviceId = null }
    override fun signOut() { did += "sign out"; deviceId = null }
    override fun setLevel(k: Float) { did += "level $k" }
    override fun close() { did += "close" }
    override fun togglePlay(wasPlaying: Boolean, fadeMs: Int) { did += if (wasPlaying) "pause" else "play" }
    override fun next() { did += "next" }
    override fun previous() { did += "previous" }
    override fun seek(ms: Long) { did += "seek $ms" }
    override fun switchTrack(playingHere: Boolean, currentId: String, send: () -> Unit) { did += "switch"; send() }
    override fun restart() { did += "restart" }

    fun arrives(id: String) { connecting = false; deviceId = id; listener.onReady(id) }
    fun plays(song: String, paused: Boolean = false) = listener.onState(SdkState(paused, 1000, 200000, false, 0, "", song, "spotify:track:$song", "Song $song", "", "", listOf("A"), emptyList(), emptyList()))
}

/** The test's own thread as the window's: what is put off runs when the test waits. */
class Window {
    private class Due(val at: Long, val nth: Long, val f: () -> Unit)
    private val due = PriorityBlockingQueue<Due>(16, compareBy(Due::at, Due::nth))
    private val count = AtomicLong()
    private fun now() = System.nanoTime() / 1_000_000
    val later: (Long, () -> Unit) -> Unit = { ms, f -> due.put(Due(now() + ms, count.incrementAndGet(), f)) }

    private fun turn() { while (true) { val d = due.peek()?.takeIf { it.at <= now() } ?: return; due.remove(d); d.f() } }
    fun wait(what: String, ms: Long = 20_000, f: () -> Boolean) {
        val until = now() + ms
        while (true) { turn(); if (f()) return; if (now() > until) fail("still waiting for $what"); Thread.sleep(2) }
    }
    /** Lets [ms] go by. */
    fun pass(ms: Long) { val until = now() + ms; wait("$ms ms") { now() >= until } }
}

/** [SpotifySoloist] on a [FakePhone]. */
abstract class PhoneRig {
    val phone = FakePhone()
    val window = Window()
    @Volatile var signed = true
    /** What Spotify lists for the account: Siren's web player here has the same name, and is a "Computer" everywhere. */
    @Volatile var listed = listOf(Device("web", phone.connectName, "Computer"), Device("sol_1", phone.connectName, "Speaker"))
    val soloist = SpotifySoloist(phone, { listed }, { signed }, window.later, SoloistTimes(login = 60, again = listOf(20, 30), looks = listOf(10, 10), looksLater = 30, answer = 200))
    val player: FakePlayer get() = phone.player!!

    /** As it is once the setup is done; [account]: down to the account. */
    fun set(account: Boolean = true) { phone.hasProgram = true; phone.hasKey = true; phone.hasAccount = account }
    fun step(s: SpotifySoloist.Step) = window.wait("$s, at ${soloist.step} ${soloist.trouble}") { soloist.step == s && soloist.job == null }
}

package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.core.ffi.SoundEngine
import com.oneuibook.siren.next.core.ffi.SoundVoice
import com.oneuibook.siren.next.desktop.ffi.DesktopException
import com.oneuibook.siren.next.desktop.ffi.SoundOutput
import com.sun.jna.Native
import com.sun.jna.Pointer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CopyOnWriteArraySet
import kotlin.concurrent.thread

/** An open output of this PC (two channels of 32-bit floats). One thread at a time uses it. */
interface PcOutput : AutoCloseable {
    val name: String
    /** Hands over [frames] frames in the memory at [address]; how many fit. */
    fun write(address: ULong, frames: Int): Int
    /** How many of the frames written were heard; what was cleared counts. */
    fun heard(): Long
    fun pause()
    fun resume()
    /** What it holds is not played any more. */
    fun clear()
    /** It went away, or Windows plays to another one now. */
    val lost: Boolean
    fun report(): String
}

/**
 * Where the songs sound on the PC: the phone's SongOut (next/…/local/SongOut.kt) with Windows' output in place of the
 * AudioTrack. The core mixes them ([SoundEngine]) and a thread of its own keeps one output filled with that. The output has
 * the songs' own rate and is opened again when it changes or when Windows plays elsewhere (a headset came); it stands still
 * while nothing plays.
 */
class SongOut(private val open: (rate: Int, aheadMs: Int, place: String?) -> PcOutput = ::WindowsOutput) : AutoCloseable {
    val engine: SoundEngine = SoundEngine(FIRST_RATE.toUInt())

    private val lock = Object()
    // ---- all of these under [lock]
    private var feeder: Thread? = null
    private var out: PcOutput? = null
    private var rate = FIRST_RATE
    /** The output is to run; false: it stands still, and [heldFor] says for which song's pause (null: nothing was left to play). */
    private var running = false
    /** The output the user picked; null: the one Windows plays to. */
    private var place: String? = null
    private var heldFor: SoundVoice? = null
    private var closed = false
    /** The engine's frame that is the output's first, and the frames it took. */
    private var base = 0L
    private var written = 0L
    /** Never back: where a song is does not jump when the way to the ear is measured anew. */
    private var told = 0L
    /** What the output had no room for. */
    private val block: ByteBuffer = ByteBuffer.allocateDirect(MAX_RATE / 1000 * BLOCK_MS * FRAME).order(ByteOrder.nativeOrder())
    private val address: Long = Pointer.nativeValue(Native.getDirectBufferPointer(block))
    /** The songs go on at another rate: when what the output holds was heard, it is opened again. */
    private var nextRate = 0
    private var changeBy = 0L
    /** The engine's frame from which on nothing plays; -1: something does. */
    private var quietFrom = -1L
    /** Outputs opened after one was lost, and tries that failed one after another. */
    private var reopened = 0
    private var failed = 0
    private val names = LinkedHashSet<String>()

    /** The output could not be opened: told on its thread, for the songs that wait for it. */
    val broken = CopyOnWriteArraySet<() -> Unit>()

    /** [voice] plays from here on; the output runs. */
    fun play(voice: SoundVoice): Unit = synchronized(lock) {
        if (closed) return
        if (heldFor != null && heldFor !== voice) forget()
        heldFor = null
        voice.play()
        // (also while it still runs out the song before: it would come to rest under this one)
        quietFrom = -1
        if (running) return
        running = true
        failed = 0
        out?.resume()
        if (feeder == null) feeder = thread(name = "siren-output", isDaemon = true, priority = Thread.MAX_PRIORITY, block = ::feed)
        lock.notifyAll()
    }

    /** [voice] pauses; with [now], at once and to the frame: the output stands still with what it holds and goes on there. */
    fun pause(voice: SoundVoice, now: Boolean): Unit = synchronized(lock) {
        if (now && running) {
            out?.pause()
            running = false
            heldFor = voice
        }
        voice.pause()
    }

    /** [voice] went elsewhere or was let go: what the output, standing still, holds of it is not played any more. */
    fun moved(voice: SoundVoice): Unit = synchronized(lock) { if (heldFor === voice) { forget(); heldFor = null } }

    /** The songs sound at [to] (a SoundPlace's id; null: where Windows plays) from here on, also the one playing. */
    fun goTo(to: String?): Unit = synchronized(lock) {
        if (to == place) return
        place = to
        if (out == null) return
        letGo()
        skip()
        lock.notifyAll()
    }

    /** How many of the engine's frames were heard. */
    fun heard(): ULong = synchronized(lock) { heardNow() }.toULong()

    /** What Windows calls the output that is open. */
    val device: String? get() = synchronized(lock) { out?.name }

    /** The output for the self test. */
    fun report(): String = synchronized(lock) {
        (out?.let { "$rate Hz, ${it.report()}" } ?: "nothing open") + ", opened again $reopened" + names.joinToString(prefix = "; ")
    }

    override fun close(): Unit = synchronized(lock) {
        closed = true
        running = false
        lock.notifyAll()
        letGo()
    }

    // ---- the output's own thread

    private fun feed() {
        while (true) {
            val heard = synchronized(lock) {
                while (!running) { if (closed) return; lock.wait() }
                try { step() } catch (e: DesktopException) { lost() }
                heardNow()
            }
            engine.tend(heard.toULong())
            synchronized(lock) { if (running) lock.wait(if (failed > 0) RETRY_MS else LOOK_MS) }
        }
    }

    private fun step() {
        if (out?.lost == true) { letGo(); skip(); reopened++ }
        if (nextRate > 0) {
            // (the frames of the old rate first)
            if (out != null && heardNow() - base < changeBy) return
            letGo()
        }
        // (the first song's own rate: no output is opened only to be opened again)
        if (out == null) rate = engine.fill(address.toULong(), 0u).rate.toInt()
        val o = out ?: open(rate, AHEAD_MS, place).also { out = it; failed = 0; names += it.name; start() }
        while (true) {
            if (!block.hasRemaining()) {
                val f = engine.fill(address.toULong(), (rate / 1000 * BLOCK_MS).toUInt())
                if (!f.playing) { if (quietFrom < 0) quietFrom = engine.mixed().toLong() } else quietFrom = -1
                if (f.rate.toInt() != rate) { nextRate = f.rate.toInt(); changeBy = written; return }
                block.position(0).limit(f.frames.toInt() * FRAME)
                if (f.frames == 0u) return
            }
            val n = o.write((address + block.position()).toULong(), block.remaining() / FRAME)
            block.position(block.position() + n * FRAME)
            written += n
            if (block.hasRemaining()) break
        }
        if (quietFrom in 0..heardNow()) {
            // (nothing plays and all that did was heard: the output rests)
            running = false
            heldFor = null
            o.pause()
            forget()
        }
    }

    /** The output is empty: its next frame is the engine's next. */
    private fun start() {
        block.limit(0)
        base = engine.mixed().toLong() - written
        told = written
    }

    /** What the output holds is thrown away. */
    private fun forget() {
        val o = out ?: return
        o.clear()
        engine.cut()
        start()
        if (nextRate > 0) letGo()
    }

    /** What the output held went with it: the songs go on with what is mixed next. */
    private fun skip() {
        engine.cut()
        start()
    }

    private fun letGo() {
        // (where the songs are stays known while no output is open)
        base = heardNow()
        told = 0
        written = 0
        out?.close()
        out = null
        if (nextRate > 0) rate = nextRate
        nextRate = 0
    }

    /** No output could be opened. After one went away the next may take a moment to be there; if none comes the songs are told. */
    private fun lost() {
        letGo()
        skip()
        if (reopened > 0 && ++failed < TRIES) return
        running = false
        heldFor = null
        failed = 0
        broken.forEach { it() }
    }

    private fun heardNow(): Long {
        val o = out ?: return base
        told = maxOf(told, minOf(o.heard(), written))
        return base + if (nextRate > 0) minOf(told, changeBy) else told
    }

    private companion object {
        const val FIRST_RATE = 48_000
        const val MAX_RATE = 192_000
        const val FRAME = 8
        /** What is mixed and not heard yet. */
        const val AHEAD_MS = 120
        const val BLOCK_MS = 20
        const val LOOK_MS = 20L
        const val RETRY_MS = 250L
        const val TRIES = 20
    }
}

/** An output of Windows', through desktop/native's cpal; [place] gone or null: the one it plays to now. */
class WindowsOutput(rate: Int, aheadMs: Int, place: String?) : PcOutput {
    private val out = SoundOutput.open(rate.toUInt(), aheadMs.toUInt(), place)
    override val name: String = out.stats().device
    override fun write(address: ULong, frames: Int): Int = out.write(address, frames.toUInt()).toInt()
    override fun heard(): Long = out.heard().toLong()
    override fun pause() = out.pause()
    override fun resume() = out.resume()
    override fun clear() = out.clear()
    override val lost: Boolean get() = out.lost()
    override fun report(): String = out.stats().run {
        "Windows mixes $mixRate Hz ${mixChannels}ch, $burstFrames at once, first sound ${firstSoundMs?.let { "%.0f ms".format(it) } ?: "none"}, $gaps gaps" +
            lastError?.let { ", $it" }.orEmpty()
    }
    override fun close() = out.close()
}

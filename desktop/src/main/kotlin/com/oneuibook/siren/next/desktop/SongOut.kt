package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.core.ffi.SoundEngine
import com.oneuibook.siren.next.core.ffi.SoundVoice
import com.oneuibook.siren.next.desktop.ffi.DesktopException
import com.oneuibook.siren.next.desktop.ffi.ExclusiveException
import com.oneuibook.siren.next.desktop.ffi.SoundOutput
import com.oneuibook.siren.next.desktop.ffi.exclusiveRates
import com.oneuibook.siren.next.local.WiredRules
import com.oneuibook.siren.next.state.Quality
import com.sun.jna.Native
import com.sun.jna.Pointer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CopyOnWriteArraySet
import kotlin.concurrent.thread
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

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
    /** Its device was pulled out or switched off: told of one that is Siren's alone and of one that was picked ([usual]). Asks Windows. */
    val gone: Boolean get() = false
    /** It is the one Windows plays to: none was picked, or the picked one was not there. */
    val usual: Boolean get() = true
    /** Siren's alone: how many bits the device gets of a sample. 0: Windows mixes it with what other programs play, */
    val bits: Int get() = 0
    /** at this rate (0: not known). */
    val mixRate: Int get() = 0
    fun report(): String
}

/** Outputs of this PC that are Siren's alone while they are open (독점 출력). Asking a device takes its time. */
interface AloneOutputs {
    /** The rates [place] (as in [SongOut.goTo]) takes then, never none; or [ExclusiveException]. */
    fun rates(place: String?): List<Int>
    /** At one of [rates]; or [ExclusiveException]. */
    fun open(rate: Int, aheadMs: Int, place: String?): PcOutput
}

/** The way the songs' sound goes now, for who shows it. */
data class SoundWay(
    /** 독점 출력 is switched on. */
    val wanted: Boolean = false,
    /** The open output as Windows calls it; null: none is open. */
    val device: String? = null,
    /** What it is opened at. */
    val rate: Int = 0,
    /** It is Siren's alone, and gets so many bits of a sample; 0: Windows mixes it, */
    val bits: Int = 0,
    /** at this rate (0: not known). */
    val mixRate: Int = 0,
    /** Siren did nothing to the songs' samples lately: measured by the mixer; null: not known yet. */
    val plain: Boolean? = null,
    /** Wanted, and shared all the same: why. */
    val why: Why? = null,
) {
    enum class Why { IN_USE, NOT_ALLOWED, NO_FORMAT, FAILED }

    val alone: Boolean get() = bits > 0

    /** The device gets [song]'s own numbers: nothing holds more than 24 of a song's bits, and a file that does not say its own is taken for that (the phone's WiredLossless.badge). */
    fun exact(song: Quality?): Boolean = alone && plain == true && song != null && song.lossless && (song.khz * 1000).roundToInt() == rate &&
        bits >= if (song.bits <= 0) FULL_BITS else song.bits.coerceAtMost(FULL_BITS)

    private companion object { const val FULL_BITS = 24 }
}

/**
 * Where the songs sound on the PC: the phone's SongOut (next/…/local/SongOut.kt) with Windows' output in place of the
 * AudioTrack. The core mixes them ([SoundEngine]) and a thread of its own keeps one output filled with that. The output has
 * the songs' own rate and is opened again when it changes or when Windows plays elsewhere (a headset came); it stands still
 * while nothing plays.
 *
 * With [exclusive] it is Siren's alone where that can be had: a device that does not take a song's rate gets the song made for the
 * nearest it takes, by the core. While nothing plays such an output is given back, for no other program is heard there. The rules
 * of the phone's 유선 무손실 ([WiredRules]) hold then.
 */
class SongOut(private val alone: AloneOutputs = WindowsAlone, private val open: (rate: Int, aheadMs: Int, place: String?) -> PcOutput = ::WindowsOutput) : AutoCloseable, WiredRules {
    val engine: SoundEngine = SoundEngine(FIRST_RATE.toUInt())

    private val lock = Object()
    // ---- all of these under [lock]
    private var feeder: Thread? = null
    private var out: PcOutput? = null
    private var rate = FIRST_RATE
    /** The output is to run; false: it stands still, and [heldFor] says for which song's pause (null: nothing was left to play). */
    private var running = false
    /** The output the user picked; null: the one Windows plays to. While it is not there the songs sound where Windows plays. */
    @Volatile private var place: String? = null
    /** The picked one was lost and still seemed to be there: the songs go on in it or not at all. */
    private var stays = false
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
    /** The output is to be Siren's alone. */
    private var wanted = false
    /** The rates it can be had at; null: not asked yet, none: it can't be had ([why], and Windows' own words). */
    private var rates: List<Int>? = null
    private var why: SoundWay.Why? = null
    private var whySaid = ""
    /** What the core was told of [rates]. */
    private var fits: List<Int> = emptyList()
    /** That it can't be had was told ([shared]): once, until it could or something else was picked. */
    private var saidShared = false
    /** Looks for a song made for another rate, so far. */
    private var waited = 0
    /** Frames in a row that were a song's own samples, all of this output, and when there were enough of the first last. */
    private var plainFor = 0
    private var mixedFor = 0
    private var plainAt = 0L

    private val _way = MutableStateFlow(SoundWay())
    val way: StateFlow<SoundWay> = _way

    /** The output is Siren's alone, or is about to be. */
    @Volatile override var acting = false
        private set
    override val near: Boolean get() = acting
    override val pausesUnplugged: Boolean get() = acting || place != null

    // ---- told on the output's thread
    /** The output could not be opened: for the songs that wait for it. */
    val broken = CopyOnWriteArraySet<() -> Unit>()
    /** The device that was picked (true), or that Windows plays to and was Siren's alone, was pulled out: nothing sounds from here on, as it would come out of another one. */
    @Volatile var pulled: (Boolean) -> Unit = {}
    /** The output could not be had alone and is shared. */
    @Volatile var shared: (SoundWay.Why) -> Unit = {}
    /** [acting] changed: the player is to set its levels anew and say when it has, before the first frame is mixed. */
    @Volatile var rules: (done: () -> Unit) -> Unit = { it() }

    /** [voice] plays from here on; the output runs. */
    fun play(voice: SoundVoice): Unit = synchronized(lock) {
        if (closed) return
        // (pulled out while nothing played: now the user wants to hear it where there is something to hear it from)
        if (!running) { stays = false; if (out?.let { !it.usual && (it.lost || it.gone) } == true) giveBack() }
        if (heldFor != null && heldFor !== voice) forget()
        val goesOn = heldFor != null
        heldFor = null
        voice.play()
        // (also while it still runs out the song before: it would come to rest under this one)
        quietFrom = -1
        if (running) return
        // (what kept the device from being Siren's alone may be over)
        if (wanted && why != null && !goesOn) rates = null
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
    fun goTo(to: String?): Unit = synchronized(lock) { if (to != place) { place = to; openAnew() } }

    /** The output that was picked is there again: what sounds where Windows plays goes back to it. */
    fun back(): Unit = synchronized(lock) { if (place != null && out?.usual != false) openAnew() }

    private fun openAnew() {
        askAgain()
        stays = false
        if (out == null) return
        letGo()
        skip()
        lock.notifyAll()
    }

    /** The output is Siren's alone from here on, where it can be had, or shared with every other program again. The caller sets the player's levels anew ([acting]). */
    fun exclusive(on: Boolean): Unit = synchronized(lock) {
        if (on == wanted) return
        wanted = on
        acting = on
        if (running) { letGo(); skip() } else giveBack()
        askAgain()
        if (!on) fit(emptyList())
        tellWay()
        lock.notifyAll()
    }

    private fun askAgain() {
        rates = null
        why = null
        saidShared = false
    }

    /** How many of the engine's frames were heard. */
    fun heard(): ULong = synchronized(lock) { heardNow() }.toULong()

    /** What Windows calls the output that is open. */
    val device: String? get() = synchronized(lock) { out?.name }

    /** The output for the self test. */
    fun report(): String = synchronized(lock) {
        (out?.let { "$rate Hz, ${it.report()}" } ?: "nothing open") + ", opened again $reopened" + names.joinToString(prefix = "; ") +
            (if (!wanted) ", exclusive off" else ", exclusive on" + (if (acting) "" else ", refused") + (rates?.ifEmpty { null }?.joinToString(prefix = ", takes ", separator = "/") ?: "") +
                (when (_way.value.plain) { true -> ", samples untouched"; false -> ", samples changed"; null -> "" }) + if (whySaid.isEmpty()) "" else ", last refusal: $whySaid")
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
                rest()
                if (closed) return
                try { step() } catch (e: DesktopException) { lost() }
                heardNow()
            }
            engine.tend(heard.toULong())
            synchronized(lock) { if (running) lock.wait(if (failed > 0) RETRY_MS else LOOK_MS) }
        }
    }

    /** Until something is to play. */
    private fun rest() {
        val since = System.nanoTime()
        while (!running && !closed) {
            val left = REST_MS - (System.nanoTime() - since) / 1_000_000
            if ((out?.bits ?: 0) == 0) lock.wait() else if (left > 0) lock.wait(left) else giveBack()
        }
    }

    /** Other programs are heard again: the output goes, and the song that stands still goes on later from where it was heard. */
    private fun giveBack() {
        heldFor?.let { it.seek(it.positionMs(heardNow().toULong())) }
        heldFor = null
        letGo()
        skip()
        // (another device may be there by then)
        rates = null
    }

    private fun step() {
        out?.takeIf { it.lost }?.let { o ->
            val gone = o.gone
            stays = !o.usual
            letGo()
            skip()
            rates = null
            if (gone) return unplugged()
            reopened++
        }
        // (its rest is over, and it is tried again whether it can be had alone)
        if (wanted && rates == null && out != null) { letGo(); skip() }
        if (nextRate > 0) {
            // (the frames of the old rate first)
            if (out != null && heardNow() - base < changeBy) return
            letGo()
        }
        val o = out ?: opened() ?: return
        while (true) {
            if (!block.hasRemaining()) {
                val f = engine.fill(address.toULong(), (rate / 1000 * BLOCK_MS).coerceAtMost(block.capacity() / FRAME).toUInt())
                if (!f.playing) { if (quietFrom < 0) quietFrom = engine.mixed().toLong() } else quietFrom = -1
                if (f.rate.toInt() != rate) { nextRate = f.rate.toInt(); changeBy = written; return }
                plain(f.plain, f.frames.toInt())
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

    /** Opens an output for the songs that play; null: not in this turn. */
    private fun opened(): PcOutput? {
        if (wanted && rates == null) ask()
        // (the first song's own rate: no output is opened only to be opened again)
        rate = engine.fill(address.toULong(), 0u).rate.toInt()
        // (a song that was open before the device was asked is being made for it)
        if (!rates.isNullOrEmpty() && rate !in rates!! && waited++ < MAKES) return null
        waited = 0
        val o = tryAlone() ?: open(rate, AHEAD_MS, place)
        // (it went away while it was opened again: nobody expects the song out of another one)
        if (stays && o.usual) { o.close(); unplugged(); return null }
        stays = false
        out = o
        failed = 0
        names += o.name
        start()
        plainFor = 0
        mixedFor = 0
        tellWay()
        val acts = o.bits > 0
        if (acts) { why = null; saidShared = false } else why?.let { if (!saidShared) { saidShared = true; shared(it) } }
        if (acts == acting) return o
        acting = acts
        tellRules()
        return null
    }

    private fun unplugged() {
        val picked = stays
        stays = false
        running = false
        heldFor = null
        pulled(picked)
    }

    private fun ask() {
        why = null
        rates = try { alone.rates(place) } catch (e: ExclusiveException) { refused(e); emptyList() }
        fit(rates!!)
    }

    private fun tryAlone(): PcOutput? {
        if (!wanted || rates.isNullOrEmpty()) return null
        return try { alone.open(rate, AHEAD_MS, place) } catch (e: ExclusiveException) {
            refused(e)
            rates = emptyList()
            // (Windows takes every song as it is)
            fit(emptyList())
            null
        }
    }

    private fun refused(e: ExclusiveException) {
        whySaid = e.toString().substringAfterLast("ExclusiveException$")
        why = when (e) {
            is ExclusiveException.InUse -> SoundWay.Why.IN_USE
            is ExclusiveException.NotAllowed -> SoundWay.Why.NOT_ALLOWED
            is ExclusiveException.NoFormat -> SoundWay.Why.NO_FORMAT
            is ExclusiveException.Failed -> SoundWay.Why.FAILED
        }
    }

    /** The core makes the songs for [to] (none: as they are). */
    private fun fit(to: List<Int>) {
        if (to == fits) return
        fits = to
        engine.takes(to.map(Int::toUInt), heardNow().toULong())
    }

    /** Waits for the player, which may be waiting for [lock]: it is free meanwhile. */
    private fun tellRules() {
        var done = false
        rules { synchronized(lock) { done = true; lock.notifyAll() } }
        val since = System.nanoTime()
        while (!done && !closed) {
            val left = RULES_MS - (System.nanoTime() - since) / 1_000_000
            if (left <= 0) return
            lock.wait(left)
        }
    }

    /** [n] more frames were mixed: songs' own samples or not. The soft edge of a pause or a seek does not take the word away and bring it back. */
    private fun plain(now: Boolean, n: Int) {
        if (n == 0) return
        plainFor = if (now) (plainFor + n).coerceAtMost(rate) else 0
        mixedFor = (mixedFor + n).coerceAtMost(rate)
        val t = System.nanoTime() / 1_000_000
        val sure = plainFor > rate / 2
        if (sure) plainAt = t
        val was = _way.value.plain
        val to = if (sure || was == true && t - plainAt < KEEP_MS) true else if (was != null || mixedFor == rate) false else null
        if (to != was) tellWay(to)
    }

    private fun tellWay(plain: Boolean? = null) { _way.value = SoundWay(wanted, out?.name, if (out == null) 0 else rate, out?.bits ?: 0, out?.mixRate ?: 0, plain, why) }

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
        tellWay()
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
        const val MAX_RATE = 384_000
        const val FRAME = 8
        /** What is mixed and not heard yet. */
        const val AHEAD_MS = 120
        const val BLOCK_MS = 20
        const val LOOK_MS = 20L
        const val RETRY_MS = 250L
        const val TRIES = 20
        /** An output that is Siren's alone is given back so long after the last sound: not between two songs. */
        const val REST_MS = 300L
        /** How long the player is waited for (the phone's WiredLossless.TELL_MS), how long a song made anew, in looks, and a stretch of changed samples the word outlives. */
        const val RULES_MS = 250L
        const val MAKES = 50
        const val KEEP_MS = 1500L
    }
}

/** An output of Windows' (desktop/native's output.rs), shared with every other program; [place] gone or null: the one it plays to now. */
class WindowsOutput private constructor(private val out: SoundOutput) : PcOutput {
    constructor(rate: Int, aheadMs: Int, place: String?) : this(SoundOutput.open(rate.toUInt(), aheadMs.toUInt(), place))

    override val name: String
    override val bits: Int
    override val mixRate: Int
    init { out.stats().let { name = it.device; bits = it.exclusiveBits?.toInt() ?: 0; mixRate = if (bits > 0) 0 else it.mixRate.toInt() } }
    override fun write(address: ULong, frames: Int): Int = out.write(address, frames.toUInt()).toInt()
    override fun heard(): Long = out.heard().toLong()
    override fun pause() = out.pause()
    override fun resume() = out.resume()
    override fun clear() = out.clear()
    override val lost: Boolean get() = out.lost()
    override val gone: Boolean get() = out.gone()
    override val usual: Boolean = out.usual()
    override fun report(): String = out.stats().run {
        (if (bits > 0) "Siren's alone, $bits bit" else "Windows mixes $mixRate Hz ${mixChannels}ch") + ", $burstFrames at once, first sound ${firstSoundMs?.let { "%.0f ms".format(it) } ?: "none"}, $gaps gaps" +
            lastError?.let { ", $it" }.orEmpty()
    }
    override fun close() = out.close()

    companion object { internal fun alone(rate: Int, aheadMs: Int, place: String?) = WindowsOutput(SoundOutput.openExclusive(rate.toUInt(), aheadMs.toUInt(), place)) }
}

object WindowsAlone : AloneOutputs {
    override fun rates(place: String?): List<Int> = exclusiveRates(place).map(UInt::toInt)
    override fun open(rate: Int, aheadMs: Int, place: String?): PcOutput = WindowsOutput.alone(rate, aheadMs, place)
}

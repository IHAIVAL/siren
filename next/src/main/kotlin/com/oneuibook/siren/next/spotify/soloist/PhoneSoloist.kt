package com.oneuibook.siren.next.spotify.soloist

import android.content.Context
import com.oneuibook.siren.next.core.ffi.FadeCurve
import com.oneuibook.siren.next.local.PipeVoice
import com.oneuibook.siren.next.spotify.soloist.SoloistTrouble.Kind
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Soloist on this phone (docs/SOLOIST_PHONE_SIREN_PLAN.md 8.4): fetched from Spotify by a press of the user's, started by
 * [LinuxRuntime] out of the app's own folders, announced to the Wi-Fi by [Announce] while it waits for an account, told what
 * to do through [ControlSocket], and heard through a [PipeVoice]. The key goes into Soloist's own store and is nowhere else;
 * what Soloist writes is read for the line that says where it listens, and none of it is kept.
 */
class PhoneSoloist(
    private val app: Context,
    /** This phone's name on Spotify Connect, as Siren's web player here has it, whether that one was ever there or not. */
    private val named: () -> String,
    private val runtime: LinuxRuntime = LinuxRuntime(app),
    private val fetcher: PhoneFetch = PhoneFetch(),
    private val tell: (Announce.Place) -> AutoCloseable = Announce.on(app),
) : SoloistHost {
    private val program = runtime.soloist.parentFile!!
    /** One that is looked at, and one that was looked at and waits to take [program]'s place. */
    private val part = runtime.fetched.parentFile!!
    private val new = File(program.parentFile, "program.new")
    /** Spotify's archive on its way here. */
    private val coming = File(program.parentFile, "download.part")

    /** The name it was started with last: Spotify lists it under that one. */
    @Volatile private var name: String? = null
    override val connectName: String get() = name ?: named().also { name = it }
    override val hasProgram: Boolean get() = runtime.soloist.isFile
    override val hasNew: Boolean get() = File(new, runtime.soloist.name).isFile
    override val hasKey: Boolean get() = runtime.data.list().orEmpty().any { it !in RUNNING }

    /** One is there now: what lies around it ([LinuxRuntime.prepare]) is left alone. */
    @Volatile private var runs = false
    /** Whether it has an account, as it said last; null: it has not said so yet. */
    @Volatile private var account: Boolean? = null
    /** Spotify's volume bar for this phone, as it was heard last in this run of the app; -1: never. */
    @Volatile private var volume = -1
    /** Its sound came in a format that Siren does not take. */
    @Volatile private var strange = false
    @Volatile override var leveled = false

    override fun begin() {
        runtime.endLeftOver()
        dropFetched()
        part.deleteRecursively()
    }

    // ---- the program

    override fun fetch() = object : SoloistHost.Fetching {
        private val going = fetcher.Going()
        override fun run(said: (Float) -> Unit): SoloistTrouble? { program.parentFile!!.mkdirs(); return going.into(coming, said) }
        override fun stop() = going.stop()
    }

    override fun takeFetched(): SoloistTrouble? = try { look() } finally { dropFetched(); part.deleteRecursively() }
    override fun dropFetched() { coming.delete() }

    private fun look(): SoloistTrouble? {
        part.deleteRecursively()
        try { coming.inputStream().use { Unpack.tarGz(it, part) } } catch (_: Unpack.Refused) { return SoloistTrouble(Kind.NOT_SOLOIST) } catch (_: IOException) { return SoloistTrouble(Kind.NO_ROOM) }
        runtime.fetched.setReadOnly()
        val said = try { ask(LinuxRuntime.Program.FETCHED, listOf("--version")) } catch (e: IOException) { return SoloistTrouble(Kind.BLOCKED, SoloistText.refused(e)) }
        return when {
            said.ended.late -> SoloistTrouble(Kind.SILENT)
            said.ended.code == SoloistText.OLD -> SoloistTrouble(Kind.OLD)
            said.ended.code != 0 -> SoloistTrouble(Kind.ENDED, said.ended.code)
            SoloistText.version(said.text).number == null -> SoloistTrouble(Kind.NOT_SOLOIST)
            else -> { new.deleteRecursively(); if (part.renameTo(new)) null else SoloistTrouble(Kind.NO_ROOM) }
        }
    }

    override fun swap(): Boolean {
        if (!hasNew) return false
        program.deleteRecursively()
        strange = false
        return new.renameTo(program)
    }

    override fun version(): SoloistText.Version? =
        if (hasProgram) runCatching { ask(LinuxRuntime.Program.SOLOIST, listOf("--version")).text }.getOrNull()?.let(SoloistText::version) else null

    // ---- the key

    /** Through its own command's input, never as an argument; what the command says is not even looked at. */
    override fun saveKey(key: ByteArray): SoloistTrouble? {
        if (!hasProgram) return SoloistTrouble(Kind.GONE)
        val ended = try { ask(LinuxRuntime.Program.SOLOIST, listOf("setup-api-key", "--data-dir", runtime.data.path), key).ended } catch (e: IOException) { return SoloistTrouble(Kind.BLOCKED, SoloistText.refused(e)) }
        return if (ended.well) null else SoloistTrouble(Kind.KEY, if (ended.late) 0 else ended.code)
    }

    override fun erase(): Boolean {
        runtime.eraseAll()
        account = null; volume = -1; strange = false
        return !runtime.data.exists() && !hasProgram
    }

    private class Said(val ended: LinuxRuntime.Ended, val text: String)

    /** One of its commands that is over in a moment, [input] into it. */
    private fun ask(what: LinuxRuntime.Program, arguments: List<String>, input: ByteArray? = null): Said {
        val text = StringBuffer()
        if (!runs) prepare()
        val p = begin(what, arguments)
        return Said(LinuxRuntime.finish(p, COMMAND_S, input) { l -> if (input == null && text.length < MAX_TEXT) text.append(l).append('\n') }, text.toString())
    }

    /** Whatever Android refuses here, the rules hear of it: they know an [IOException] only. */
    private fun prepare() = try { runtime.prepare() } catch (e: IOException) { throw e } catch (e: Exception) { throw IOException(e) }

    private fun begin(what: LinuxRuntime.Program, arguments: List<String>): Process = try { runtime.start(what, arguments) } catch (e: IllegalStateException) { throw IOException(e) }

    // ---- running it

    private fun at(arguments: List<String>) = listOf("-n", named().also { name = it }, "-D", runtime.data.path) + arguments

    override fun play(): SoloistHost.Player {
        if (!hasProgram) throw IOException("gone")
        // (another one would play it no better: Siren's web player has the songs until the user tries again)
        if (strange) { strange = false; throw IOException("not a sound that Siren takes") }
        // (left behind when it was ended by force; the new one writes its own)
        File(runtime.data, PORT).delete()
        prepare()
        val told = Told()
        // (the pipe is there before the program looks for it)
        val voice = PipeVoice.open(app, runtime.pipe, runtime.ahead, told)
        // (as loud as it was: the program says so itself only once it plays)
        voice.setVolume(factor(volume))
        val p = try {
            begin(LinuxRuntime.Program.SOLOIST, at(listOf("-C", runtime.cache.path, "-z", CACHE_MB, "-w", "127.0.0.1:0", "-i", "${if (volume < 0) 100 else volume}",
                "--volume-passthrough") + SoloistText.leveling(leveled) + "-v"))
        } catch (e: IOException) { voice.release(); throw e }
        return Player(p, voice).also { player = it; told.of(it) }
    }

    /** Only the program itself can change its account, by a wait of its own; one that has none waits as it runs. */
    override fun pair(): SoloistHost.Program? {
        if (account != true) return null
        if (!hasProgram) throw IOException("gone")
        account = null
        prepare()
        return Program(begin(LinuxRuntime.Program.SOLOIST, at(listOf("-v", "--pair")))).also { it.announce.wait(true) }
    }

    private open inner class Program(private val process: Process) : SoloistHost.Program {
        val announce = Announce(connectName, tell)
        private val network = runtime.followNetwork()
        private var over = false
        init { runs = true; runCatching { process.outputStream.close() } }

        override val exit: Int? get() = if (process.isAlive) null else process.exitValue()
        override fun drain(): Int {
            runCatching { process.inputStream.bufferedReader().forEachLine(announce::heard) }
            return runCatching { process.waitFor() }.getOrDefault(-1)
        }
        override fun stop() = runtime.ask(process)

        /** Asked to, and made to when it does not. */
        protected fun end() {
            stop()
            if (!process.waitFor(END_S, TimeUnit.SECONDS)) process.destroyForcibly().waitFor(END_S, TimeUnit.SECONDS)
        }
        @Synchronized override fun close() {
            if (over) return
            over = true
            announce.close()
            end()
            runCatching(network::close)
            runs = false
        }
        /** Its sound is over, and it with it: the rules see it end. */
        fun broken() { thread(name = "siren-soloist-end", isDaemon = true) { end() } }
    }

    private inner class Player(process: Process, val voice: PipeVoice) : Program(process), SoloistHost.Player {
        override fun socket(said: (String) -> Unit, gone: () -> Unit): SoloistHost.Socket? {
            val port = runCatching { File(runtime.data, PORT).readText().trim().toInt() }.getOrNull()?.takeIf { it in 1..65535 } ?: return null
            return ControlSocket.open(port, { text -> faults.heard(text, account == true); said(text) }, gone)?.let { s -> object : SoloistHost.Socket by s { override fun send(text: String): Boolean { faults.sent(text); return s.send(text) } } }
        }
        // (the rules' own steps: 유선 무손실 leaves them out)
        override fun level(k: Float) { voice.fade(FadeCurve.SMOOTH, null, k, STEP_MS) }
        override fun volume(n: Int) { volume = n; voice.setVolume(factor(n)) }
        override fun account(there: Boolean) { account = there; announce.wait(!there) }
        override fun close() {
            // (silent at once; what it still writes goes on being taken, so that it can end)
            voice.setVolume(0f)
            super.close()
            voice.release()
        }
    }
    @Volatile private var player: Player? = null

    /** The voice's word, which may come before there is a player. */
    private inner class Told : PipeVoice.Told {
        private var player: Player? = null
        private var broken = false
        @Synchronized fun of(p: Player) { player = p; if (broken) p.broken() }
        @Synchronized override fun failed(why: String) { broken = true; player?.broken() }
        override fun unsupported(why: String) { strange = true; failed(why) }
    }

    // ---- for the report: steps and numbers, nothing of the songs, the account, the key or the network

    /** What it answered with an error, and to what: the kind only. */
    private class Faults {
        private val last = ArrayDeque<String>()
        private var command = "nothing"
        private var count = 0
        @Synchronized fun sent(text: String) { command = runCatching { JSONObject(text).optString("command") }.getOrDefault("?") }
        @Synchronized fun heard(text: String, account: Boolean) {
            if (ERROR !in text) return
            val o = runCatching { JSONObject(text) }.getOrNull()?.takeIf { it.optString("type") == "error" } ?: return
            count++
            last += (if (o.optString("message").contains("authentication", true)) "needs an account" else "other") + " after $command, " + if (account) "signed in" else "not signed in"
            if (last.size > 5) last.removeFirst()
        }
        @Synchronized fun line() = if (count == 0) "none" else "$count, last: ${last.joinToString("; ")}"
        private companion object { const val ERROR = "\"error\"" }
    }
    private val faults = Faults()

    /** How much of what came was heard since the song began or was sought, in ms; null: nobody plays. */
    val heardMs: Long? get() = player?.voice?.takeIf { it.came() != null }?.heardMs()

    fun report(): String {
        val came = player?.voice?.came()
        return (if (came == null || came.rate == 0u) "sound: none came" else
            "sound: ${came.rate} Hz, ${came.frames.toLong() / came.rate.toLong()} s came, breaks ${came.gaps}, told ${came.aheadUs.toLong() / 1000} ms ahead") +
            "; its volume ${if (volume < 0) "not known" else "$volume"}; errors: ${faults.line()}; announced: ${player?.announce?.how ?: "no"}"
    }

    companion object {
        private const val PORT = "ws.port"
        /** There while it runs only. */
        private val RUNNING = setOf(PORT, "ws.addr", "soloist.pid")
        private const val CACHE_MB = "300"
        private const val COMMAND_S = 20L
        /** Siren's own end, when nobody uses it, is five seconds away then ([com.oneuibook.siren.next.rest.Dormant]). */
        private const val END_S = 3L
        private const val MAX_TEXT = 20_000
        /** [SoloistLevel]'s steps. */
        private const val STEP_MS = 16

        /** Spotify's volume bar as a factor for the samples, by the law of Siren's own bar: 100 leaves them as they are, and so does one not known yet. */
        internal fun factor(n: Int): Float = if (n !in 0..99) 1f else (n / 100f).let { it * it }
    }
}

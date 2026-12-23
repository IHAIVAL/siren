package com.oneuibook.siren.next.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.desktop.ffi.Leash
import com.oneuibook.siren.next.desktop.ffi.OutputFormat
import com.oneuibook.siren.next.desktop.ffi.Signature
import com.oneuibook.siren.next.desktop.ffi.fadePrograms
import com.oneuibook.siren.next.desktop.ffi.outputFormat
import com.oneuibook.siren.next.desktop.ffi.signatureOf
import com.oneuibook.siren.next.spotify.ApiError
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.WebSocket
import java.nio.charset.Charset
import java.time.LocalDate
import java.util.concurrent.CompletionStage
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.concurrent.thread

/** What the check asks of Windows. */
interface SoloistWindows {
    /** Ends the program [pid] when closed, or when Siren ends in whatever way. */
    fun hold(pid: Long): AutoCloseable
    fun signature(f: File): Signature
    fun fade(pids: List<Long>, times: Int, ms: Int, stepMs: Int): Int
    fun output(): OutputFormat?
    fun system(): String

    object Real : SoloistWindows {
        override fun hold(pid: Long): AutoCloseable = Leash.hold(pid.toUInt())
        override fun signature(f: File) = signatureOf(f.path)
        override fun fade(pids: List<Long>, times: Int, ms: Int, stepMs: Int) = fadePrograms(pids.map { it.toUInt() }, times.toUInt(), ms.toUInt(), stepMs.toUInt()).toInt()
        override fun output() = outputFormat()
        override fun system() = Pc.system()
    }
}

/** How long the check waits for things, in ms. */
class SoloistTimes(val command: Long = 20_000, val start: Long = 20_000, val pair: Long = 180_000, val quality: Long = 30_000, val sounds: Long = 10_000,
    val end: Long = 25_000, val before: Long = 15_000, val fade: Int = 2_000, val step: Int = 40, val volumes: Long = 20_000, val answer: Long = 5_000)

/**
 * Whether Spotify's own Soloist works on this PC and brings lossless (docs/SOLOIST_PLAN.md stage S0): what the page
 * [SoloistPage] does, one step after the other, on a thread of its own. Nothing here touches how Siren plays. [root] holds
 * all of it and [erase] takes it away; Soloist runs as it is, with documented arguments only, and never longer than Siren.
 * The user's key goes from [saveKey] into Soloist's own command once and is kept nowhere here; what Soloist writes is read
 * line by line and dropped. Only [results] is told, see [SoloistResults].
 */
class SoloistCheck(val root: File, private val signedIn: () -> Boolean, private val api: (method: String, path: String, json: String?) -> JSONObject,
    private val windows: SoloistWindows = SoloistWindows.Real, private val times: SoloistTimes = SoloistTimes(),
    private val command: (File) -> List<String> = { listOf(it.path) }) : AutoCloseable {
    enum class Step { FILE, KEY, START, PAIR, LOSSLESS, WEB, FADE_WINDOWS, FADE_SOLOIST, EXCLUSIVE, PASSTHROUGH, SLEEP, WIFI, ERASE }
    /** What a step needs first. */
    enum class Need { FILE, KEY, START, PAIR, SONG, LONGER_SONG, SIREN_SIGNED_IN }

    private val bin = File(root, "bin")
    private val data = File(root, "data")
    private val cache = File(root, "cache")
    private val saved = File(root, "report.txt")
    private val steps = Executors.newSingleThreadExecutor { r -> Thread(r, "siren-soloist").apply { isDaemon = true } }

    var results by mutableStateOf(SoloistResults())
        internal set
    /** What it is doing now, or null. */
    var busy by mutableStateOf<Step?>(null)
        private set
    /** Why the last step was not begun. */
    var need by mutableStateOf<Pair<Step, Need>?>(null)
        private set
    var running by mutableStateOf(false)
        private set
    /** The program is there from this time or an earlier one. */
    var hasFile by mutableStateOf(SoloistZip.program(bin) != null)
        private set
    var hasKey by mutableStateOf(File(data.path).list()?.isNotEmpty() == true)
        private set
    /** What Soloist wrote last, for the screen alone while something failed: not saved, not copied. */
    val lines = CopyOnWriteArrayList<String>()
    @Volatile private var run: Run? = null
    @Volatile private var halt = false

    init { if (saved.isFile) runCatching { File(root, "report-before.txt").let { it.delete(); saved.renameTo(it) } } }

    private fun note(change: (SoloistResults) -> SoloistResults) = synchronized(this) {
        results = change(results)
        runCatching { if (root.isDirectory) saved.writeText(results.text()) }
        Unit
    }

    private fun step(s: Step, job: () -> Unit) {
        if (busy != null) return
        busy = s; need = null; halt = false
        steps.execute {
            // (what a failure says may name a path or an address: the step's own result is all there is of it)
            try { job() } catch (_: Exception) {} finally { busy = null }
        }
    }

    private fun lacks(s: Step, n: Need) { need = s to n }

    /** True as soon as [done]; false after [ms], or when the user stops it or the program ends. */
    private fun wait(ms: Long, of: Run? = run, done: () -> Boolean): Boolean {
        val until = System.nanoTime() + ms * 1_000_000
        while (true) {
            if (done()) return true
            if (halt || System.nanoTime() > until || of != null && !of.alive) return false
            Thread.sleep(POLL_MS)
        }
    }

    // ---- 1–3: the file, and what it says without a key

    fun take(zip: File) = step(Step.FILE) {
        stopNow()
        root.mkdirs()
        val out = windows.output()
        note { SoloistResults(windows = windows.system(), outRate = out?.rate?.toInt(), outChannels = out?.channels?.toInt(), outSample = out?.sample, keyExit = it.keyExit, keyLines = it.keyLines, keyInFiles = it.keyInFiles) }
        val exe = try { SoloistZip.unpack(zip, bin) } catch (e: SoloistZip.Refused) {
            hasFile = false
            note { it.copy(zipRefused = e.why) }
            return@step
        }
        carryMark(zip, exe)
        note { it.copy(zipSha = SoloistZip.sha256(zip)) }
        look(exe)
    }

    private fun look(exe: File) {
        val sha = runCatching { SoloistZip.sha256(exe) }.getOrNull()
        note { it.copy(exeSha = sha ?: "gone", exeGone = sha == null) }
        val sign = runCatching { windows.signature(exe) }.getOrNull()
        note { it.copy(signature = sign?.code?.toLong(), signer = sign?.signer) }
        val version = ask(exe, "--version")
        val read = SoloistText.version(version.text)
        note { it.copy(version = version, number = read.number, built = read.built?.toString(), daysLeft = read.daysLeft(LocalDate.now())) }
        val help = ask(exe, "--help")
        // (an antivirus may take it away as it starts)
        hasFile = exe.isFile
        note { it.copy(help = help, exeGone = !hasFile) }
    }

    /** Windows' note that the zip came from the internet goes on the program too, as when Explorer unpacks it. */
    private fun carryMark(zip: File, exe: File) {
        if (Pc.windows) runCatching { File(exe.path + MARK).writeBytes(File(zip.path + MARK).readBytes()) }
    }

    /** One of its commands that needs neither key nor account. */
    private fun ask(exe: File, argument: String): SoloistSaid {
        val p = try { begin(exe, listOf(argument)) } catch (e: IOException) { return SoloistSaid(refused = SoloistText.refused(e)) }
        return p.use { SoloistSaid(it.end(times.command, null), text = it.told()) }
    }

    /** A running command of Soloist's, tied to Siren; its output only in memory. */
    private inner class Short(val process: Process, private val hold: AutoCloseable) : AutoCloseable {
        private val text = StringBuilder()
        @Volatile var count = 0
        private val reader = thread(name = "siren-soloist-out", isDaemon = true) {
            runCatching { process.inputStream.bufferedReader(OUTPUT).forEachLine { l -> count++; synchronized(text) { if (text.length < MAX_TEXT) text.appendLine(l) } } }
        }

        /** Its exit code when it ends within [ms], else null. [input] goes in first. */
        fun end(ms: Long, input: ByteArray?): Int? {
            runCatching { process.outputStream.use { o -> input?.let(o::write) } }
            if (!process.waitFor(ms, TimeUnit.MILLISECONDS)) return null
            reader.join(1000)
            return process.exitValue()
        }
        fun told(): String = synchronized(text) { text.toString().trim() }
        override fun close() { process.destroyForcibly(); hold.close() }
    }

    private fun begin(exe: File, arguments: List<String>): Short {
        val p = started(exe, arguments)
        val hold = try { windows.hold(p.pid()) } catch (e: Exception) {
            // (a command is over in a moment, sometimes before it could be tied)
            if (p.waitFor(200, TimeUnit.MILLISECONDS)) AutoCloseable {} else { p.destroyForcibly(); throw IOException(e) }
        }
        return Short(p, hold)
    }

    // (Java gives a program of a windowed app no window of its own)
    private fun started(exe: File, arguments: List<String>): Process =
        ProcessBuilder(command(exe) + arguments).directory(exe.parentFile).redirectErrorStream(true).start()

    // ---- 4: the key

    /** [key] into Soloist's own store, once; false: it cannot be a key. Nothing of it stays here. */
    fun saveKey(key: String): Boolean {
        val exe = SoloistZip.program(bin)
        if (exe == null) { lacks(Step.KEY, Need.FILE); return true }
        if (key.length !in 1..4096 || key.any { it !in '!'..'~' }) return false
        val bytes = (key + "\n").toByteArray(Charsets.US_ASCII)
        step(Step.KEY) {
            stopNow()
            data.mkdirs()
            try {
                val p = try { begin(exe, listOf("setup-api-key", "--data-dir", data.path)) } catch (e: IOException) {
                    note { it.copy(keyExit = null, keyRefused = SoloistText.refused(e)) }
                    return@step
                }
                p.use {
                    val exit = it.end(times.command, bytes)
                    // (its words are neither shown nor kept: they are about the key)
                    note { r -> r.copy(keyExit = exit, keyRefused = null, keyLines = it.count, keyInFiles = null) }
                    hasKey = exit == 0
                    if (exit == 0) note { r -> r.copy(keyInFiles = holds(data, bytes.copyOf(bytes.size - 1))) }
                }
            } finally { bytes.fill(0) }
        }
        return true
    }

    /** Whether a file under [dir] has [what] in it as it is. */
    private fun holds(dir: File, what: ByteArray): Boolean = dir.walkTopDown().filter { it.isFile && it.length() in what.size..MAX_LOOK }.any { f ->
        val all = runCatching { f.readBytes() }.getOrNull() ?: return@any false
        (0..all.size - what.size).any { at -> what.indices.all { all[at + it] == what[it] } }
    }

    // ---- 5, 6: running, and the user's account

    /** Soloist as a player, its socket and what was heard from it. */
    private inner class Run(val process: Process, val hold: AutoCloseable, val way: SoloistWay) {
        val began = System.nanoTime()
        val alive get() = process.isAlive
        @Volatile var socket: SoloistSocket? = null
        @Volatile var signedIn: Boolean? = null
        /** The last full answer, and how many came. */
        @Volatile var now: SoloistSays.Playback? = null
        @Volatile var answers = 0
        @Volatile var status: String? = null
        val volumes = CopyOnWriteArrayList<Int>()
        fun ms() = (System.nanoTime() - began) / 1_000_000

        fun hears(e: SoloistSays) {
            when (e) {
                is SoloistSays.Auth -> signedIn = e.loggedIn
                is SoloistSays.Playback -> { now = e; status = e.status; answers++; signedIn = true }
                is SoloistSays.Status -> status = e.status
                is SoloistSays.Volume -> volumes += e.volume
                is SoloistSays.Song -> now = now?.copy(uri = e.uri, durationMs = e.durationMs, tier = null, bits = null)
                else -> {}
            }
        }

        /** Asks for its whole state; null: no answer. */
        fun state(): SoloistSays.Playback? {
            val had = answers
            return if (socket?.send("get_state") == true && wait(times.answer, this) { answers > had }) now else null
        }

        fun end() { socket?.close(); process.destroy(); if (!process.waitFor(3, TimeUnit.SECONDS)) process.destroyForcibly().waitFor(5, TimeUnit.SECONDS); runCatching { hold.close() } }
    }

    private fun starts(change: (SoloistStart) -> SoloistStart) = note { it.copy(starts = it.starts.dropLast(1) + change(it.starts.last())) }

    fun start() {
        when {
            !hasFile -> lacks(Step.START, Need.FILE)
            !hasKey -> lacks(Step.START, Need.KEY)
            else -> step(Step.START) { if (launch(SoloistWay.NORMAL)) pairNow() }
        }
    }

    /** Starts it [way] and waits for its first answer. */
    private fun launch(way: SoloistWay): Boolean {
        stopNow()
        lines.clear()
        // (left behind when it was ended by force; the new one writes its own)
        val port = File(data, "ws.port")
        port.delete()
        note { it.copy(starts = it.starts + SoloistStart(way)) }
        val exe = SoloistZip.program(bin) ?: return false.also { hasFile = false }
        cache.mkdirs()
        val p = try {
            started(exe, listOf("-n", DEVICE, "--ws", "127.0.0.1:0", "--data-dir", data.path, "--cache-dir", cache.path, "--cache-size", "500", "--initial-volume", "100", "--verbose") + listOfNotNull(way.argument))
        } catch (e: IOException) { starts { it.copy(refused = SoloistText.refused(e)) }; return false }
        val hold = try { windows.hold(p.pid()) } catch (_: Exception) {
            if (p.isAlive) { p.destroyForcibly(); starts { it.copy(unheld = true) }; return false }
            AutoCloseable {}
        }
        val r = Run(p, hold, way)
        run = r
        running = true
        thread(name = "siren-soloist-out", isDaemon = true) { listen(r) }
        val answered = wait(times.start, r) {
            if (r.socket == null) runCatching { port.readText().trim().toInt() }.getOrNull()?.takeIf { it in 1..65535 }?.let { n ->
                if (results.last?.portMs == null) starts { it.copy(portMs = r.ms()) }
                r.socket = SoloistSocket.open(n) { SoloistSays.read(it)?.let(r::hears) }
            }
            r.signedIn != null
        }
        if (answered) starts { it.copy(answeredMs = r.ms(), signedInAtOnce = r.signedIn == true) }
        else if (!r.alive) r.process.waitFor(1, TimeUnit.SECONDS)
        return answered
    }

    /** Its output as it comes: the last lines for the screen, the sound's figures for the report, the rest dropped. */
    private fun listen(r: Run) {
        runCatching {
            r.process.inputStream.bufferedReader(OUTPUT).forEachLine { l ->
                if (lines.size >= MAX_LINES) lines.removeAt(0)
                lines += l.take(MAX_LINE)
                val f = SoloistText.format(l)
                synchronized(this) { if (run === r && results.starts.isNotEmpty()) results = results.copy(starts = results.starts.dropLast(1) + results.starts.last().let { s ->
                    s.copy(lines = s.lines + 1, formats = if (f == null || f in s.formats || s.formats.size >= MAX_FORMATS) s.formats else s.formats + f) }) }
            }
        }
        val exit = runCatching { r.process.waitFor() }.getOrNull()
        if (run === r) { starts { it.copy(exit = exit) }; running = false }
    }

    private fun pairNow() {
        val r = run ?: return
        busy = Step.PAIR
        if (r.signedIn == true) return
        val from = System.nanoTime()
        if (wait(times.pair, r) { r.signedIn == true }) starts { it.copy(pairedMs = r.ms()) }
        note { it.copy(pairWaitedMs = (System.nanoTime() - from) / 1_000_000) }
    }

    /** Waits for the account once more. */
    fun pair() = with(Step.PAIR, signedIn = false) { pairNow() }

    /** [job] with Soloist running, and an account in it if [signedIn]. */
    private fun with(s: Step, signedIn: Boolean = true, job: (Run) -> Unit) {
        val r = run
        when {
            r == null || !r.alive -> lacks(s, Need.START)
            signedIn && r.signedIn != true -> lacks(s, Need.PAIR)
            else -> step(s) { job(r) }
        }
    }

    /** What plays there now, or null after saying that a song is needed. */
    private fun playing(s: Step, r: Run): SoloistSays.Playback? = r.state()?.takeIf { it.status == "playing" } ?: null.also { lacks(s, Need.SONG) }

    // ---- 7: lossless

    /** What Soloist says of the sound's quality for a while; not lossless is an answer too. */
    fun quality() = with(Step.LOSSLESS) { r ->
        playing(Step.LOSSLESS, r) ?: return@with
        val from = System.nanoTime()
        fun at() = (System.nanoTime() - from) / 1_000_000
        val seen = ArrayList<SoloistQuality>()
        var played = 0L; var lastAt = 0L; var askAt = 0L
        note { it.copy(qualities = emptyList(), playedMs = 0) }
        wait(times.quality, r) {
            if (at() >= askAt) { r.socket?.send("get_state"); askAt = at() + 2000 }
            if (r.status == "playing") played += at() - lastAt
            lastAt = at()
            r.now?.let { n -> if (n.tier != null && seen.lastOrNull().let { it == null || it.tier != n.tier || it.bits != n.bits } && seen.size < MAX_QUALITIES) seen += SoloistQuality(at(), n.tier, n.bits) }
            false
        }
        note { it.copy(qualities = seen.toList(), playedMs = played) }
    }

    // ---- 8: Spotify's Web API, as Siren would have it play there

    fun webApi() {
        if (!signedIn()) { lacks(Step.WEB, Need.SIREN_SIGNED_IN); return }
        with(Step.WEB) { r ->
            val song = playing(Step.WEB, r) ?: return@with
            val uri = song.uri
            if (uri == null || song.durationMs < times.before * 2) { lacks(Step.WEB, Need.LONGER_SONG); return@with }
            var w = SoloistWebApi()
            fun told(n: SoloistWebApi) { w = n; note { it.copy(web = n) } }
            val list = try { api("GET", "/me/player/devices", null).optJSONArray("devices") ?: JSONArray() } catch (e: Exception) { told(w.copy(listCode = (e as? ApiError)?.code)); return@with }
            val d = (0 until list.length()).mapNotNull { list.optJSONObject(it) }.firstOrNull { it.optString("name") == DEVICE }
            told(w.copy(listCode = 200, found = d != null, type = d?.optString("type")?.lowercase()?.let { if (it in TYPES) it else "other" }, volume = d?.optBoolean("supports_volume")))
            val id = d?.optString("id")?.takeIf { id -> id.isNotEmpty() && id.all { it.isLetterOrDigit() } } ?: return@with
            val body = JSONObject().put("uris", JSONArray().put(uri)).put("position_ms", song.durationMs - times.before)
            try { api("PUT", "/me/player/play?device_id=$id", body.toString()) } catch (e: Exception) { told(w.copy(playCode = (e as? ApiError)?.code ?: 0)); return@with }
            told(w.copy(playCode = 200))
            val from = System.nanoTime()
            fun at() = (System.nanoTime() - from) / 1_000_000
            // (the song before may still be told of for a moment)
            Thread.sleep(minOf(1000, times.sounds / 4))
            if (!wait(times.sounds, r) { r.state()?.status == "playing" }) return@with
            told(w.copy(soundedMs = at()))
            // The song has 15 s left: what is there well after its end?
            val there = r.now?.uri
            wait(times.end - at(), r) { false }
            val then = r.state() ?: return@with
            told(w.copy(end = if (then.status != "playing") SoloistEnd.STOPPED else if (then.uri != there) SoloistEnd.WENT_ON else SoloistEnd.STILL_PLAYING))
        }
    }

    // ---- 9: down and up again

    private fun byWindows(r: Run): SoloistFade = try {
        SoloistFade(sounds = windows.fade((listOf(r.process.toHandle()) + r.process.descendants().toList()).map { it.pid() }, 2, times.fade, WINDOWS_STEP_MS))
    } catch (_: Exception) { SoloistFade(failed = true) }

    fun fadeWindows() = with(Step.FADE_WINDOWS) { r ->
        playing(Step.FADE_WINDOWS, r) ?: return@with
        val f = byWindows(r)
        note { it.copy(fadeWindows = f) }
    }

    /** By Soloist's own volume, two at a time, from where the user has it (never louder than that). */
    fun fadeSoloist() = with(Step.FADE_SOLOIST) { r ->
        val from = playing(Step.FADE_SOLOIST, r)?.let { it.volume ?: 100 } ?: return@with
        val before = r.volumes.size
        var sent = 0; var ok = true
        fun to(v: Int) { if (r.socket?.send("set_volume", "volume", v) == true) sent++ else ok = false; Thread.sleep(times.step.toLong()) }
        try {
            repeat(2) {
                for (v in from downTo 0 step 2) if (ok && !halt) to(v)
                for (v in 0..from step 2) if (ok && !halt) to(v)
            }
        } finally { to(from) }
        Thread.sleep(minOf(1000, times.answer / 4))
        val came = r.volumes.drop(before)
        note { it.copy(fadeSoloist = SoloistFade(failed = !ok, from = from, sent = sent, steps = came.distinct().size)) }
    }

    // ---- 10: more

    /** Starts it anew [way]; the user then plays a song and goes on with [listenExclusive] or [countVolumes]. */
    fun restart(way: SoloistWay) {
        val s = when (way) { SoloistWay.EXCLUSIVE -> Step.EXCLUSIVE; SoloistWay.PASSTHROUGH -> Step.PASSTHROUGH; else -> Step.START }
        if (!hasFile || !hasKey) { lacks(s, if (hasFile) Need.KEY else Need.FILE); return }
        step(s) { if (launch(way)) pairNow() }
    }
    val way: SoloistWay? get() = if (running) results.last?.way else null

    fun listenExclusive() = with(Step.EXCLUSIVE) { r ->
        val st = r.state()?.status
        note { it.copy(exclusiveStatus = st ?: "unknown") }
        if (st != "playing") { lacks(Step.EXCLUSIVE, Need.SONG); return@with }
        val f = byWindows(r)
        note { it.copy(exclusiveFade = f) }
    }

    /** Meanwhile the user moves the volume in Spotify's app. */
    fun countVolumes() = with(Step.PASSTHROUGH) { r ->
        playing(Step.PASSTHROUGH, r) ?: return@with
        val before = r.volumes.size
        wait(times.volumes, r) { false }
        note { it.copy(passVolumes = r.volumes.drop(before).distinct().size) }
    }

    /** After the PC slept, or was without a network: is it all still there? */
    fun stillThere(sleep: Boolean) {
        val s = if (sleep) Step.SLEEP else Step.WIFI
        val r = run
        if (r == null || results.starts.isEmpty()) { lacks(s, Need.START); return }
        step(s) {
            val st = if (r.alive) r.state() else null
            val a = SoloistAlive(st != null, st != null && r.signedIn == true, st?.status)
            note { if (sleep) it.copy(afterSleep = a) else it.copy(afterWifi = a) }
        }
    }

    // ---- what the user saw and heard

    fun firewall(a: SoloistAnswer) = note { it.copy(firewall = a) }
    fun heardWindows(a: SoloistAnswer) = note { it.copy(fadeWindows = it.fadeWindows?.copy(answer = a)) }
    fun heardSoloist(a: SoloistAnswer) = note { it.copy(fadeSoloist = it.fadeSoloist?.copy(answer = a)) }
    fun heardExclusive(a: SoloistAnswer) = note { it.copy(exclusiveHeard = a) }
    fun heardExclusiveFade(a: SoloistAnswer) = note { it.copy(exclusiveFade = it.exclusiveFade?.copy(answer = a)) }
    fun heardPass(a: SoloistAnswer) = note { it.copy(passHeard = a) }

    // ---- the end

    private fun stopNow() {
        val r = run ?: return
        // (from here on its end is ours, not its own)
        run = null
        running = false
        r.end()
    }

    /** Ends Soloist, and what is being waited for. */
    fun stop() { halt = true; steps.execute { stopNow() } }

    /** Ends Soloist and takes away all that is here: the program, the key, the account's session, the cache, the report. */
    fun erase() {
        halt = true
        steps.execute {
            busy = Step.ERASE
            stopNow()
            lines.clear()
            // (Windows lets a program's files go a moment after it has ended)
            for (i in 1..10) { if (root.deleteRecursively() || !root.exists()) break; Thread.sleep(300) }
            hasFile = SoloistZip.program(bin) != null
            hasKey = data.list()?.isNotEmpty() == true
            synchronized(this) { results = SoloistResults() }
            need = null
            busy = null
        }
    }

    override fun close() { halt = true; steps.shutdown(); stopNow() }

    companion object {
        /** Not "Siren…": the app takes such a device for one of its own and hides it. */
        const val DEVICE = "Soloist test"
        private const val MARK = ":Zone.Identifier"
        private const val POLL_MS = 50L
        private const val WINDOWS_STEP_MS = 20
        private const val MAX_TEXT = 20_000
        private const val MAX_LINES = 120
        private const val MAX_LINE = 300
        private const val MAX_FORMATS = 16
        private const val MAX_QUALITIES = 16
        private const val MAX_LOOK = 64L shl 20
        /** Spotify's kinds of device. */
        private val TYPES = setOf("computer", "smartphone", "tablet", "speaker", "tv", "avr", "stb", "audiodongle", "gameconsole", "castvideo", "castaudio", "automobile", "smartwatch", "chromebook", "unknown")
        private val OUTPUT: Charset = Charsets.UTF_8
    }
}

/** Soloist's WebSocket on this computer; the port is known to nobody else. */
class SoloistSocket private constructor(private val client: HttpClient, private val socket: WebSocket) : AutoCloseable {
    /** False: it is gone. */
    @Synchronized fun send(command: String, name: String? = null, value: Int = 0): Boolean = try {
        val o = JSONObject().put("type", "command").put("command", command)
        if (name != null) o.put(name, value)
        socket.sendText(o.toString(), true).get(2, TimeUnit.SECONDS)
        true
    } catch (_: Exception) { false }

    override fun close() { socket.abort(); client.shutdownNow() }

    companion object {
        private const val MAX_MESSAGE = 4 shl 20

        /** null: nobody answers there (yet). [said] gets each message. */
        fun open(port: Int, said: (String) -> Unit): SoloistSocket? {
            // (never through the system's proxy: it is this computer)
            val client = HttpClient.newBuilder().proxy(HttpClient.Builder.NO_PROXY).connectTimeout(java.time.Duration.ofSeconds(2)).build()
            return try {
                val s = client.newWebSocketBuilder().buildAsync(URI("ws://127.0.0.1:$port/"), object : WebSocket.Listener {
                    private val part = StringBuilder()
                    override fun onText(webSocket: WebSocket, text: CharSequence, last: Boolean): CompletionStage<*>? {
                        if (part.length + text.length <= MAX_MESSAGE) part.append(text)
                        if (last) { val all = part.toString(); part.setLength(0); runCatching { said(all) } }
                        webSocket.request(1)
                        return null
                    }
                }).get(3, TimeUnit.SECONDS)
                SoloistSocket(client, s)
            } catch (_: TimeoutException) { client.shutdownNow(); null } catch (_: java.util.concurrent.ExecutionException) { client.shutdownNow(); null }
        }
    }
}

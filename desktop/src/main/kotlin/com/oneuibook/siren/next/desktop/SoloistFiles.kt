package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.desktop.ffi.Leash
import com.oneuibook.siren.next.desktop.ffi.ProgramVolume
import com.oneuibook.siren.next.desktop.ffi.Signature
import com.oneuibook.siren.next.desktop.ffi.signatureOf
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** What Soloist needs of Windows. */
interface SoloistWindows {
    /** Ends the program [pid] when closed, or when Siren ends in whatever way. */
    fun hold(pid: Long): AutoCloseable
    fun signature(f: File): Signature
    /** The sound of the programs [pids] in Windows' mixer. */
    fun volume(pids: List<Long>): Volume

    interface Volume : AutoCloseable {
        fun set(level: Float)
        /** While it plays: a sound it begins is as loud as the last [set]. */
        fun watch(on: Boolean)
    }

    object Real : SoloistWindows {
        override fun hold(pid: Long): AutoCloseable = Leash.hold(pid.toUInt())
        override fun signature(f: File) = signatureOf(f.path)
        override fun volume(pids: List<Long>): Volume = object : Volume {
            private val of = ProgramVolume.of(pids.map { it.toUInt() })
            // (what comes a moment after the end has nothing to turn)
            private var open = true
            @Synchronized override fun set(level: Float) { if (open) of.set(level) }
            @Synchronized override fun watch(on: Boolean) { if (open) of.watch(on) }
            @Synchronized override fun close() { if (open) { open = false; of.close() } }
        }
    }
}

/** Why Soloist does not run; [number]: Windows' own, or the program's exit code. */
data class SoloistTrouble(val kind: Kind, val number: Int = 0) {
    enum class Kind {
        /** The zip is the one for Linux or the Mac; is not Soloist's, or not a safe one; or is not signed by Spotify. */
        OTHER_SYSTEM, NOT_SOLOIST, NOT_SPOTIFYS,
        /** The program is past its 90 days. */
        OLD,
        /** Windows would not start it; or it was gone once it was unpacked. */
        BLOCKED, GONE,
        /** It ended by itself; does not answer; its socket broke. */
        ENDED, SILENT, CUT,
        /** It would not take the key. */
        KEY,
    }
}

/**
 * The user's own Soloist on this PC, all of it under [root]: the program they got from Spotify and handed over as a zip, their
 * key (in Soloist's own store, nowhere else) and its session. Nothing is fetched here, and the program is run as it is, with
 * documented arguments only. Everything waits for files or programs: on one thread, not the window's.
 */
class SoloistFiles(val root: File, val windows: SoloistWindows = SoloistWindows.Real, private val commandMs: Long = 20_000,
                   private val command: (File) -> List<String> = { listOf(it.path) }) {
    private val bin = File(root, "bin")
    /** An unpacked zip on its way, and one that was looked at and waits to take [bin]'s place. */
    private val part = File(root, "bin.part")
    private val new = File(root, "bin.new")
    val data = File(root, "data")
    private val cache = File(root, "cache")

    val program: File? get() = SoloistZip.program(bin)
    val hasNew: Boolean get() = SoloistZip.program(new) != null
    val hasKey: Boolean get() = data.list().orEmpty().any { it !in RUNNING }

    /** What the check of 0.6.1 to 0.7.1 left in [old] is this one's: the program, the key, the pairing. */
    fun takeOver(old: File) {
        if (!old.isDirectory || root.exists()) return
        if (old.renameTo(root)) for (f in listOf("report.txt", "report-before.txt")) File(root, f).delete()
    }

    // ---- the program

    /** Unpacks [zip] and looks at it; it waits for [swap] then. What is there runs on. */
    fun take(zip: File): SoloistTrouble? {
        val exe = try { SoloistZip.unpack(zip, part) } catch (e: SoloistZip.Refused) {
            return SoloistTrouble(if (e.why == SoloistZip.Why.NOT_FOR_WINDOWS) SoloistTrouble.Kind.OTHER_SYSTEM else SoloistTrouble.Kind.NOT_SOLOIST)
        } catch (_: IOException) { return SoloistTrouble(SoloistTrouble.Kind.GONE) }
        val wrong = look(zip, exe)
        if (wrong == null) { new.deleteRecursively(); if (moved(part, new)) return null }
        part.deleteRecursively()
        return wrong ?: SoloistTrouble(SoloistTrouble.Kind.GONE)
    }

    private fun look(zip: File, exe: File): SoloistTrouble? {
        // (Windows' note that the zip came from the internet goes on the program too, as when Explorer unpacks it)
        if (Pc.windows) runCatching { File(exe.path + MARK).writeBytes(File(zip.path + MARK).readBytes()) }
        val sign = runCatching { windows.signature(exe) }.getOrNull()
        if (!exe.isFile) return SoloistTrouble(SoloistTrouble.Kind.GONE)
        if (sign?.code != 0u || sign.signer?.startsWith("Spotify") != true) return SoloistTrouble(SoloistTrouble.Kind.NOT_SPOTIFYS)
        val said = try { ask(exe, listOf("--version")) } catch (e: IOException) { return SoloistTrouble(SoloistTrouble.Kind.BLOCKED, SoloistText.refused(e)) }
        return when {
            // (an antivirus may take it away as it starts)
            !exe.isFile -> SoloistTrouble(SoloistTrouble.Kind.GONE)
            said.exit == OLD -> SoloistTrouble(SoloistTrouble.Kind.OLD)
            said.exit == null -> SoloistTrouble(SoloistTrouble.Kind.SILENT)
            said.exit != 0 -> SoloistTrouble(SoloistTrouble.Kind.ENDED, said.exit)
            else -> null
        }
    }

    /** The program taken last is the one from now on; none may run. */
    fun swap(): Boolean {
        if (!hasNew) return false
        for (i in 1..TRIES) { if (bin.deleteRecursively() || !bin.exists()) break; Thread.sleep(TRY_MS) }
        return moved(new, bin)
    }

    // (Windows lets a program's files go a moment after it has ended)
    private fun moved(from: File, to: File): Boolean {
        for (i in 1..TRIES) { if (from.renameTo(to)) return true; Thread.sleep(TRY_MS) }
        return false
    }

    /** What the program says it is; null: there is none, or it says nothing. */
    fun version(): SoloistText.Version? = program?.let { exe -> runCatching { ask(exe, listOf("--version")).text }.getOrNull()?.let(SoloistText::version) }

    // ---- the key

    /** [key] into Soloist's own store, once, through its own command's input: nothing of it stays here, nor what the command says. No program may run. */
    fun saveKey(key: ByteArray): SoloistTrouble? {
        data.mkdirs()
        val exe = program ?: return SoloistTrouble(SoloistTrouble.Kind.GONE)
        val exit = try { ask(exe, listOf("setup-api-key", "--data-dir", data.path), key).exit } catch (e: IOException) { return SoloistTrouble(SoloistTrouble.Kind.BLOCKED, SoloistText.refused(e)) }
        return if (exit == 0) null else SoloistTrouble(SoloistTrouble.Kind.KEY, exit ?: 0)
    }

    /** Takes away all that is here: the program, the key, the account's session, the cache. No program may run. */
    fun erase(): Boolean {
        for (i in 1..TRIES) { if (root.deleteRecursively() || !root.exists()) return true; Thread.sleep(TRY_MS) }
        return false
    }

    // ---- running it

    private class Said(val exit: Int?, val text: String)

    /** One of its commands that is over in a moment, [input] into it; exit null: it was not. Throws when Windows does not start it. */
    private fun ask(exe: File, arguments: List<String>, input: ByteArray? = null): Said = begin(exe, arguments).use { p ->
        val text = StringBuilder()
        val reader = thread(name = "siren-soloist-out", isDaemon = true) {
            runCatching { p.process.inputStream.bufferedReader().forEachLine { l -> if (input == null) synchronized(text) { if (text.length < MAX_TEXT) text.appendLine(l) } } }
        }
        runCatching { p.process.outputStream.use { o -> input?.let(o::write) } }
        if (!p.process.waitFor(commandMs, TimeUnit.MILLISECONDS)) return Said(null, "")
        reader.join(1000)
        Said(p.process.exitValue(), synchronized(text) { text.toString() })
    }

    /** A program of Soloist's, tied to Siren. */
    class Program(val process: Process, private val hold: AutoCloseable) : AutoCloseable {
        /** Reads what it writes until it ends, so that it can go on, and keeps none of it. */
        fun drop() { runCatching { process.inputStream.use { i -> val part = ByteArray(1 shl 12); while (i.read(part) >= 0) Unit } } }

        override fun close() {
            process.destroy()
            if (!process.waitFor(3, TimeUnit.SECONDS)) process.destroyForcibly().waitFor(5, TimeUnit.SECONDS)
            runCatching { hold.close() }
        }
    }

    private fun begin(exe: File, arguments: List<String>): Program {
        // (Java gives a program of a windowed app no window of its own)
        val p = ProcessBuilder(command(exe) + arguments).directory(exe.parentFile).redirectErrorStream(true).start()
        val hold = try { windows.hold(p.pid()) } catch (e: Exception) {
            // (a command is over in a moment, sometimes before it could be tied)
            if (p.waitFor(200, TimeUnit.MILLISECONDS)) AutoCloseable {} else { p.destroyForcibly(); throw IOException(e) }
        }
        return Program(p, hold)
    }

    private fun place() = listOf("--data-dir", data.path, "--cache-dir", cache.path)

    /** The player, named [name] on Spotify Connect. Throws when Windows does not start it. */
    fun play(name: String): Program {
        // (left behind when it was ended by force; the new one writes its own)
        File(data, PORT).delete()
        cache.mkdirs()
        return begin(program ?: throw IOException("gone"), listOf("-n", name, "--ws", "127.0.0.1:0") + place() + listOf("--cache-size", "1024", "--initial-volume", "100"))
    }

    /** Waits for the user to pick [name] in Spotify's app, keeps that account's session instead of the one it has, and ends. */
    fun pair(name: String): Program = begin(program ?: throw IOException("gone"), listOf("-n", name) + place() + "--pair")

    /** Where the player's socket is; null: it has not said so yet. */
    fun port(): Int? = runCatching { File(data, PORT).readText().trim().toInt() }.getOrNull()?.takeIf { it in 1..65535 }

    companion object {
        /** Soloist's own code for a build past its 90 days. */
        const val OLD = 10
        private const val PORT = "ws.port"
        /** There while it runs only. */
        private val RUNNING = setOf(PORT, "ws.addr", "soloist.pid")
        private const val MARK = ":Zone.Identifier"
        private const val MAX_TEXT = 20_000
        private const val TRIES = 10
        private const val TRY_MS = 300L

        /** [key] as Soloist takes it, a line of up to 4096 printable characters; null: it cannot be one. */
        fun keyLine(key: String): ByteArray? = if (key.length !in 1..4096 || key.any { it !in '!'..'~' }) null else (key + "\n").toByteArray(Charsets.US_ASCII)
    }
}

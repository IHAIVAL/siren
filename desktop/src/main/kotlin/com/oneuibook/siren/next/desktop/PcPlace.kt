package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.desktop.ffi.Entry
import com.oneuibook.siren.next.desktop.ffi.Listed
import com.oneuibook.siren.next.desktop.ffi.dropListed
import com.oneuibook.siren.next.desktop.ffi.entriesFolder
import com.oneuibook.siren.next.desktop.ffi.putEntry
import com.oneuibook.siren.next.desktop.ffi.putListed
import java.io.File
import java.io.IOException
import java.lang.ProcessBuilder.Redirect.DISCARD
import java.nio.charset.Charset
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.NoSuchFileException
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.attribute.BasicFileAttributes
import java.util.zip.ZipFile

/** What Windows is told about where Siren lies; the check has one of its own that touches nothing of the user's. */
interface PcMenu {
    /** [app]: the folder with `Siren.cmd`; [uninstall]: what Windows starts to take Siren away; [bytes]: how much it takes. */
    fun put(app: File, version: String, uninstall: File, bytes: Long)
    fun drop()
}

/** The Start menu ([folder], a Siren.lnk in it), Windows' list of apps (the line [line]) and "Open with" ([opener], its name there). [more]: as in [PcPlace]. */
class WindowsMenu(private val folder: File, private val line: String, private val opener: String, private val more: List<String> = emptyList()) : PcMenu {
    private val entry = File(folder, "Siren.lnk")

    override fun put(app: File, version: String, uninstall: File, bytes: Long) {
        folder.mkdirs()
        val icon = File(app, "app/siren.ico").path
        // (what begins with an @ Windows takes for the name of a text in some program, and does not hand it on: Java's own default first)
        putEntry(Entry(entry.path, PcPlace.java(app).path, PcPlace.line(listOf("-Xshare:auto", "@app\\siren.args") + more), app.path, icon, PcPlace.ID))
        putListed(line, Listed("Siren", version, "Siren", icon, app.path, "\"${uninstall.path}\"", (bytes / 1024).toUInt()))
        // (Siren is at its place without it too)
        runCatching { PcOpens.offer(app, opener, more) }
    }

    override fun drop() { entry.delete(); runCatching { PcOpens.withdraw(opener) }; dropListed(line) }
}

/**
 * Where Siren lies on this PC, and how it gets there, is replaced and goes. No installer and no program of our own: the app copies
 * the folder it came in ([here]) to `[root]/current`, for this Windows user only, and Java, signed by the Eclipse Foundation, stays
 * the one program that runs. A running app cannot replace its own files, so a second Siren does it, started from the folder the new
 * files lie in (`--place`, see [placing]), while the first one ends.
 *
 * In [root]: `current`, the app; `new`, a version fetched and looked at, waiting for the user's word ([PcUpdate]); `old`, the one
 * before, until the new one has shown its window; `part`, half a copy.
 * [more]: said to every Siren started from here (the check's own places).
 */
class PcPlace(val here: File?, val root: File, private val menu: PcMenu, private val more: List<String> = emptyList()) {
    val current = File(root, "current")
    val fresh = File(root, "new")
    private val old = File(root, "old")
    private val part = File(root, "part")
    private val up = File(root, "up")
    private val leave = File(root, "Uninstall.cmd")

    /** This is the Siren that lies at its place, not one started out of an unpacked zip. */
    val installed: Boolean get() = here != null && here.canonicalFile == current.canonicalFile
    /** The version at its place; null: none is there. */
    fun version(): String? = versionOf(current)

    /** Java finds its own files by the letters of this PC's code page: from a folder with others in its name nothing starts. */
    fun speakable(letters: String = System.getProperty("sun.jnu.encoding")): Boolean =
        runCatching { Charset.forName(letters).newEncoder().canEncode(root.path) }.getOrDefault(true)

    /** Puts the app that lies in [from] in place of [current], which waits as `old`. [from] stays as it is. [said]: how far, 0–1. */
    fun put(from: File, said: (Float) -> Unit = {}) {
        if (!whole(from)) throw Missing(missing(from))
        clear(part); clear(old)
        copy(from, part, said)
        // (an antivirus may have taken one meanwhile)
        if (!whole(part)) throw Missing(missing(part)).also { runCatching { clear(part) } }
        dated(part)
        val had = current.exists()
        if (had) move(current, old)
        try { move(part, current) } catch (e: IOException) { if (had) move(old, current); throw e }
        tell()
    }

    /** The one before is back; false: there was none, and nothing is there now. */
    fun back(): Boolean {
        clear(current)
        if (!whole(old)) { menu.drop(); return false }
        move(old, current)
        tell()
        return true
    }

    private fun tell() {
        leave.writeText(UNINSTALL.replace("--uninstall", line(listOf("--uninstall") + more)))
        menu.put(current, versionOf(current)!!, leave, current.walk().filter { it.isFile }.sumOf { it.length() })
    }

    /** Starts the Siren in [app]. */
    fun start(app: File, vararg args: String): Process = run(app, listOf(java(app).path, "@app/siren.args") + args + more)
    /** Tests start something else. (What it says goes nowhere: nobody here reads it, and Windows would hold it up after 4 KB.) */
    internal var run: (File, List<String>) -> Process = { at, line -> ProcessBuilder(line).directory(at).redirectOutput(DISCARD).redirectError(DISCARD).start() }

    /** [current] has shown its window: said by it, waited for by the one that put it there. */
    fun isUp() { if (installed) runCatching { up.writeText(VERSION) } }
    fun notUp() { up.delete() }
    /** False: [p] ended before it showed a window, or has none after [ms] and was ended here. (Its first start reads every file anew, under the antivirus' eyes.) */
    fun waitUp(p: ProcessHandle, ms: Long = 180_000): Boolean {
        val until = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < until) {
            if (up.isFile) return true
            if (!p.isAlive) return up.isFile
            Thread.sleep(200)
        }
        p.destroyForcibly()
        return false
    }

    /** Out of an unpacked zip: the next start is a fast one. */
    fun dateJars() { here?.let(::dated) }

    /** What earlier changes left. A version waiting in `new` stays while it is a newer one than this. */
    fun tidy() {
        if (!installed) return
        for (d in listOf(old, part)) runCatching { clear(d) }
        if (ready() == null) runCatching { clear(fresh) }
    }

    /** The newer version that lies in `new`, whole; null: none. */
    fun ready(): String? = versionOf(fresh)?.takeIf { whole(fresh) && PcUpdate.newer(it, version() ?: VERSION) }

    /** Unpacks [zip], a Siren of [version], into `new`. Nothing outside of it is written, whatever the zip says. */
    fun unpack(zip: File, version: String, most: Long = MOST) {
        clear(part); clear(fresh)
        val at = part.toPath().toAbsolutePath().normalize()
        var left = most
        ZipFile(zip).use { z ->
            for (e in z.entries()) {
                val name = e.name.replace('\\', '/')
                if (!name.startsWith("Siren/")) throw IOException("not Siren's: $name")
                val to = at.resolve(name.removePrefix("Siren/")).normalize()
                if (!to.startsWith(at)) throw IOException("out of the folder: $name")
                if (e.isDirectory) { Files.createDirectories(to); continue }
                Files.createDirectories(to.parent)
                z.getInputStream(e).use { i -> Files.newOutputStream(to).use { o ->
                    val b = ByteArray(1 shl 16)
                    while (true) { val n = i.read(b); if (n < 0) break; left -= n; if (left < 0) throw IOException("too large"); o.write(b, 0, n) }
                } }
            }
        }
        if (!whole(part) || versionOf(part) != version) throw IOException("not Siren $version")
        move(part, fresh)
    }

    /**
     * Siren goes from this PC: from the Start menu and Windows' list, and with [data] all it had kept there too. Its folder cannot go
     * while Java runs out of it: Uninstall.cmd, which asked for this, takes it away after.
     */
    fun leave(data: File?) {
        menu.drop()
        if (data != null) clear(data)
    }

    /** What the user presses in Siren's settings, the same that Windows starts. */
    fun askToLeave() { ProcessBuilder(leave.path).directory(root).start() }

    private fun copy(from: File, to: File, said: (Float) -> Unit) {
        val files = from.walk().filter { it.isFile }.toList()
        val all = files.sumOf { it.length() }.coerceAtLeast(1)
        var done = 0L
        for (f in files) {
            val t = File(to, f.relativeTo(from).path)
            t.parentFile.mkdirs()
            // (what is in it only, as an unpacking would)
            f.inputStream().use { i -> t.outputStream().use { i.copyTo(it, 1 shl 16) } }
            done += f.length()
            said(done.toFloat() / all)
        }
    }

    /** A Siren that is not whole: [names] are not there. */
    class Missing(val names: List<String>) : IOException("not a whole Siren: $names")

    companion object {
        /** What Windows puts Siren's windows, its entry in the Start menu and its music under. */
        const val ID = "io.github.ihaival.siren.pc"
        private const val MOST = 1L shl 31

        /** The folder this Siren was started from, by its Java; null: from a build's classes. */
        fun here(): File? = File(System.getProperty("java.home")).absoluteFile.parentFile?.takeIf { File(it, "app/siren.args").isFile }

        /** This Windows user's; [within]: the check's, all of it in one folder. */
        fun of(within: File? = null): PcPlace = if (within != null) listOf("--within", within.path).let { PcPlace(here(), File(within, "Programs/Siren"), WindowsMenu(File(within, "Menu"), "Siren (check)", "Siren.Music.Check", it), it) }
            else PcPlace(here(), File(System.getenv("LOCALAPPDATA") ?: System.getProperty("java.io.tmpdir"), "Programs/Siren"),
                WindowsMenu(File(runCatching { entriesFolder() }.getOrElse { System.getProperty("java.io.tmpdir") }), "Siren", "Siren.Music"))

        /** [args] as one line, for who starts a program by one. */
        internal fun line(args: List<String>) = args.joinToString(" ") { if (it[0] in "-@") it else "\"$it\"" }
        fun java(app: File) = File(app, "runtime/bin/javaw.exe")
        fun whole(app: File) = missing(app).isEmpty()

        /**
         * What is not in [app] of all that was handed over, or is not as large as it was (`app/files.txt`, desktop/build.gradle.kts;
         * a Siren older than 0.7.1 has no such list, and is looked at for what it cannot start without). Java itself says nothing of a
         * jar that is missing: on the user's PC everything went but YouTube Music's songs (12-23).
         */
        fun missing(app: File): List<String> {
            val list = runCatching { File(app, LIST).readLines() }.getOrDefault(emptyList()).mapNotNull { l -> l.substringBefore(' ').toLongOrNull()?.let { l.substringAfter(' ') to it } }
            val asked = listOf("Siren.cmd", "app/siren.args", "app/version.txt", "runtime/bin/javaw.exe").filter { n -> list.none { it.first == n } }
            return asked.filterNot { File(app, it).isFile } + list.filterNot { (name, bytes) -> File(app, name).run { isFile && length() == bytes } }.map { it.first }
        }
        private const val LIST = "app/files.txt"
        fun versionOf(app: File): String? = runCatching { File(app, "app/version.txt").readText().trim() }.getOrNull()?.ifEmpty { null }

        /**
         * The jars in [app] get the date they had when `siren.jsa` was made (desktop/build.gradle.kts, the same number there): with any
         * other Java passes the archive over and reads every class anew, a second longer. Unpacking and copying give them others.
         */
        internal fun dated(app: File) {
            File(app, "app").listFiles { f -> f.name.endsWith(".jar") }?.forEach { if (it.lastModified() != DATED) it.setLastModified(DATED) }
        }
        private const val DATED = 1_577_836_800_000 // 2020-01-01

        /** Takes [dir] away with all that is in it. (Windows holds files a moment longer than who had them: again, for a while.) */
        internal fun clear(dir: File, tries: Int = 40) {
            for (n in 1..tries) {
                if (gone(dir)) return
                Thread.sleep(250)
            }
            throw IOException("not to be taken away: $dir")
        }

        /** Of a link to another folder (Windows' junctions too) only the link goes: what lies there is not Siren's. */
        private fun gone(f: File): Boolean {
            val a = try { Files.readAttributes(f.toPath(), BasicFileAttributes::class.java, NOFOLLOW_LINKS) }
                catch (_: NoSuchFileException) { return true } catch (_: IOException) { return false }
            if (a.isDirectory && !a.isOther) f.listFiles()?.forEach(::gone)
            return f.delete()
        }

        private fun move(from: File, to: File) {
            for (n in 1..40) {
                try { Files.move(from.toPath(), to.toPath(), ATOMIC_MOVE); return }
                catch (e: IOException) { if (n == 40) throw e; Thread.sleep(250) }
            }
        }

        /**
         * Asks in Siren's own window (`--uninstall`, [leaving]), which ends with 10 for a yes, and then takes the app's folders away and
         * itself. Only those by name: a file somebody else put beside them stays, and the folder with it.
         * (The first lines: a small window of its own in the taskbar, not one over the question. The last line is read whole before it runs.)
         */
        private val UNINSTALL = listOf(
            "@echo off",
            "if not \"%~1\"==\"go\" (",
            "  start \"Siren\" /min \"%~f0\" go",
            "  exit /b",
            ")",
            "cd /d \"%~dp0current\" || exit",
            "start \"\" /wait \"runtime\\bin\\javaw.exe\" @app\\siren.args --uninstall",
            "if not errorlevel 10 exit",
            "cd /d \"%SystemRoot%\"",
            "for /l %%i in (1,1,30) do if exist \"%~dp0current\" (",
            "  rd /s /q \"%~dp0current\"",
            "  if exist \"%~dp0current\" timeout /t 1 /nobreak",
            ")",
            "for %%d in (new old part) do if exist \"%~dp0%%d\" rd /s /q \"%~dp0%%d\"",
            "del \"%~dp0up\" \"%~dp0fetched.zip\"",
            "(del \"%~f0\" & rd \"%~dp0.\") & exit",
            "",
        ).joinToString("\r\n")
    }
}

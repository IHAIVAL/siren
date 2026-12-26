package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.core.ffi.writeTestWav
import com.oneuibook.siren.next.desktop.app.Opened
import com.oneuibook.siren.next.desktop.ffi.startedWith
import java.io.File
import java.nio.charset.Charset
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Music files opened with Siren in Explorer: what Windows is told, the way to the Siren that runs, and what it plays ([PcOpens], [Opened]). */
class PcOpensTest {
    @Before fun libraries() = Libraries.find()

    private val dir: File = Files.createTempDirectory("siren 열기").toFile()
    @After fun clear() { dir.deleteRecursively() }

    private fun wav(name: String) = File(dir, name).apply { parentFile.mkdirs(); writeTestWav(path) }
    private var now = 0L
    private val data = File(dir, "data")
    private val opens = PcOpens(data) { now }
    /** All that is asked so far was asked [ms] ago. */
    private fun ago(ms: Long) { now = File(data, "open").listFiles()!!.maxOf { it.lastModified() } + ms }

    @Test fun `the files come in the order they were started in, once they have all come`() {
        val (a, b, c) = listOf("받은 것/夜に駆ける 🎵.wav", "it's 100% (1) & more.WAV", "c.wav").map(::wav)
        assertNull(opens.taken())
        opens.ask(listOf(b.path), started = 2_000, who = 7)
        opens.ask(listOf(c.path, a.path), started = 2_000, who = 12)
        opens.ask(listOf(a.path), started = 1_000, who = 900)
        ago(100)
        assertNull("more may be coming", opens.taken())
        assertTrue(opens.waiting)
        ago(700)
        assertEquals(listOf(a, b, c), opens.taken())
        assertFalse(opens.waiting)
        assertNull("once", opens.taken())
    }

    @Test fun `only music that is there is taken`() {
        val song = wav("song.wav")
        val text = File(dir, "notes.txt").apply { writeText("x") }
        File(dir, "folder.mp3").mkdirs()
        opens.ask(listOf(text.path, File(dir, "folder.mp3").path, File(dir, "gone.mp3").path, "song.wav", "", "calc.exe", "https://a.b/c.mp3", song.path, song.path))
        ago(700)
        assertEquals(listOf(song), opens.taken())
        opens.ask(listOf(text.path))
        ago(700)
        assertEquals("asked, and none of it music", emptyList<File>(), opens.taken())
        opens.ask(listOf(song.path))
        ago(600_000)
        assertNull("left from long ago", opens.taken())
        assertFalse(opens.waiting)
        opens.ask(emptyList())
        assertFalse(opens.waiting)
    }

    @Test fun `what Windows starts`() {
        val app = File(dir, "Programs/Siren/current")
        val java = File(app, "runtime/bin/javaw.exe").path
        val args = File(app, "app/open.args").path
        assertEquals("\"$java\" \"@$args\" --open \"%1\"", PcOpens.command(app))
        assertEquals("\"$java\" \"@$args\" --within \"/a b\" --open \"%1\"", PcOpens.command(app, listOf("--within", "/a b")))
        assertTrue("flac" in PcOpens.OFFERED && "mp3" in PcOpens.OFFERED && "mp4" !in PcOpens.OFFERED && "mp4" in PcOpens.KINDS)
        assertEquals("not started so", emptyList<String>(), startedWith(PcOpens.WORD))
    }

    @Test fun `the start file has whole paths, in the letters Java reads it in`() {
        val app = File("/앱 a")
        val said = """"-XX:SharedArchiveFile=app/siren.jsa"
"-Dskiko.library.path=app"
"-Dcompose.application.resources.dir=app/resources"
"-Dwhat=apple"
"-cp"
"app/app.jar;app/my-app/b.jar"
"com.oneuibook.siren.next.desktop.MainKt""""
        val whole = PcOpens.wholePaths(said, app)
        assertEquals(""""-XX:SharedArchiveFile=/앱 a/app/siren.jsa"
"-Dskiko.library.path=/앱 a/app"
"-Dcompose.application.resources.dir=/앱 a/app/resources"
"-Dwhat=apple"
"-cp"
"/앱 a/app/app.jar;/앱 a/app/my-app/b.jar"
"com.oneuibook.siren.next.desktop.MainKt"""", whole)
        assertEquals(whole, String(PcOpens.bytes(whole, Charset.forName("x-windows-949")), Charset.forName("x-windows-949")))
        // (表 ends in the byte of a backslash, which Java would take for a sign of its own)
        assertEquals(listOf(0x95, 0x5c, 0x5c, 0x61), PcOpens.bytes("表a", Charset.forName("windows-31j")).map { it.toInt() and 0xff })
    }

    @Test fun `Siren offers itself only where Java can start by that file`() {
        assertTrue(PcOpens.reads(File("/앱 a"), Charset.forName("x-windows-949")))
        assertFalse(PcOpens.reads(File("/앱 a"), Charset.forName("windows-1252")))
    }

    /** Java itself reads it: the program is found by its whole path from any folder. */
    @Test fun `Java starts by that file from another folder`() {
        // (a folder of letters every PC's code page has: the file is in that code page, and the one of a test machine may have no Korean)
        val there = Files.createTempDirectory("siren open").toFile()
        val app = File(there, "a b/current").apply { File(this, "app").mkdirs() }
        File(app, "app/siren.args").writeText("\"-Dx=app/y\"\n\"-cp\"\n\"app/none.jar\"")
        val args = File(app, "app/open.args").apply { writeBytes(PcOpens.bytes(PcOpens.wholePaths(File(app, "app/siren.args").readText(), app), Charset.forName(System.getProperty("sun.jnu.encoding")))) }
        val p = ProcessBuilder(File(System.getProperty("java.home"), "bin/java").path, "@" + args.path, "-XshowSettings:properties", "-version").directory(dir).redirectErrorStream(true).start()
        val said = p.inputStream.bufferedReader(Charset.forName(System.getProperty("sun.jnu.encoding"))).readText()
        val ended = p.waitFor()
        there.deleteRecursively()
        assertEquals(said, 0, ended)
        val whole = File(app, "app").path.replace('\\', '/')
        assertTrue(said, "x = $whole/y" in said && "java.class.path = $whole/none.jar" in said)
    }

    private fun <T> onWindow(f: suspend () -> T): T = runBlocking { withContext(Dispatchers.Main) { f() } }
    private fun waitFor(what: String, is_: () -> Boolean) {
        val until = System.currentTimeMillis() + 20_000
        while (!is_()) { if (System.currentTimeMillis() > until) throw AssertionError("no $what"); Thread.sleep(20) }
    }

    @Test fun `an opened file plays, its folder stays out, and one that comes late goes behind it`() {
        PcApp(File(dir, "app")).use { app ->
            app.voices.onNoOutput = {}
            val (a, b, c) = listOf("down/夜 🎵.wav", "down/b.wav", "down/c.wav").map(::wav)
            onWindow { app.opened.play(listOf(a, b), now = 100_000) }
            fun shown() = app.store.value.let { s -> (listOfNotNull(s.track) + s.upNext).map { it.title } }
            waitFor("song") { shown() == listOf("夜 🎵", "b") }
            waitFor("quality") { app.store.value.fileQuality?.codec == "PCM" }
            assertEquals(emptyList<String>(), app.folders.scan.value.folders)
            assertTrue(app.library.songs.isEmpty())

            onWindow { app.opened.play(listOf(c), now = 102_000) }
            waitFor("the late one") { "c" in shown() }
            assertEquals("the song goes on", "夜 🎵", app.store.value.track!!.title)

            // (later it is a new wish)
            onWindow { app.opened.play(listOf(c), now = 200_000) }
            waitFor("the new one") { shown() == listOf("c") }

            onWindow { app.opened.play(emptyList()) }
            waitFor("a word") { app.said == app.getString(R.string.pc_open_none) }
            assertEquals("what plays goes on", listOf("c"), shown())
        }
    }

    @Test fun `a file of the user's folders is the folders' song`() {
        PcApp(File(dir, "app")).use { app ->
            val a = wav("music/Singer/Album/01 - Song.wav")
            app.folders.useFolders(listOf(File(dir, "music").path))
            waitFor("the folder") { app.library.songs.size == 1 && app.folders.scan.value.unread == null }
            assertEquals(app.library.songs.single(), app.folders.open(a))
            val other = app.folders.open(wav("else/x.wav"))
            assertNotNull(other)
            assertEquals(other, app.folders.song(other!!.trackId.value))
            // (as sharing asks for it)
            assertEquals(other, app.library.song(other.trackId.value))
            assertEquals(1, app.library.songs.size)
        }
    }

    @Test fun `what is asked of the Siren that starts is played once last time's queue is back`() {
        PcApp(File(dir, "app")).use { app ->
            app.voices.onNoOutput = {}
            val box = PcOpens(File(dir, "app"))
            box.ask(listOf(wav("x.wav").path))
            Thread.sleep(700)
            val job = CoroutineScope(Dispatchers.Main).launch { app.opened.follow(box) }
            Thread.sleep(300)
            assertNull("not before", app.store.value.track)
            app.opened.queueBack.complete(Unit)
            app.opened.outputThere.complete(Unit)
            waitFor("song") { app.store.value.track?.title == "x" }
            assertFalse(box.waiting)
            job.cancel()
        }
    }
}

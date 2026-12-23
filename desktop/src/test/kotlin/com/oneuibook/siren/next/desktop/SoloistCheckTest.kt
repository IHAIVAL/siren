package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.desktop.FakeSoloist.ACCOUNT
import com.oneuibook.siren.next.desktop.FakeSoloist.HOME
import com.oneuibook.siren.next.desktop.FakeSoloist.KEY
import com.oneuibook.siren.next.desktop.FakeSoloist.MAIL
import com.oneuibook.siren.next.desktop.FakeSoloist.NAME
import com.oneuibook.siren.next.desktop.FakeSoloist.SONG
import com.oneuibook.siren.next.desktop.SoloistCheck.Need
import com.oneuibook.siren.next.desktop.SoloistCheck.Step
import com.oneuibook.siren.next.desktop.ffi.OutputFormat
import com.oneuibook.siren.next.desktop.ffi.Signature
import com.oneuibook.siren.next.spotify.ApiError
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.file.Files
import java.time.LocalDate
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** 설정 > 정보 > Soloist 확인, without Soloist: [FakeSoloist] in its place. */
class SoloistCheckTest {
    private val dir: File = Files.createTempDirectory("soloist").toFile()
    private var check: SoloistCheck? = null

    @After fun close() { check?.close(); dir.deleteRecursively() }

    // ---- the zip

    private fun zip(vararg files: Pair<String, ByteArray>): File = File(dir, "soloist ${files.size}.zip").also { f ->
        ZipOutputStream(f.outputStream()).use { z -> for ((n, b) in files) { z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() } }
    }
    private fun why(f: File, max: Long = SoloistZip.MAX_BYTES): SoloistZip.Why? {
        val to = File(dir, "bin").apply { mkdirs() }
        File(to, "old").writeText("from before")
        return try { SoloistZip.unpack(f, to, max); null } catch (e: SoloistZip.Refused) { assertFalse(to.exists()); e.why }
    }

    @Test fun `the zip is unpacked with its program found`() {
        val exe = SoloistZip.unpack(zip("soloist/" to byteArrayOf(), "soloist/soloist.exe" to byteArrayOf(1, 2), "soloist/CHANGELOG.md" to byteArrayOf(3)), File(dir, "bin"))
        assertEquals(File(dir, "bin/soloist/soloist.exe").canonicalPath, exe.canonicalPath)
        assertEquals(2, exe.length())
        assertEquals("039058c6f2c0cb492c533b0a4d14ef77cc0f78abccced5287d84a1a2011cfb81", SoloistZip.sha256(File(dir, "three").apply { writeBytes(byteArrayOf(1, 2, 3)) }))
    }

    @Test fun `a zip that reaches out, is too big or is not Soloist's is refused and leaves nothing`() {
        val exe = "soloist.exe" to ByteArray(10)
        for (n in listOf("../soloist.exe", "a/../../b", "/etc/x", "C:\\x", "a\\..\\..\\b", "soloist.exe:stream", "a//b", "x. ", "..")) assertEquals(n, SoloistZip.Why.BAD_NAME, why(zip(exe, n to ByteArray(1))))
        assertFalse(File(dir, "soloist.exe").exists() || File(dir, "b").exists())
        assertEquals(SoloistZip.Why.TOO_BIG, why(zip(exe, "big" to ByteArray(5000)), max = 4000))
        assertEquals(SoloistZip.Why.NO_EXE, why(zip("readme" to ByteArray(1))))
        assertEquals(SoloistZip.Why.NOT_A_ZIP, why(File(dir, "x.zip").apply { writeText("<html>not found</html>") }))
        assertEquals(SoloistZip.Why.NOT_FOR_WINDOWS, why(File(dir, "x.tar.gz").apply { GZIPOutputStream(outputStream()).use { it.write(ByteArray(512)) } }))
        assertEquals(SoloistZip.Why.NOT_A_ZIP, why(File(dir, "empty.zip").apply { writeText("") }))
        assertNull(why(zip(exe)))
    }

    @Test fun `a link in the zip is refused`() {
        val f = zip("soloist.exe" to ByteArray(4), "also" to "/etc/passwd".toByteArray())
        RandomAccessFile(f, "rw").use { r ->
            val all = ByteArray(r.length().toInt()).also(r::readFully)
            // (the last file's line in the list at the zip's end: its kind in Unix is "link")
            val at = (all.size - 46 downTo 0).first { all[it] == 'P'.code.toByte() && all[it + 1] == 'K'.code.toByte() && all[it + 2] == 1.toByte() && all[it + 3] == 2.toByte() }
            r.seek(at + 40L); r.write(0xff); r.write(0xa1)
        }
        assertEquals(SoloistZip.Why.LINK, why(f))
    }

    // ---- what Soloist writes

    @Test fun `the version and the day it was built, whichever way it is written`() {
        val day = LocalDate.of(2026, 12, 1)
        for (t in listOf("soloist 2.1.0 (2026-12-01T10:20:30Z)", "Soloist v2.1.0.17 built Dec  1 2026 10:20:30", "2.1.0 1 December 2026 windows x86_64", "version: 2.1.0\nbuild: 20261201-1a2b3c",
            "2.1.0, Tue Dec 1 10:20:30 UTC 2026", "2.1.0 build time 1796120430")) {
            val v = SoloistText.version(t)
            assertEquals(t, day, v.built)
            assertTrue(t, v.number!!.startsWith("2.1.0"))
            assertEquals(68L, v.daysLeft(LocalDate.of(2026, 12, 23)))
            assertEquals(-1L, v.daysLeft(LocalDate.of(2027, 3, 2)))
        }
        assertNull(SoloistText.version("no such option").built)
        assertNull(SoloistText.version("no such option").daysLeft(day))
    }

    @Test fun `only figures and format names are taken from its lines`() {
        assertEquals("decoder flac 44100 Hz 24 bit 1411 kbps", SoloistText.format("[D] decoder: codec=FLAC sample_rate=44100 bits=24 bitrate=1411000 for $SONG"))
        assertEquals("output f32 48000 Hz 2 ch", SoloistText.format("output opened: f32, 48000 Hz, 2 channels at 127.0.0.1:51234"))
        assertEquals("vorbis 160 kbps", SoloistText.format("format ogg/vorbis 160kbps"))
        assertEquals("44100 Hz 16 bit", SoloistText.format("16-bit/44.1 kHz"))
        for (l in listOf("logged in as $ACCOUNT <$MAIL>", "listening on 127.0.0.1:44100", "now playing 'Opus' $SONG", "key $KEY", "rate limited, 51234 left", "")) assertNull(l, SoloistText.format(l))
    }

    @Test fun `Windows' number for a program it would not start`() {
        assertEquals(225, SoloistText.refused(IOException("Cannot run program \"$HOME\\soloist.exe\": CreateProcess error=225, contains a virus", IOException("CreateProcess error=225"))))
        assertEquals(0, SoloistText.refused(IOException("no")))
    }

    @Test fun `the documented events`() {
        assertEquals(SoloistSays.Auth(true, true), SoloistSays.read("""{"type":"auth_state","logged_in":true,"is_active":true,"device_name":"Kitchen speaker"}"""))
        assertEquals(SoloistSays.Playback("playing", "lossless", 24, "spotify:track:2JRo0gjbX4GrCqBYdRohoo", 210000, 65), SoloistSays.read("""{"type":"playback_state","status":"playing","audio_quality":{"tier":"lossless","source_bit_depth":24},
            "item":{"uri":"spotify:track:2JRo0gjbX4GrCqBYdRohoo","entity_type":"track","decorations":{"identity":{"name":"My Song"},"playback":{"duration_ms":210000,"content_ratings":[]}}},
            "position":{"position_ms":45000,"timestamp_ms":1747654321000,"speed":1.0},"volume":65,"is_active":true}"""))
        assertEquals(SoloistSays.Playback("idle", "unknown", null, null, 0, null), SoloistSays.read("""{"type":"playback_state","status":"idle","audio_quality":{"tier":"unknown","source_bit_depth":null},"item":null}"""))
        assertEquals(SoloistSays.Status("paused"), SoloistSays.read("""{"type":"playback_changed","status":"paused"}"""))
        assertEquals(SoloistSays.Volume(42), SoloistSays.read("""{"type":"volume_changed","volume":42}"""))
        assertEquals(SoloistSays.Refused, SoloistSays.read("""{"type":"error","message":"command requires authentication"}"""))
        // (a word this does not know is not told on)
        assertEquals(SoloistSays.Status("other"), SoloistSays.read("""{"type":"playback_changed","status":"$ACCOUNT"}"""))
        assertEquals(SoloistSays.Other, SoloistSays.read("""{"type":"something_new"}"""))
        assertNull(SoloistSays.read("hello"))
    }

    // ---- from top to bottom

    private var mode = ""
    @Volatile private var held = 0
    private val asked = ArrayList<String>()
    private val id = "0123456789abcdef0123456789abcdef01234567"
    private val windows = object : SoloistWindows {
        // (on Windows by Windows itself)
        override fun hold(pid: Long): AutoCloseable {
            val real = if (Pc.windows) { Libraries.find(); SoloistWindows.Real.hold(pid) } else null
            held++
            return AutoCloseable { real?.close(); held-- }
        }
        override fun signature(f: File) = Signature(0x800B0100u, null)
        override fun fade(pids: List<Long>, times: Int, ms: Int, stepMs: Int): Int { assertTrue(ProcessHandle.of(pids[0]).get().isAlive); return 1 }
        override fun output() = OutputFormat(48000u, 2u, "f32")
        override fun system() = "Windows 11 (10.0.26340.1, amd64)"
    }

    /** The fake as a program of its own, by this test's Java. */
    private fun fake(): List<String> {
        fun of(c: Class<*>) = File(c.protectionDomain.codeSource.location.toURI()).path
        // (Java tells of these where they are set, and that is no line of the fake's)
        val quiet = if (Pc.windows) emptyList() else listOf("env", "-u", "JAVA_TOOL_OPTIONS", "-u", "_JAVA_OPTIONS")
        return quiet + listOf(File(System.getProperty("java.home"), "bin/java").path, "-Xshare:auto", "-Dmode=$mode", "-cp", of(FakeSoloist::class.java) + File.pathSeparator + of(Unit::class.java), FakeSoloist::class.java.name)
    }

    private fun begin(times: SoloistTimes = SoloistTimes(pair = 20_000, quality = 1500, end = 4000, fade = 100, step = 5, volumes = 1500)): SoloistCheck {
        val root = File(dir, "app/soloist-probe")
        return SoloistCheck(root, { true }, { m, p, j ->
            asked += "$m $p ${j.orEmpty()}"
            if (m == "PUT") { File(root, "data/asked").writeText(""); JSONObject() }
            else JSONObject("""{"devices":[{"id":"other","name":"거실 폰","type":"Smartphone"},{"id":"$id","name":"Soloist test","type":"Speaker","supports_volume":true}]}""")
        }, windows, times) { fake() }.also { check = it }
    }
    private fun SoloistCheck.settle(): SoloistCheck {
        val until = System.nanoTime() + 60_000_000_000
        while (busy != null) { if (System.nanoTime() > until) fail("still at $busy"); Thread.sleep(20) }
        return this
    }

    @Test fun `every step, and nothing of the user's in the report`() {
        val c = begin()
        c.start(); assertEquals(Step.START to Need.FILE, c.need)
        c.take(zip("soloist.exe" to ByteArray(4))); c.settle()
        assertEquals("2.1.0.17", c.results.number)
        assertTrue(c.hasFile)
        c.start(); assertEquals(Step.START to Need.KEY, c.need)
        assertFalse(c.saveKey("two words")); assertFalse(c.saveKey("")); assertFalse(c.saveKey("ㅋ")); assertFalse(c.saveKey("a".repeat(4097)))
        assertTrue(c.saveKey(KEY)); c.settle()
        assertEquals(0, c.results.keyExit); assertEquals(true, c.results.keyInFiles)
        c.start(); c.settle()
        val s = c.results.last!!
        assertNotNull(s.answeredMs); assertNotNull(s.pairedMs); assertFalse(s.signedInAtOnce)
        val port = File(c.root, "data/ws.port").readText().trim()
        c.quality(); c.settle(); assertTrue(c.results.lossless)
        c.fadeWindows(); c.settle(); c.heardWindows(SoloistAnswer.SMOOTH)
        c.fadeSoloist(); c.settle(); c.heardSoloist(SoloistAnswer.STEPS)
        assertEquals(17, c.results.fadeSoloist!!.steps); assertEquals(100, c.results.fadeSoloist!!.from)
        c.webApi(); c.settle()
        assertEquals(SoloistWebApi(200, true, "speaker", true, 200, c.results.web!!.soundedMs, SoloistEnd.STOPPED), c.results.web)
        assertEquals("PUT /me/player/play?device_id=$id " + """{"uris":["$SONG"],"position_ms":195000}""", asked.last())
        // (its song has ended)
        c.fadeWindows(); c.settle(); assertEquals(Step.FADE_WINDOWS to Need.SONG, c.need)
        c.stillThere(sleep = true); c.settle(); assertEquals(SoloistAlive(true, true, "idle"), c.results.afterSleep)
        c.restart(SoloistWay.EXCLUSIVE); c.settle(); assertTrue(c.results.last!!.signedInAtOnce); assertEquals(SoloistWay.EXCLUSIVE, c.way)
        while (c.results.last!!.formats.size < 2) Thread.sleep(20)
        c.listenExclusive(); c.settle(); c.heardExclusive(SoloistAnswer.SOUNDS); c.heardExclusiveFade(SoloistAnswer.NO_CHANGE)
        c.restart(SoloistWay.PASSTHROUGH); c.settle()
        c.countVolumes(); c.settle(); c.heardPass(SoloistAnswer.SAME_LOUDNESS)
        c.firewall(SoloistAnswer.NOT_SHOWN)
        c.stop(); while (c.running) Thread.sleep(20)
        c.stillThere(sleep = false); c.settle()

        val text = c.results.text()
        println(text)
        for (part in listOf("days left", "signature 0x800B0100, signer none", "plain in its files: yes", "said: decoder flac 44100 Hz 24 bit 1411 kbps", "said: output f32 48000 Hz 2 ch", "said: output exclusive f32 44100 Hz 2 ch",
            "7 lossless: yes", "lossless 24 bit", "8 web api: devices 200, found yes, type speaker, takes volume yes, play 200", "at the end STOPPED", "fade by Soloist: from 100", "17 different came back, steps",
            "10 exclusive: playing, heard sounds", "3 different volumes, same loudness", "after sleep: socket yes, signed in yes, idle", "firewall window: not shown", "Usage: soloist")) assertTrue(part, part in text)
        val kept = File(c.root, "report.txt").readText()
        for (all in listOf(text, kept)) {
            val seen = all.replace(Regex("[0-9a-f]{64}"), "")
            for (never in listOf(KEY, ACCOUNT, MAIL, SONG, "2JRo0", NAME, "37i9", id, port, "vickim", "127.0.0.1", "9090", "거실", dir.path, "saved ")) assertFalse(never, never.lowercase() in seen.lowercase())
        }
        // (nothing of the key's outside of Soloist's own store either)
        assertEquals(listOf("store"), c.root.walkTopDown().filter { it.isFile && KEY in it.readText(Charsets.ISO_8859_1) }.map { it.name }.toList())
        val gone = System.nanoTime() + 20_000_000_000
        while (held > 0 && System.nanoTime() < gone) Thread.sleep(20)
        assertEquals(0, held)

        c.erase()
        val until = System.nanoTime() + 20_000_000_000
        while (c.root.exists() && System.nanoTime() < until) Thread.sleep(20)
        assertFalse(c.root.exists())
        c.settle(); Thread.sleep(100)
        assertFalse(c.hasFile); assertFalse(c.hasKey); assertEquals(SoloistResults(), c.results)
    }

    @Test fun `one that ends by itself leaves its code and the number of its lines, its words only on the screen`() {
        val c = begin()
        c.take(zip("soloist.exe" to ByteArray(4))); c.settle()
        c.saveKey(KEY); c.settle()
        mode = "old"
        c.start(); c.settle()
        while (c.running) Thread.sleep(20)
        assertEquals(10, c.results.last!!.exit); assertNull(c.results.last!!.answeredMs)
        assertTrue(c.lines.any { KEY in it })
        assertTrue("never, answered never, signed in never, exit 10 by itself, 1 lines" in c.results.text())
        assertFalse(KEY in c.results.text() || MAIL in c.results.text())
    }

    @Test fun `a program Windows will not start is told by its number`() {
        val c = SoloistCheck(File(dir, "p"), { false }, { _, _, _ -> throw ApiError(500, "") }, windows, SoloistTimes()) { listOf(File(dir, "gone").path) }.also { check = it }
        c.take(zip("soloist.exe" to ByteArray(4))); c.settle()
        assertEquals(2, c.results.version!!.refused)
        assertTrue("--version: not started, error 2" in c.results.text())
        c.webApi(); assertEquals(Step.WEB to Need.SIREN_SIGNED_IN, c.need)
    }

    @Test fun `whatever gets into the results, the report keeps to its words`() {
        val bad = "$KEY $MAIL $SONG $HOME\\x /home/vickim/y 127.0.0.1:51234 192.168.0.7 $id"
        val end = SoloistFade(sounds = 1)
        val r = SoloistResults(outRate = 48000, outChannels = 2, outSample = bad, zipSha = bad, exeSha = bad, signature = 0, signer = "$MAIL $SONG $HOME\\x", version = SoloistSaid(0, text = "$HOME\\x $MAIL $SONG 127.0.0.1:51234"),
            starts = listOf(SoloistStart(SoloistWay.NORMAL, formats = listOf(bad))), qualities = listOf(SoloistQuality(1, bad, 24)), web = SoloistWebApi(200, true, bad), exclusiveStatus = bad, exclusiveFade = end, afterWifi = SoloistAlive(true, true, bad))
        val t = r.text()
        for (never in listOf(KEY, MAIL, SONG, "vickim", "51234", "192.168")) assertFalse(never, never in t)
        assertEquals("<user>\\a <user>/b <link> <mail> <address> <user>", SoloistResults.mask("C:\\Users\\me\\a /home/me/b spotify:track:1 a@b.cd 127.0.0.1:80 Me", user = "me"))
    }
}

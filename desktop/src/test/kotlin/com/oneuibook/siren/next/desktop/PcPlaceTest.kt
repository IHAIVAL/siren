package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.desktop.PcUpdate.Step
import com.oneuibook.siren.next.desktop.PcUpdate.Why
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.Signature
import java.util.Base64
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Siren's way onto the PC, from one version to the next, back when that fails, and away again ([PcPlace], [PcUpdate]). */
class PcPlaceTest {
    private val dir: File = Files.createTempDirectory("siren 설치").toFile()
    @After fun clear() { dir.deleteRecursively() }

    private class Menu : PcMenu {
        var at: String? = null
        override fun put(app: File, version: String, uninstall: File, bytes: Long) { assertTrue(uninstall.isFile); assertTrue(bytes > 0); at = version }
        override fun drop() { at = null }
    }

    private val menu = Menu()
    private val root = File(dir, "Programs/Siren")
    private val data = File(dir, "data").apply { mkdirs() }

    /** What a folder that is handed over has in it, as far as [PcPlace] looks. */
    private fun files(version: String) = mapOf("Siren.cmd" to "start", "app/siren.args" to "-cp", "app/version.txt" to version, "app/app.jar" to "classes of $version",
        "runtime/bin/javaw.exe" to "java", "licenses/GPL-3.0.txt" to "GPL")
    private fun siren(at: File, version: String) = at.also { files(version).forEach { (n, t) -> File(it, n).run { parentFile.mkdirs(); writeText(t) } } }
    private fun place(from: File?) = PcPlace(from, root, menu)
    private fun names(f: File) = f.list().orEmpty().toSortedSet().toList()
    private fun ended(): Process = ProcessBuilder(File(System.getProperty("java.home"), "bin/java").path, "-version").redirectErrorStream(true).start()
        .also { it.inputStream.readAllBytes(); it.waitFor() }

    /** [place], with what it starts written down; each of them shows its window if [up] says so of its version. */
    private fun started(p: PcPlace, up: (String) -> Boolean): Pair<Boolean, List<String>> {
        val lines = ArrayList<String>()
        p.run = { at, line ->
            val v = PcPlace.versionOf(at)!!
            lines += (listOf("${at.name} $v") + line.drop(2)).joinToString(" ")
            if (up(v)) File(root, "up").writeText(v)
            ended()
        }
        return place(p, null, data) to lines
    }

    @Test fun `from an unpacked zip onto the PC, and a newer one over it`() {
        val zip1 = siren(File(dir, "받은 것/Siren"), "0.7.0")
        val p = place(zip1)
        assertFalse(p.installed)
        assertNull(p.version())
        assertEquals(true to listOf("current 0.7.0"), started(p) { true })
        assertEquals("0.7.0", p.version())
        assertEquals("0.7.0", menu.at)
        assertEquals("the files that came stay where they are", files("0.7.0").keys, zip1.walk().filter { it.isFile }.map { it.relativeTo(zip1).invariantSeparatorsPath }.toSet())
        assertTrue(place(p.current).installed)

        val zip2 = siren(File(dir, "Siren 2"), "0.7.1")
        File(p.current, "app/gone.jar").writeText("a library 0.7.1 does not have")
        assertEquals(true to listOf("current 0.7.1"), started(place(zip2)) { true })
        assertEquals("0.7.1", menu.at)
        assertFalse(File(p.current, "app/gone.jar").exists())
        // (the one before goes once the new one is up and has been for a while)
        assertTrue(File(root, "old").exists())
        place(p.current).tidy()
        assertEquals(listOf("Uninstall.cmd", "current", "up"), names(root))
    }

    @Test fun `a new version that does not show itself goes, and the one before comes back`() {
        val p = place(siren(File(root, "current"), "0.7.0"))
        siren(p.fresh, "0.7.1")
        val (went, lines) = started(place(p.fresh)) { it != "0.7.1" }
        assertFalse(went)
        assertEquals(listOf("current 0.7.1", "current 0.7.0 $FELL_BACK"), lines)
        assertEquals("0.7.0", p.version())
        assertEquals("0.7.0", menu.at)
        assertEquals("classes of 0.7.0", File(p.current, "app/app.jar").readText())
    }

    @Test fun `a first one that does not show itself leaves nothing, and the unpacked one opens again`() {
        val zip = siren(File(dir, "Siren"), "0.7.0")
        val (went, lines) = started(place(zip)) { false }
        assertFalse(went)
        assertEquals(listOf("current 0.7.0", "Siren 0.7.0 $FELL_BACK"), lines)
        assertFalse(File(root, "current").exists())
        assertNull(menu.at)
    }

    @Test fun `a Siren that says a lot while it starts, or while it fails to, is not held up`() {
        // (Java's own list of settings: more than Windows and Linux keep of what nobody reads)
        val p = place(null).run(root.also { it.mkdirs() }, listOf(File(System.getProperty("java.home"), "bin/java").path, "-XX:+PrintFlagsFinal", "-version"))
        try { assertTrue(p.waitFor(30, TimeUnit.SECONDS)) } finally { p.destroyForcibly() }
        assertEquals(0, p.exitValue())
    }

    @Test fun `the jars have the date the class archive knows them by, wherever Siren lies`() {
        val zip = siren(File(dir, "Siren"), "0.7.0")
        val made = Regex("setLastModified\\(([0-9_]+)\\)").find(File("build.gradle.kts").readText())!!.groupValues[1].replace("_", "").toLong()
        fun date(app: File) = File(app, "app/app.jar").lastModified()
        val p = place(zip)
        p.put(zip)
        assertEquals("at its place at once", made, date(p.current))
        assertFalse("the unzipped one has its own", made == date(zip))
        p.dateJars()
        assertEquals("until it was open once", made, date(zip))
    }

    @Test fun `half a Siren takes no place`() {
        val p = place(siren(File(root, "current"), "0.7.0"))
        val half = siren(p.fresh, "0.7.1").also { File(it, "runtime/bin/javaw.exe").delete() }
        assertNull(p.ready())
        assertEquals(false to listOf("current 0.7.0 $FELL_BACK runtime/bin/javaw.exe"), started(place(half)) { true })
        assertEquals("classes of 0.7.0", File(p.current, "app/app.jar").readText())
    }

    /** As the build writes it (desktop/build.gradle.kts, handOver). */
    private fun listed(app: File) = app.also { a ->
        val all = a.walk().filter { it.isFile }.map { it.length() to it.relativeTo(a).invariantSeparatorsPath }.filterNot { it.second == "app/version.txt" }.toList()
        File(a, "app/files.txt").writeText(all.joinToString("") { (bytes, name) -> "$bytes $name\n" })
    }

    @Test fun `a Siren with a file missing takes no place, and says which one`() {
        val p = place(siren(File(root, "current"), "0.7.0"))
        val new = listed(siren(File(dir, "Siren 2"), "0.7.1"))
        assertEquals(emptyList<String>(), PcPlace.missing(new))
        val jar = File(new, "app/app.jar")
        jar.writeText("half")
        assertEquals("cut short", listOf("app/app.jar"), PcPlace.missing(new))
        jar.delete()
        assertEquals(false to listOf("Siren 2 0.7.1 $FELL_BACK app/app.jar"), started(place(new)) { true })
        assertEquals("0.7.0", p.version())
        assertEquals("classes of 0.7.0", File(p.current, "app/app.jar").readText())
    }

    @Test fun `one that loses a file on its way takes no place either`() {
        val p = place(siren(File(root, "current"), "0.7.0"))
        val new = listed(siren(File(dir, "Siren 2"), "0.7.1"))
        try { p.put(new) { done -> if (done >= 1f) File(root, "part/app/app.jar").delete() }; fail("it took the place") }
        catch (e: PcPlace.Missing) { assertEquals(listOf("app/app.jar"), e.names) }
        assertEquals("0.7.0", p.version())
        assertFalse(File(root, "part").exists())
    }

    @Test fun `the build writes the list the app reads`() {
        val build = File("build.gradle.kts").readText()
        assertTrue("app/files.txt" in build)
        assertTrue("the list is made of all there is, after everything else", build.indexOf("files.txt") > maxOf(build.indexOf("resolve(\"Siren.cmd\")"), build.lastIndexOf("classArchive(to)")))
    }

    @Test fun `while a Siren runs, nothing is replaced and nothing goes`() {
        val p = place(siren(File(root, "current"), "0.7.0"))
        val one = OnlyOne.of(data)!!
        assertFalse(OnlyOne.end(data, 300))
        assertEquals("it was asked to end", OnlyOne.Call.QUIT, one.called())
        assertNull(one.called())
        assertNull("a second one", OnlyOne.of(data))
        assertEquals(OnlyOne.Call.SHOW, one.called())
        assertEquals("0.7.0", p.version())
    }

    @Test fun `going leaves what is the user's unless it is asked for`() {
        val p = place(siren(File(root, "current"), "0.7.0"))
        menu.at = "0.7.0"
        File(data, "playlists.json").writeText("mine")
        val music = File(dir, "Music/song.wav").apply { parentFile.mkdirs(); writeText("sound") }
        assertTrue(leave(p, data, all = false))
        assertNull(menu.at)
        assertEquals("mine", File(data, "playlists.json").readText())
        assertTrue(leave(p, data, all = true))
        assertFalse(data.exists())
        assertTrue(music.exists())
    }

    @Test fun `of a link to another folder only the link goes`() {
        val songs = File(dir, "songs").apply { mkdirs() }
        File(songs, "one.flac").writeText("music")
        val link = File(data, "songs")
        if (System.getProperty("os.name").startsWith("Windows")) assertEquals(0, ProcessBuilder("cmd", "/c", "mklink", "/J", link.path, songs.path).redirectErrorStream(true).start()
            .also { it.inputStream.readAllBytes() }.waitFor())
        else Files.createSymbolicLink(link.toPath(), songs.toPath())
        assertTrue(File(link, "one.flac").isFile)
        PcPlace.clear(data)
        assertFalse(data.exists())
        assertEquals("music", File(songs, "one.flac").readText())
    }

    @Test fun `a user's name this PC's Java cannot read is said before anything is copied`() {
        assertTrue(PcPlace(null, File(dir, "사용자/Siren"), menu).speakable("x-windows-949"))
        assertFalse(PcPlace(null, File("/Users/사용자/Siren"), menu).speakable("windows-1252"))
    }

    // ---- newer versions

    private fun zip(version: String, more: Map<String, String> = emptyMap()): ByteArray = ByteArrayOutputStream().also { o ->
        ZipOutputStream(o).use { z -> (files(version).mapKeys { "Siren/${it.key}" } + more).forEach { (n, t) -> z.putNextEntry(ZipEntry(n)); z.write(t.encodeToByteArray()); z.closeEntry() } }
    }.toByteArray()
    private fun sum(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    /** GitHub, with [files] behind their addresses and [list] of releases. */
    private class Shelf(var list: String = "[]", val files: MutableMap<String, ByteArray> = HashMap()) : PcUpdate.From {
        var opened = ArrayList<String>()
        var gone = false
        override fun list() = if (gone) throw IOException("offline") else list
        override fun open(url: String): InputStream { opened += url; return ByteArrayInputStream(files[url] ?: throw IOException("HTTP 404 $url")) }
    }

    private fun release(tag: String, vararg assets: Triple<String, Long, String?>, draft: Boolean = false) = JSONObject().put("tag_name", tag).put("draft", draft)
        .put("html_url", "https://github.com/IHAIVAL/siren/releases/tag/$tag").put("assets", JSONArray().also { a ->
            assets.forEach { (n, size, digest) -> a.put(JSONObject().put("name", n).put("size", size).put("digest", digest ?: JSONObject.NULL).put("browser_download_url", "https://x/$n")) }
        })
    private fun whole(v: String, bytes: ByteArray = ByteArray(3), digest: String? = "sha256:" + sum(bytes)) =
        release("pc-v$v", Triple("siren-pc-$v.zip", bytes.size.toLong(), digest), Triple("siren-pc-$v.zip.sha256", 80L, null))

    private fun shelf(v: String, bytes: ByteArray, digest: String? = "sha256:" + sum(bytes), named: String = sum(bytes)) = Shelf("[${whole(v, bytes, digest)}]",
        hashMapOf("https://x/siren-pc-$v.zip" to bytes, "https://x/siren-pc-$v.zip.sha256" to "$named  siren-pc-$v.zip\n".encodeToByteArray()))
    private fun updater(p: PcPlace, s: Shelf, key: java.security.PublicKey? = null) = PcUpdate(p, { it.run() }, "0.7.0", s, key)

    @Test fun `the newest release for the PC, and only a whole one`() {
        fun pick(vararg r: JSONObject) = PcUpdate.pick(JSONArray(r.toList()).toString(), "0.7.0")?.version
        assertNull("no release for the PC yet", pick(release("next-v3.9.0", Triple("siren-3.9.0.apk", 5, null))))
        assertNull(pick(whole("0.7.0"), whole("0.6.9"), whole("0.7.0-alpha.2")))
        assertEquals("0.10.0", pick(whole("0.9.0"), whole("0.10.0"), whole("0.10.0-alpha.1"), release("next-v9.0.0")))
        assertEquals("one without its checksum is not whole", "0.7.1", pick(whole("0.7.1"), release("pc-v0.8.0", Triple("siren-pc-0.8.0.zip", 5, null))))
        assertNull("a draft", pick(whole("0.8.0").put("draft", true)))
        assertNull("a name that is no version", pick(whole("9..\\..\\evil")))
    }

    @Test fun `versions are dates, each after those before it and after the old numbers`() {
        val asTheyCame = listOf("0.16.0", "26.1227.1", "26.1227.2", "26.1227.3", "26.1227.10", "26.1228.1", "26.1228.2", "26.1229.5", "27.0102.2", "27.0102.3", "27.0103.1", "27.0105.1", "27.0105.2", "27.1001.1")
        for ((i, a) in asTheyCame.withIndex()) for ((j, b) in asTheyCame.withIndex()) assertEquals("$a after $b", i > j, PcUpdate.newer(a, b))
        fun pick(now: String, vararg r: JSONObject) = PcUpdate.pick(JSONArray(r.toList()).toString(), now)?.version
        assertEquals("27.0105.1", pick("0.16.0", whole("0.17.0"), whole("27.0105.1"), whole("26.1227.10"), whole("26.1227.9")))
        assertNull(pick("27.0105.1", whole("26.1227.10"), whole("27.0105.1")))
    }

    @Test fun `only GitHub, only this project, only https`() {
        for (u in listOf("https://api.github.com/repos/IHAIVAL/siren/releases?per_page=100", "https://github.com/IHAIVAL/siren/releases/download/pc-v0.7.0/siren-pc-0.7.0.zip",
            "https://release-assets.githubusercontent.com/github-production-release-asset/1?sig=2")) assertTrue(u, PcUpdate.trusted(u))
        for (u in listOf("http://github.com/IHAIVAL/siren/releases/download/a.zip", "https://github.com/someone/siren/releases/download/a.zip", "https://github.com/IHAIVAL/siren/raw/main/a.zip",
            "https://github.com/IHAIVAL/siren/releases/../../../else/a.zip", "https://github.com.evil.example/IHAIVAL/siren/releases/a.zip", "https://github.com@evil.example/IHAIVAL/siren/releases/a.zip",
            "https://github.com:444/IHAIVAL/siren/releases/a.zip", "https://api.github.com/repos/someone/siren/releases", "file:///C:/a.zip", "nothing")) assertFalse(u, PcUpdate.trusted(u))
    }

    @Test fun `no release says simply that this is the latest`() {
        val s = Shelf()
        val u = updater(place(siren(File(root, "current"), "0.7.0")), s)
        assertEquals(Step.Idle, u.step.value)
        u.look()
        assertEquals(Step.Latest, u.step.value)
        assertFalse(u.known)
        s.gone = true
        u.look(quiet = true)
        assertEquals("nobody asked", Step.Latest, u.step.value)
        u.look()
        assertEquals(Why.REACH, (u.step.value as Step.Failed).why)
    }

    @Test fun `fetched after a press, waits for the next one, and is there after a restart too`() {
        val p = place(siren(File(root, "current"), "0.7.0"))
        val s = shelf("0.7.1", zip("0.7.1"))
        val u = updater(p, s)
        u.look()
        val r = (u.step.value as Step.Found).release
        assertTrue(u.known)
        assertEquals("nothing is fetched by itself", emptyList<String>(), s.opened)
        u.fetch(r)
        assertEquals(Step.Ready("0.7.1"), u.step.value)
        assertEquals("nothing is replaced by itself", "0.7.0", p.version())
        assertEquals(listOf("current", "new"), names(root))
        assertEquals("the app was closed instead", Step.Ready("0.7.1"), updater(p, s).step.value)

        var quit = 0
        val lines = ArrayList<String>()
        p.run = { at, line -> lines += "${at.name} " + line.drop(2).joinToString(" "); ended() }
        assertTrue(u.replace { quit++ })
        assertEquals(listOf("new --place ${ProcessHandle.current().pid()}"), lines)
        assertEquals(1, quit)
        assertEquals(true to listOf("current 0.7.1"), started(place(p.fresh)) { true })
        val then = place(p.current)
        then.tidy()
        assertEquals("0.7.1", then.version())
        assertFalse(p.fresh.exists())
    }

    @Test fun `a file that is not the one the release names is thrown away`() {
        val p = place(siren(File(root, "current"), "0.7.0"))
        val good = zip("0.7.1")
        fun outcome(s: Shelf, key: java.security.PublicKey? = null): Any {
            p.fresh.deleteRecursively()
            val u = updater(p, s, key)
            u.look()
            u.fetch((u.step.value as Step.Found).release)
            assertFalse(File(root, "fetched.zip").exists())
            return u.step.value.let { (it as? Step.Failed)?.why ?: it }
        }
        val bad = good.clone().also { it[good.size / 2] = (it[good.size / 2] + 1).toByte() }
        assertEquals("changed on the way", Why.WRONG, outcome(shelf("0.7.1", good).also { it.files["https://x/siren-pc-0.7.1.zip"] = bad }))
        assertEquals("cut short", Why.WRONG, outcome(shelf("0.7.1", good).also { it.files["https://x/siren-pc-0.7.1.zip"] = good.copyOf(good.size - 9) }))
        assertEquals("longer than it says", Why.WRONG, outcome(shelf("0.7.1", good).also { it.files["https://x/siren-pc-0.7.1.zip"] = good + 1 }))
        assertEquals("the release's own checksum is another", Why.WRONG, outcome(shelf("0.7.1", good, named = sum(bad))))
        assertEquals("GitHub's is another", Why.WRONG, outcome(shelf("0.7.1", good, digest = "sha256:" + sum(bad))))
        assertEquals("another version inside", Why.WRONG, outcome(shelf("0.7.1", zip("0.6.0"))))
        assertEquals("no Siren", Why.WRONG, outcome(shelf("0.7.1", ByteArray(500))))
        assertEquals("out of its folder", Why.WRONG, outcome(shelf("0.7.1", zip("0.7.1", mapOf("Siren/../../../evil.txt" to "x")))))
        assertFalse(File(dir, "evil.txt").exists())
        assertEquals("beside its folder", Why.WRONG, outcome(shelf("0.7.1", zip("0.7.1", mapOf("evil.txt" to "x")))))
        assertEquals("0.7.0", p.version())
        assertNull(p.ready())
        assertEquals("GitHub says nothing of its own", Step.Ready("0.7.1"), outcome(shelf("0.7.1", good, digest = null)))

        // (once there is a key: signed with it, or not at all)
        val keys = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
        assertEquals("not signed", Why.WRONG, outcome(shelf("0.7.1", good), keys.public))
        fun signed(by: java.security.PrivateKey) = shelf("0.7.1", good).also { s ->
            val sig = Signature.getInstance("Ed25519").run { initSign(by); update(good); sign() }
            s.files["https://x/siren-pc-0.7.1.zip.sig"] = Base64.getEncoder().encode(sig)
            s.list = "[" + JSONObject(s.list.removeSurrounding("[", "]")).also { it.getJSONArray("assets").put(JSONObject().put("name", "siren-pc-0.7.1.zip.sig").put("size", 88)
                .put("browser_download_url", "https://x/siren-pc-0.7.1.zip.sig")) } + "]"
        }
        assertEquals("signed by somebody else", Why.WRONG, outcome(signed(KeyPairGenerator.getInstance("Ed25519").generateKeyPair().private), keys.public))
        assertEquals(Step.Ready("0.7.1"), outcome(signed(keys.private), keys.public))
    }

    @Test fun `too much in a zip is not unpacked`() {
        val p = place(siren(File(root, "current"), "0.7.0"))
        val f = File(dir, "a.zip").apply { writeBytes(zip("0.7.1", mapOf("Siren/app/big" to "0".repeat(100_000)))) }
        try { p.unpack(f, "0.7.1", most = 50_000); fail("unpacked") } catch (_: IOException) {}
        assertNull(p.ready())
        p.unpack(f, "0.7.1")
        assertNotNull(p.ready())
    }
}

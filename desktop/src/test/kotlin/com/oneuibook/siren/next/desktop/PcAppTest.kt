package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.desktop.app.takeOver
import com.oneuibook.siren.next.desktop.app.report
import com.oneuibook.siren.next.desktop.app.LabelTry
import com.oneuibook.siren.next.desktop.screens.settings.clientIdIn
import android.content.FilePreferences
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.core.ffi.WavFile
import com.oneuibook.siren.next.core.ffi.coreVersion
import com.oneuibook.siren.next.core.ffi.writeTestWav
import com.oneuibook.siren.next.desktop.ffi.LabelPlace
import com.oneuibook.siren.next.desktop.ffi.MediaButton
import com.oneuibook.siren.next.desktop.ffi.SpotifyLabel
import com.oneuibook.siren.next.desktop.shell.PcActions
import com.oneuibook.siren.next.keep.ColourKeep
import com.oneuibook.siren.next.spotify.ApiError
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.SdkState
import com.oneuibook.siren.next.spotify.UrlHttp
import com.oneuibook.siren.next.spotify.soloist.InAppListener
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.RepeatMode
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ui.Glyph
import java.awt.EventQueue
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PcAppTest {
    @Before fun libraries() = Libraries.find()

    @Test fun `the phone's core answers here and hands over its sound`() {
        assertTrue(Regex("""\d+\.\d+\.\d+""").matches(coreVersion()))
        val f = File.createTempFile("siren", ".wav")
        try {
            writeTestWav(f.path)
            WavFile.open(f.path).use { w ->
                assertEquals(44_100u, w.info().sampleRate)
                assertTrue(w.read(4_410uL, 882u).any { it != 0.toByte() })
            }
        } finally { f.delete() }
    }

    private val dir: File = Files.createTempDirectory("siren").toFile()
    @After fun clear() { dir.deleteRecursively() }

    // ---- Spotify's player

    private class Account : SpotifyPc.Backend {
        override var signedIn = false
        var refusals = 0
        var token: () -> String = { "t".repeat(40) }
        var expired = 0
        override fun token() = token.invoke()
        override fun expire() { expired++ }
        override fun refused() { refusals++; signedIn = false }
        override fun returned(address: String) {}
    }
    private val account = Account()
    private val waits = ArrayList<() -> Unit>()
    private val spotify = SpotifyPc({ it.run() }, account) { ms, f -> if (ms == 0L) f() else waits += f }

    private fun state(id: String, paused: Boolean, ms: Long = 1200) =
        """{"id":"$id","uri":"spotify:track:$id","name":"Song $id","artists":[{"name":"Singer","uri":"spotify:artist:s"}],"album_name":"Album","paused":$paused,"position":$ms,"duration":200000,"context_uri":"spotify:playlist:p"}"""

    @Test fun `only what it should be goes into the page's scripts and Spotify's addresses`() {
        assertEquals("0123456789abcdef0123456789abcdef", clientIdIn("Client ID: 0123456789abcdef0123456789ABCDEF"))
        assertNull(clientIdIn("0123456789abcdef0123456789abcde"))
        assertNull(clientIdIn("0123456789abcdef0123456789abcdef0"))
        assertTrue(SpotifyPc.isToken("AQD-_" + "a1".repeat(60)))
        assertFalse(SpotifyPc.isToken("a".repeat(40) + "'"))
        assertFalse(SpotifyPc.isDevice("abc&x=1"))
        // (a device of an odd name is not taken)
        spotify.heard(listOf("ready", "abc&x=1"))
        assertTrue(spotify.step != SpotifyPc.Step.READY)
    }

    @Test fun `the player's words are handed on`() {
        val said = ArrayList<String>()
        spotify.listener = object : InAppListener {
            override fun onReady(deviceId: String) { said += "ready $deviceId" }
            override fun onState(state: SdkState) { said += "${state.trackId} ${if (state.paused) "stands" else "plays"}" }
            override fun onNoState() { said += "gone" }
            override fun onError(kind: String, message: String) { said += "$kind $message" }
        }
        spotify.heard(listOf("drm", "yes"))
        assertEquals(SpotifyPc.Step.SIGNED_OUT, spotify.step)
        spotify.heard(listOf("ready", "device1"))
        assertEquals(SpotifyPc.Step.READY to true, spotify.step to spotify.ready)
        spotify.heard(listOf("state", state("a", false)))
        spotify.heard(listOf("state", "no song"))
        spotify.heard(listOf("state", state("a", true)))
        spotify.heard(listOf("gone"))
        spotify.heard(listOf("error", "playback_error", "x"))
        assertEquals(listOf("ready device1", "a plays", "a stands", "gone", "playback_error x"), said)
        spotify.heard(listOf("not-ready", "device1"))
        assertFalse(spotify.ready)
    }

    @Test fun `the next song waits for the one playing to be quiet, and not for ever`() {
        spotify.heard(listOf("ready", "device1"))
        val sent = ArrayList<String>()
        // (nothing sounds here: at once)
        spotify.switchTrack(false, "a") { sent += "b" }
        assertEquals(listOf("b"), sent)
        spotify.switchTrack(true, "b") { sent += "c" }
        assertEquals(1, sent.size)
        spotify.heard(listOf("faded", "out"))
        spotify.heard(listOf("faded", "out"))
        assertEquals(listOf("b", "c"), sent)
        waits.clear()
        spotify.switchTrack(true, "c") { sent += "d" }
        waits.toList().forEach { it() }
        assertEquals(listOf("b", "c", "d"), sent)
    }

    @Test fun `a place Spotify will not play from is played as its songs, and a refusal is told`() {
        val asked = CopyOnWriteArrayList<String>()
        var refuse: (String) -> String? = { if ("context_uri" in it) "CONTEXT_DISALLOW" else null }
        val app = app(http = Http { method, url, _, body ->
            if (url.startsWith("https://accounts.spotify.com/")) HttpResponse(200, """{"access_token":"AT","expires_in":3600}""")
            else if ("/me/player/play" !in url) HttpResponse(404, """{"error":{"status":404,"message":"none"}}""")
            else { asked += "$method $url $body"; refuse(body.orEmpty())?.let { HttpResponse(403, """{"error":{"status":403,"message":"no","reason":"$it"}}""") } ?: HttpResponse(204, "") }
        })
        val was = SecureVault.seal
        SecureVault.seal = object : SecureVault.Seal { override fun seal(plain: String) = plain; override fun open(sealed: String) = sealed }
        try {
            app.auth.switchClient("client123")
            SecureVault.put(app.prefs, "refresh_token", "RT")
            app.spotify.heard(listOf("ready", "device1"))
            EventQueue.invokeAndWait { app.play.playContext("spotify:album:x", "spotify:track:b", listOf("spotify:track:a", "spotify:track:b"), 1) }
            waitFor("the songs asked for") { asked.size >= 2 }
            assertTrue(asked[0], asked[0].startsWith("PUT ") && "device_id=device1" in asked[0] && "context_uri" in asked[0])
            assertTrue(asked[1], """"uris":["spotify:track:a","spotify:track:b"]""" in asked[1] && "context_uri" !in asked[1])
            assertNull(app.said)
            refuse = { "PREMIUM_REQUIRED" }
            EventQueue.invokeAndWait { app.play.playUris(listOf("spotify:track:a"), 0) }
            waitFor("word of it") { app.said != null }
            assertTrue(app.said, "Premium" in app.said!!)
        } finally { SecureVault.seal = was; app.close() }
    }

    @Test fun `the sign-in is dropped when Spotify refuses it, not when it is out of reach`() {
        account.signedIn = true
        account.token = { throw java.io.IOException("away") }
        spotify.heard(listOf("token"))
        account.token = { throw ApiError(503, "busy") }
        spotify.heard(listOf("token"))
        // (the developer app was refused, not the user)
        account.token = { throw ApiError(400, "token 400 Invalid client", "invalid_client") }
        spotify.heard(listOf("token"))
        assertEquals(0, account.refusals)
        // (a refresh token Spotify takes no more, as SpotifyAuth says it)
        account.token = { throw ApiError(401, "not logged in", "login") }
        spotify.heard(listOf("token"))
        assertEquals(1, account.refusals)
        assertEquals(SpotifyPc.Step.SIGNED_OUT, spotify.step)
        // (a token Spotify's player does not take is not kept)
        spotify.heard(listOf("error", "authentication_error", "Invalid token"))
        assertEquals(1, account.expired)
    }

    // ---- the whole app

    private fun app(name: String = "app", http: Http = UrlHttp): PcApp { var a: PcApp? = null; EventQueue.invokeAndWait { a = PcApp(File(dir, name), http) }; return a!! }

    private fun waitFor(what: String, done: () -> Boolean) {
        val until = System.nanoTime() + 20_000_000_000
        while (!done()) { if (System.nanoTime() > until) throw AssertionError(what); Thread.sleep(20) }
        EventQueue.invokeAndWait {}
    }

    private fun songs(): List<String> {
        val f = File(dir, "music/Singer/Album").apply { mkdirs() }
        writeTestWav(File(f, "02 - Second.wav").path)
        writeTestWav(File(f, "01 - First.wav").path)
        return listOf(File(dir, "music").path)
    }

    @Test fun `what the user sends carries no song, folder or return address`() {
        val app = app()
        try {
            app.folders.useFolders(listOf(File(dir, "Secret Folder").path))
            app.spotify.heard(listOf("ready", "device1"))
            app.spotify.heard(listOf("state", state("a", false).replace("Song a", "Secret Song")))
            waitFor("the song") { app.store.value.track?.title == "Secret Song" }
            app.spotify.signedIn("sirenmusic://callback?code=abc'")
            waitFor("its end") { !app.spotify.ready }
            val r = app.report()
            assertFalse(r, "Secret" in r || "Singer" in r || "code=" in r)
            assertTrue(r, "Siren PC $VERSION" in r)
        } finally { app.close() }
    }

    @Test fun `a move to its place that did not happen stays told, with the file that was missing`() {
        val app = app()
        try {
            assertNull(app.own.notPlaced)
            app.own.fellBack("app/songs-1.2.jar")
            assertTrue(app.own.notPlaced!!, "songs-1.2.jar" in app.own.notPlaced!!)
            assertTrue(app.report(), "place: fell back (songs-1.2.jar)" in app.report())
            app.own.fellBack(null)
            assertTrue(app.report(), "place: fell back (the new one did not open)" in app.report())
        } finally { app.close() }
    }

    private object Breaks { init { error("C:\\Users\\Secret") }; fun use() {} }

    @Test fun `what could not be loaded is told by its name, and nothing else is`() {
        assertEquals("NoClassDefFoundError: io/ktor/events/Events < ClassNotFoundException: io.ktor.events.Events",
            Pc.words(NoClassDefFoundError("io/ktor/events/Events").apply { initCause(ClassNotFoundException("io.ktor.events.Events")) }))
        runCatching { Breaks.use() }
        val again = Pc.words(runCatching { Breaks.use() }.exceptionOrNull()!!)
        assertTrue(again, again.startsWith("NoClassDefFoundError: Could not initialize class ${Breaks::class.java.name} < ExceptionInInitializerError: java.lang.IllegalStateException"))
        assertFalse(again, "Secret" in again)
        assertFalse("Secret" in Pc.words(java.io.FileNotFoundException("C:\\Users\\Secret\\x.jar")))
        val there = File(dir, "a-1.jar").apply { writeText("x") }
        assertEquals("1, all there", Pc.files(listOf(there)))
        assertEquals("2, b-2.jar missing", Pc.files(listOf(there, File(dir, "Secret/b-2.jar"))))
    }

    @Test fun `the look for Spotify's label tells where it is, and no other text`() {
        val at = LabelPlace("Lossless", false, 21u, 50020, 0.5f, 0.954f)
        assertEquals("1200 elements, 640 ms, found 1 [Lossless in 21 letters, 50020, 50:95]", LabelTry.words(SpotifyLabel(true, false, 1200u, 640u, listOf(at))))
        assertEquals("no Spotify window", LabelTry.words(SpotifyLabel(false, false, 0u, 0u, emptyList())))
    }

    @Test fun `a folder becomes albums, and is there again at the next start`() {
        val at = songs()
        val app = app()
        try {
            app.folders.useFolders(at)
            waitFor("the songs") { app.library.songs.size == 2 && app.folders.scan.value.unread == null }
            val l = app.library.songs.sortedBy { it.trackNo }
            assertEquals(listOf("First", "Second"), l.map { it.title })
            assertEquals(listOf("Album"), l.map { it.album }.distinct())
            assertEquals(1, l.map { it.albumKey }.distinct().size)
        } finally { app.close() }
        val again = app()
        try { assertEquals(at, again.folders.scan.value.folders) } finally { again.close() }
    }

    @Test fun `the version the app says is the one it is built as`() {
        assertTrue(File("build.gradle.kts").readLines().contains("version = \"$VERSION\""))
        assertTrue("siren-pc-$VERSION-" in File("../.github/workflows/pc-probe.yml").readText())
    }

    /** (File.renameTo leaves the old file there on Windows: what came later was lost at the next start.) */
    @Test fun `what is kept a second time takes the first one's place`() {
        val f = File(dir, "keep/colours.json")
        val k = ColourKeep(f)
        k.put("a", intArrayOf(1)); k.flush()
        k.put("b", intArrayOf(2)); k.flush()
        assertEquals(2, ColourKeep(f).size())
    }

    @Test fun `a file and a Spotify song take turns in the one player`() {
        val app = app(http = Http { _, url, _, _ ->
            if (url.startsWith("https://accounts.spotify.com/")) HttpResponse(200, """{"access_token":"AT","expires_in":3600}""") else HttpResponse(204, "")
        })
        val was = SecureVault.seal
        SecureVault.seal = object : SecureVault.Seal { override fun seal(plain: String) = plain; override fun open(sealed: String) = sealed }
        try {
            app.auth.switchClient("client123")
            SecureVault.put(app.prefs, "refresh_token", "RT")
            app.folders.useFolders(songs())
            waitFor("the songs") { app.library.songs.size == 2 && app.folders.scan.value.unread == null }
            val l = app.library.songs.sortedBy { it.trackNo }
            EventQueue.invokeAndWait { app.play.playLocal(l, 0, l[0].albumKey, "Album") }
            waitFor("the file") { app.store.value.track?.id == l[0].trackId && app.store.value.fileQuality != null }
            app.store.value.let { s ->
                assertEquals(listOf(l[1].trackId), s.upNext.map { it.id })
                assertEquals(ContextKind.ALBUM to "Album", s.context.kind to s.context.name)
                assertEquals("PCM", s.fileQuality!!.codec)
            }
            EventQueue.invokeAndWait { app.play.cycleRepeat() }
            assertEquals(RepeatMode.ALL, app.store.value.repeat)
            // (played here from the phone)
            app.spotify.heard(listOf("ready", "device1"))
            // (said of a song that stops for the file: nothing changes)
            app.spotify.heard(listOf("state", state("a", false)))
            EventQueue.invokeAndWait {}
            assertTrue(app.local.owns)
            Thread.sleep(3100)
            app.spotify.heard(listOf("state", state("a", false)))
            app.spotify.heard(listOf("state", state("a", false, 1500)))
            waitFor("Spotify's") { app.store.value.track?.title == "Song a" }
            assertFalse(app.local.owns)
            assertEquals(0L, app.voices.positionMs())
            assertNull(app.store.value.fileQuality)
            assertTrue(app.store.value.playback.playing)
            // (what the files' player still has to say is not shown)
            EventQueue.invokeAndWait { app.browse.logout(PcActions(app, {}) {}) }
            assertNull(app.store.value.track)
        } finally { SecureVault.seal = was; app.close() }
    }

    @Test fun `the song from the folder is there at the next start, standing where it was`() {
        val at = songs()
        val app = app()
        try {
            app.folders.useFolders(at)
            waitFor("the songs") { app.library.songs.size == 2 && app.folders.scan.value.unread == null }
            EventQueue.invokeAndWait { app.play.playLocal(app.library.songs.sortedBy { it.trackNo }, 0) }
            waitFor("the file") { app.store.value.track?.title == "First" && app.store.value.playback.durationMs > 0 }
        } finally { EventQueue.invokeAndWait { app.close() } }
        val again = app()
        try {
            again.folders.load { EventQueue.invokeLater { again.local.restore() } }
            waitFor("the song") { again.store.value.track?.title == "First" }
            assertFalse(again.store.value.playback.playing)
            assertEquals(listOf("Second"), again.store.value.upNext.map { it.title })
        } finally { again.close() }
    }

    @Test fun `where the song is goes into a file of its own, not into the one with the sign-ins`() {
        val at = songs()
        val app = app()
        try {
            app.folders.useFolders(at)
            waitFor("the songs") { app.library.songs.size == 2 && app.folders.scan.value.unread == null }
            EventQueue.invokeAndWait { app.play.playLocal(app.library.songs.sortedBy { it.trackNo }, 0) }
            waitFor("the place") { app.getSharedPreferences("siren_place", 0).contains("lq_pos") }
        } finally { EventQueue.invokeAndWait { app.close() } }
    }

    @Test fun `what the phone plays is shown as the phone's, and a file here takes its place`() {
        val app = app()
        try {
            app.folders.useFolders(songs())
            waitFor("the songs") { app.library.songs.size == 2 && app.folders.scan.value.unread == null }
            EventQueue.invokeAndWait {
                app.connect.applyApi(JSONObject("""{"device":{"id":"phone1","name":"폰","type":"Smartphone","is_active":true,"is_restricted":false,"volume_percent":50},
                    "is_playing":true,"progress_ms":1000,"currently_playing_type":"track","shuffle_state":false,"repeat_state":"off",
                    "item":{"type":"track","id":"a","uri":"spotify:track:a","name":"Song a","duration_ms":200000,"artists":[{"name":"Singer","id":"s"}],"album":{"id":"b","name":"Album","images":[]}}}"""), 0)
            }
            app.store.value.output.run { assertEquals(Triple("폰", "Smartphone", true), Triple(name, type, remote)) }
            assertEquals(Glyph.DEVICE_PHONE, app.glyphOf(app.store.value.output.type))
            EventQueue.invokeAndWait { app.play.playLocal(app.library.songs, 0) }
            waitFor("the file") { app.store.value.track?.id?.source == Source.LOCAL }
            assertFalse(app.store.value.output.remote)
        } finally { app.close() }
    }

    @Test fun `repeat and shuffle show what was pressed`() {
        val app = app()
        try {
            app.folders.useFolders(songs())
            waitFor("the songs") { app.library.songs.size == 2 && app.folders.scan.value.unread == null }
            EventQueue.invokeAndWait { app.play.playLocal(app.library.songs, 0) }
            waitFor("the file") { app.store.value.track != null }
            EventQueue.invokeAndWait { app.play.cycleRepeat(); app.play.toggleShuffle() }
            repeat(2) { EventQueue.invokeAndWait {} }
            assertEquals(RepeatMode.ALL to true, app.store.value.repeat to app.store.value.shuffle)
        } finally { app.close() }
    }

    @Test fun `what 0,1 kept is this version's too, once`() {
        val vault = PcVault(File(dir, "vault"), { it.reversedArray() }, { it.reversedArray() })
        val settings = PcSettings(File(dir, "settings"))
        val prefs = FilePreferences(null)
        val token = "AQ" + "x".repeat(100)
        vault.set("spotify_client", "0123456789abcdef0123456789abcdef"); vault.set("spotify_refresh", token)
        settings["music_folders"] = "C:\\Music\nD:\\More"
        val was = SecureVault.seal
        SecureVault.seal = object : SecureVault.Seal { override fun seal(plain: String) = plain.reversed(); override fun open(sealed: String) = sealed.reversed() }
        try {
            takeOver(vault, settings, prefs)
            assertEquals(token, SecureVault.get(prefs, "refresh_token"))
            assertFalse(token in prefs.getString("refresh_token", "")!!)
            assertEquals("0123456789abcdef0123456789abcdef", prefs.getString("client_id", ""))
            assertEquals("C:\\Music\nD:\\More", prefs.getString(PcLibrary.FOLDERS, ""))
            assertNull(vault["spotify_refresh"]); assertNull(settings["music_folders"])
            // (signed out since: the next start brings nothing back)
            SecureVault.remove(prefs, "refresh_token")
            takeOver(vault, settings, prefs)
            assertFalse(SecureVault.has(prefs, "refresh_token"))
        } finally { SecureVault.seal = was }
    }

    @Test fun `a media key does what it says once, whatever Windows believes`() {
        val on = PlayerState(track = Track(TrackId("local:net.1"), "노래", "가수"), playback = Playback(playing = true))
        val off = on.copy(playback = on.playback.copy(playing = false))
        assertEquals(MediaKeys.Act.TOGGLE, MediaKeys.act(MediaButton.PAUSE, on))
        assertEquals(MediaKeys.Act.NONE, MediaKeys.act(MediaButton.PLAY, on))
        assertEquals(MediaKeys.Act.TOGGLE, MediaKeys.act(MediaButton.PLAY, off))
        assertEquals(MediaKeys.Act.NONE, MediaKeys.act(MediaButton.PAUSE, off))
        assertEquals(MediaKeys.Act.NEXT, MediaKeys.act(MediaButton.NEXT, off))
        assertEquals(MediaKeys.Act.NONE, MediaKeys.act(MediaButton.NEXT, PlayerState()))
    }
}

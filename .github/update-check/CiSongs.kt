package com.oneuibook.siren.next.ci

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.core.CoreNet
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.local.ofYtm
import com.oneuibook.siren.next.playback.EventLogs
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.spotify.InAppTrace
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmStream
import com.oneuibook.siren.next.ytm.codec
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * One song of each source in the shrunk APK on an emulator (.github/update-check): a file of this phone, a YouTube Music song
 * past its first minute (signed out, from YouTube itself), the made-up Spotify of [CiSpotify], a shared playlist of all
 * three, and the lyrics' and YouTube Music's searches over the core's own network. Lines: `songs PASS|FAIL|INFO …`.
 * NET: what needs an outside service, which may turn a data centre away; said, never counted as the app's fault.
 */
object CiSongs {
    private const val TAG = "SirenCI"
    private var failed = 0
    private fun say(s: String) = Log.i(TAG, "songs $s")
    private fun check(ok: Boolean, what: String) { if (!ok) failed++; say((if (ok) "PASS " else "FAIL ") + what) }
    private fun net(ok: Boolean, what: String) = say((if (ok) "PASS " else "NET ") + what)
    private fun waitFor(ms: Long, f: () -> Boolean): Long {
        val t = SystemClock.elapsedRealtime()
        while (SystemClock.elapsedRealtime() - t < ms) { if (f()) return SystemClock.elapsedRealtime() - t; Thread.sleep(50) }
        return -1
    }
    private fun ui(f: () -> Unit) {
        val c = CountDownLatch(1); Handler(Looper.getMainLooper()).post { runCatching(f).onFailure { check(false, "threw " + Log.getStackTraceString(it).replace('\n', '|')) }; c.countDown() }
        c.await(20, TimeUnit.SECONDS)
    }

    private fun trace(i: Int) {
        for ((what, log) in listOf("state" to InAppTrace.states, "command" to InAppTrace.commands, "answer" to InAppTrace.answers, "connect" to EventLogs.connect, "keys" to EventLogs.mediaKeys))
            log.lines().takeLast(12).forEach { say("INFO   over $i $what $it") }
    }

    fun start(app: SirenApp) {
        if (!Ci.on) return
        thread(name = "songs") {
            runCatching { run(app) }.onFailure { check(false, "stopped " + Log.getStackTraceString(it).replace('\n', '|')) }
            say("done failed=$failed")
        }
    }

    /**
     * The core's very first requests, several at the same moment (a start of the app): `race done` when all have answered.
     * The first check of 3.13.0 stood still for good at its first search, which asks two at once.
     */
    fun race() {
        if (!Ci.on) return
        thread(name = "race") {
            val t = SystemClock.elapsedRealtime()
            val said = java.util.concurrent.ConcurrentLinkedQueue<String>()
            val all = (1..3).map { i -> thread(name = "race $i") {
                val r = runCatching { if (i == 3) CoreNet.send("GET", "https://lrclib.net/api/search?q=yorushika").code.toString() else Ytm.catalog.search("Rick Astley $i").songs.size.toString() }
                said += "$i:" + (r.getOrNull() ?: r.exceptionOrNull().toString())
            } }
            all.forEach { it.join() }
            Log.i(TAG, "race done in ${SystemClock.elapsedRealtime() - t} ms $said")
        }
    }

    private fun run(app: SirenApp) {
        fun title() = app.store.value.track?.title
        fun on() = app.store.value.playback.playing
        fun pos() = app.store.value.playback.positionAt(SystemClock.elapsedRealtime())
        fun now() = "${title()} at ${pos()} ms, playing ${on()}"

        // the core's own network by itself first: the certificates are judged by the phone
        for (u in listOf("https://music.youtube.com/generate_204", "https://lrclib.net/api/search?q=yorushika", "https://api.spotify.com/v1/me")) {
            say("INFO asking " + u.substringAfter("//").substringBefore('/'))
            val a = runCatching { CoreNet.send("GET", u) }
            net(a.isSuccess, "the core's network to ${u.substringAfter("//").substringBefore('/')}: ${a.getOrNull()?.code} ${a.exceptionOrNull()}")
        }

        say("INFO searching YouTube Music, first of all")
        val early = runCatching { Ytm.catalog.search("Rick Astley Never Gonna Give You Up") }
        net(early.getOrNull()?.songs?.isNotEmpty() == true, "YouTube Music search at the start: ${early.getOrNull()?.songs?.size} songs, ${early.exceptionOrNull()}")

        // (the app may have looked before Android had listed the files)
        app.library.reload {}
        Thread.sleep(5_000)
        app.library.reload {}
        check(waitFor(60_000) { app.library.songs.count { it.title.startsWith("Lab ") } >= 3 } >= 0, "phone library: ${app.library.songs.map { it.title }}")
        val files = app.library.songs.filter { it.title.startsWith("Lab ") }.sortedBy { it.title }
        if (files.size < 3) return
        // each file format, then the screen off while one plays on
        for (f in files) {
            ui { app.play.playLocal(listOf(f), 0, null, "lab") }
            check(waitFor(20_000) { title() == f.title && on() && pos() > 3_000 } >= 0, "phone song ${f.title}: ${now()}")
        }
        ui { app.play.playLocal(files, 0, null, "lab") }
        waitFor(20_000) { title() == files[0].title && on() && pos() > 1_000 }
        ui { app.play.seek(files[0].durationMs - 8_000) }
        check(waitFor(30_000) { title() == files[1].title && on() && pos() > 2_000 } >= 0, "goes on to the next song by itself: ${now()}")
        say("SCREEN off")
        Thread.sleep(75_000)
        check(on() && pos() > 60_000 || title() != files[1].title && on(), "after 75 s with the screen off: ${now()}")
        say("SCREEN on")
        Thread.sleep(4_000)

        // YouTube Music, signed out
        say("INFO searching YouTube Music")
        val found = runCatching { Ytm.catalog.search("ヨルシカ だから僕は音楽を辞めた") }
        net(found.getOrNull()?.songs?.isNotEmpty() == true, "YouTube Music search: ${found.getOrNull()?.songs?.size} songs, ${found.exceptionOrNull()}")
        val y = found.getOrNull()?.songs?.firstOrNull()?.let { LocalSong.ofYtm(it) }
            ?: LocalSong.ofYtm("dQw4w9WgXcQ", "Never Gonna Give You Up", "Rick Astley", "", 213_000, "", "", "")
        say("INFO asking for the audio of ${y.title}")
        val at = runCatching { YtmStream.resolve(y.ytm!!) }
        net(at.getOrNull() != null, "YouTube Music audio of ${y.title}: ${at.getOrNull()?.codec}, ${at.exceptionOrNull()}")
        if (at.getOrNull() != null) {
            ui { app.play.playLocal(listOf(y), 0, null, "lab") }
            net(waitFor(30_000) { title() == y.title && on() && pos() > 2_000 } >= 0, "YouTube Music song starts: ${now()}")
            net(waitFor(100_000) { title() == y.title && pos() > 75_000 } >= 0 && on(), "YouTube Music song past a minute: ${now()}")
        }

        // Spotify: the made-up one (no account here)
        ui { app.spotify.playContext(CiSpotify.ALBUM_URI, CiSpotify.trackUri(0), CiSpotify.uris(), 0) }
        check(waitFor(40_000) { app.store.value.track?.id == TrackId("spotify:t1") && on() && pos() > 3_000 } >= 0, "made-up Spotify song: ${now()}")

        // from Spotify straight to a song of this phone, over and over, in the ways a person does it: it plays on
        // (3.14.0's first check: in the shared playlist of three it stopped after 1.3 s, once)
        val ways = listOf("paused, then a shared playlist of three", "paused, then the song", "the song while Spotify plays", "the song while Spotify is still starting")
        val fine = IntArray(ways.size)
        val three = app.playlists.create("이어", "")!!
        app.playlists.addEntries(three.id, listOfNotNull(UnifiedPlaylists.Entry.fromItem(LocalLibrary.item(files[0])),
            app.store.value.track?.let { UnifiedPlaylists.Entry.fromTrack(it, CiSpotify.trackUri(0)) }, UnifiedPlaylists.Entry.fromItem(LocalLibrary.item(files[2]))))
        for (i in 0 until 20) {
            val way = if (i % 2 == 0) 0 else 1 + i / 2 % 3
            ui { app.spotify.playContext(CiSpotify.ALBUM_URI, CiSpotify.trackUri(0), CiSpotify.uris(), 0) }
            if (way == 3) Thread.sleep(listOf(30L, 120, 250, 400, 600)[i / 6 % 5])
            else if (waitFor(20_000) { app.store.value.track?.id == TrackId("spotify:t1") && on() && pos() in 1_500..60_000 } < 0) { check(false, "over $i: Spotify does not start: ${now()}"); trace(i); continue }
            if (way < 2) ui { app.play.toggle() }
            ui { if (way == 0) app.mixed.play(app.playlists.get(three.id)!!, 0, false) else app.play.playLocal(listOf(files[0]), 0, null, "lab") }
            if (waitFor(9_000) { title() == files[0].title && on() && pos() > 4_000 } >= 0) fine[way]++ else { check(false, "over $i, ${ways[way]}: ${now()}"); trace(i) }
        }
        say("INFO from Spotify to a song of this phone, plays on: " + ways.indices.joinToString { "${ways[it]} ${fine[it]} of ${(0 until 20).count { i -> (if (i % 2 == 0) 0 else 1 + i / 2 % 3) == it }}" })
        app.playlists.delete(three.id)
        // A Spotify song asked for, a phone song right after it, and Spotify's sound only then (its page made slow here): it
        // takes the audio focus, is paused again, and the phone's song plays on. (Without having been asked for, a start on
        // Spotify is one from another device and takes over: the page's own resume() here does)
        var back = 0
        for (i in 0 until 10) {
            val wait = 1_500 + i * 600
            ui { CiSpotify.page("(function(){var f=window.ciWas||window.ciLoad;window.ciWas=f;window.ciLoad=function(o){o.play?setTimeout(function(){f(o)},$wait):f(o)}})()") }
            ui { app.spotify.playContext(CiSpotify.ALBUM_URI, CiSpotify.trackUri(0), CiSpotify.uris(), 0) }
            Thread.sleep(700)
            ui { app.play.playLocal(listOf(files[0]), 0, null, "lab") }
            waitFor(9_000) { title() == files[0].title && on() && pos() > 300 }
            val fell = waitFor(wait + 1_500L) { !on() }
            if (waitFor(12_000) { title() == files[0].title && on() && pos() > 5_000 } >= 0) back++ else { check(false, "late $i: ${now()}"); trace(i) }
            say("INFO late $i, $wait ms: silent after $fell ms, then ${now()}")
            ui { if (on()) app.play.toggle() }
        }
        ui { CiSpotify.page("window.ciLoad=window.ciWas") }
        say("INFO a phone song that Spotify's late sound silenced plays on: $back of 10")
        // started on Spotify from elsewhere (the page's own resume()): it takes over from the phone's song
        ui { app.play.playLocal(listOf(files[0]), 0, null, "lab") }
        waitFor(9_000) { title() == files[0].title && on() && pos() > 6_000 }
        ui { CiSpotify.page("window.sirenPlayer && window.sirenPlayer.resume()") }
        check(waitFor(20_000) { app.store.value.track?.id?.value?.startsWith("spotify:") == true && on() } >= 0, "Spotify started from elsewhere takes over: ${now()}")
        ui { app.spotify.playContext(CiSpotify.ALBUM_URI, CiSpotify.trackUri(0), CiSpotify.uris(), 0) }
        waitFor(20_000) { app.store.value.track?.id == TrackId("spotify:t1") && on() && pos() in 1_500..60_000 }

        // a shared playlist of the sources: the next song of another source by itself
        val pl = app.playlists.create("섞인 목록", "")!!
        val sp = app.store.value.track?.let { UnifiedPlaylists.Entry.fromTrack(it, CiSpotify.trackUri(0)) }
        val rows = listOfNotNull(UnifiedPlaylists.Entry.fromItem(LocalLibrary.item(files[0])), sp, UnifiedPlaylists.Entry.fromItem(LocalLibrary.item(files[2])))
        app.playlists.addEntries(pl.id, rows)
        ui { app.play.toggle() }
        ui { app.mixed.play(app.playlists.get(pl.id)!!, 0, false) }
        check(waitFor(30_000) { title() == files[0].title && on() && pos() > 2_000 } >= 0, "mixed list, a phone song first: ${now()}")
        ui { app.play.next() }
        check(waitFor(30_000) { title() == sp?.title && on() && pos() > 2_000 } >= 0, "mixed list, then the Spotify one: ${now()}")
        ui { app.play.next() }
        check(waitFor(30_000) { title() == files[2].title && on() && pos() > 2_000 } >= 0, "mixed list, then the phone again: ${now()}")
        ui { if (on()) app.play.toggle() }
        app.playlists.delete(pl.id)

        // lyrics, over the core's network and the phone's own certificate check
        for ((artist, name, ms) in listOf(Triple("ヨルシカ", "だから僕は音楽を辞めた", 243_000L), Triple("Rick Astley", "Never Gonna Give You Up", 213_000L), Triple("아이유", "밤편지", 253_000L))) {
            val t = Track(TrackId("spotify:ciSongsLyrics000000001"), name, artist, "", ms)
            val l = runCatching { app.lyricsLink.search(t, "$artist $name") }
            net(l.getOrNull()?.isNotEmpty() == true, "lyrics search $name: ${l.getOrNull()?.groupingBy { it.provider }?.eachCount()} ${l.exceptionOrNull()}")
        }
    }
}

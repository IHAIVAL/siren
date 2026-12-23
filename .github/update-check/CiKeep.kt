package com.oneuibook.siren.next.ci

import android.os.Handler
import android.os.Looper
import android.util.Log
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsPins
import com.oneuibook.siren.next.net.NetServer
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.state.TrackId
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * What an update must not lose (.github/update-check): `keepseed` writes the user's things with the older version's own
 * code, `keepread` says on the log what this version reads of them, one `keep <what>=<value>` line each. Copied into both
 * versions' sources by the check's own workflow only; no build that people get has this file.
 */
object CiKeep {
    private const val TAG = "SirenCI"
    private const val PIN = "ciKeepPinnedSong000001"
    private const val NONE = "ciKeepNoLyrics00000001"

    private fun say(s: String) = Log.i(TAG, "keep $s")
    private fun sha(s: String?) = if (s == null) "null" else
        MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }.take(16) + "/" + s.length
    private fun <T> ui(f: () -> T): T {
        val c = CountDownLatch(1); var r: Result<T>? = null
        Handler(Looper.getMainLooper()).post { r = runCatching(f); c.countDown() }
        check(c.await(20, TimeUnit.SECONDS)) { "main thread busy" }
        return r!!.getOrThrow()
    }

    fun start(app: SirenApp, seed: Boolean) {
        if (!Ci.on) return
        thread(name = "keep") {
            runCatching { if (seed) seed(app); read(app) }.onFailure { say("FAIL " + Log.getStackTraceString(it).replace('\n', '|')) }
            say("done")
        }
    }

    private fun songs() = (1..40).map { i ->
        when (i % 3) {
            0 -> UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_YTM, "ciKeepYtm%02d".format(i), "ytm:ciKeepYtm%02d".format(i), "유튜브 $i", "ヨルシカ", "だから僕は", durationMs = 200_000L + i)
            1 -> UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_LOCAL, "${1000 + i}", "content://media/external/audio/media/${1000 + i}", "내 파일 $i", "아이유", "앨범 \"따옴표\"", durationMs = 180_000L + i)
            else -> UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_SPOTIFY, "ciKeepSpotifySong%05d".format(i), "spotify:track:ciKeepSpotifySong%05d".format(i), "스포티 $i 🎵", "10cm", "4.0",
                "https://i.scdn.co/image/keep$i", isrc = "KRA3817${10000 + i}", durationMs = 190_000L + i)
        }
    }

    private fun seed(app: SirenApp) {
        val pl = app.playlists
        val a = pl.create("출근길 🚗", "아침에 듣는 것")!!
        pl.addEntries(a.id, songs())
        pl.moveTrack(a.id, 0, 7); pl.removeTrack(a.id, 3)
        val b = pl.create("다른 목록", "")!!
        pl.addEntries(b.id, songs().take(5)); pl.rename(b.id, "이름 바꾼 목록", "설명")
        pl.setCover(b.id, songs()[1].art)
        val gone = pl.create("지울 목록", "")!!; pl.delete(gone.id)
        songs().take(12).forEach { pl.toggleLiked(it) }
        pl.toggleLiked(songs()[0])
        ui { app.link.newGroup(); app.link.setName("시험 폰"); app.link.setOn(true) }
        ui { app.lyricOffsets.setShift(TrackId("spotify:" + PIN), 1_250L) }
        app.lyricPins.write(PIN, LyricsPins.Entry("lrclib", "4242", "곡", "가수", 201_000,
            Lyrics(listOf(Line(1_000, text = "첫 줄"), Line(5_500, text = "다음 줄")), true, "LRCLIB")))
        app.lyricPins.writeNone(NONE)
        // (a shared folder: the one kind 3.8.3 knows, the official version people have)
        ui { app.net.save(NetServer("0000beef", NetServer.SMB, "거실 NAS", "nas.invalid", 445, "music", listOf("음악"), "siren"), "비밀번호!") }
        app.getSharedPreferences("siren", 0).edit().putString("keep_text", "한글 \"값\"").putInt("keep_int", 7).commit()
        Thread.sleep(4_000)
    }

    private fun read(app: SirenApp) {
        val pl = app.playlists
        // (the liked songs' list last changes its order with a like: the rows are said in their order)
        // (Spotify's own liked songs come into the app's after them, as they should: since 3.15.0 a short list at once, not a
        // minute later. The made-up Spotify's are told apart by their ids and said on a line of their own.)
        for (p in pl.list().sortedBy { it.id }) {
            val rows = p.tracks.filter { p.id != UnifiedPlaylists.LIKED_ID || it.source != UnifiedPlaylists.SRC_SPOTIFY || it.id.startsWith("ciKeep") }
            if (rows.size < p.tracks.size) say("came in: ${p.tracks.size - rows.size} of Spotify's own likes, after the others: ${p.tracks.take(rows.size) == rows}")
            say("playlist ${p.id}=${p.name.replace(' ', '_')} songs=${rows.size} cover=${sha(p.coverArt())} rows=" +
                sha(rows.joinToString("\n") { listOf(it.source, it.id, it.uri, it.title, it.artist, it.album, it.art, it.isrc, it.durationMs, it.rid, it.at, it.dev).joinToString("|") }))
        }
        say("likes=" + songs().map { if (pl.isLiked(it.trackId())) '1' else '0' }.joinToString(""))
        val prefs = app.getSharedPreferences("siren", 0)
        say("link id=${sha(app.link.myId)} on=${app.link.on} paired=${app.link.paired()} name=${app.link.name().replace(' ', '_')} secret=${sha(SecureVault.get(prefs, "link_secret"))}")
        say("spotify login=${sha(SecureVault.get(prefs, "refresh_token"))}")
        ui { app.lyricOffsets.follow(listOf(TrackId("spotify:" + PIN))) }
        say("offset=" + ui { app.lyricOffsets.shiftOf(TrackId("spotify:" + PIN)) })
        app.lyricPins.read(PIN).let { e -> say("pin=${e?.provider}/${e?.id}/${e?.title}/${e?.artist}/${e?.durationMs} lines=" + e?.lyrics?.lines?.joinToString("+") { "${it.startMs}:${it.text}" }?.replace(' ', '_')) }
        say("none=" + app.lyricPins.read(NONE)?.none)
        say("server=" + app.net.sources.get("0000beef")?.let { "${it.kind}/${it.name}/${it.host}/${it.port}/${it.share}/${it.folders}/${it.user}".replace(' ', '_') } + " password=" + sha(app.net.sources.password("0000beef")))
        say("sending=" + app.sync.pending())
        for ((k, v) in prefs.all.toSortedMap()) say("pref $k=${sha(v.toString())}")
        fun files(d: File, at: String) { d.listFiles()?.sortedBy { it.name }?.forEach { f -> if (f.isDirectory) files(f, "$at${f.name}/") else say("file $at${f.name}=${f.length()}") } }
        files(app.filesDir, "")
    }
}

package com.oneuibook.siren.next.ci

import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.SpotifyApi
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLDecoder

/**
 * A made-up Spotify for the emulator checks ([Ci]): the Web API's answers the app needs, and the Connect side of the
 * in-app player (a play, pause, skip or transfer sent to the API reaches the stand-in SDK page, as Spotify's servers
 * reach the real one). The same songs as the old app's emulator run (Song 01–06, Prism Band, "Glass Rain Over The Quiet
 * City", 200 s each, sample kana lyrics with a Korean translation and pronunciation every 5 s).
 */
object CiSpotify {
    const val ALBUM_URI = "spotify:album:al1"
    const val PLAYLIST_URI = "spotify:playlist:p1"
    const val DEVICE = "ci-device"
    private const val IMG = "https://ci.siren.invalid/"
    const val DURATION = 200_000L

    /** Runs a script in the in-app player's page (set by SpotifyWebDevice). */
    @Volatile var page: (String) -> Unit = {}
    /** The cover every song has (the emulator's script puts it in the app's files as ci_cover.png). */
    @Volatile var files: File? = null

    fun trackUri(i: Int) = "spotify:track:t${i + 1}"
    fun uris() = (0 until 6).map { trackUri(it) }

    private fun img(name: String) = JSONArray().put(JSONObject().put("url", IMG + name).put("width", 640).put("height", 640))
    private fun artist() = JSONObject().put("type", "artist").put("id", "a1").put("uri", "spotify:artist:a1").put("name", "Prism Band").put("images", img("artist")).put("genres", JSONArray())
    private fun album(full: Boolean = false): JSONObject = JSONObject().put("type", "album").put("id", "al1").put("uri", ALBUM_URI)
        .put("name", "Glass Rain Over The Quiet City").put("album_type", "album").put("release_date", "2026-03-01").put("total_tracks", 6)
        .put("images", img("cover")).put("artists", JSONArray().put(artist()))
        .also { if (full) it.put("tracks", JSONObject().put("items", JSONArray((0 until 6).map { i -> track(i) })).put("total", 6)) }
    fun track(i: Int): JSONObject = JSONObject().put("type", "track").put("id", "t${i + 1}").put("uri", trackUri(i)).put("name", "Song 0${i + 1}")
        .put("duration_ms", DURATION).put("track_number", i + 1).put("artists", JSONArray().put(artist()))
        .put("album", JSONObject().put("type", "album").put("id", "al1").put("uri", ALBUM_URI).put("name", "Glass Rain Over The Quiet City")
            .put("images", img("cover")).put("artists", JSONArray().put(artist())).put("release_date", "2026-03-01"))
    private fun playlist() = JSONObject().put("type", "playlist").put("id", "p1").put("uri", PLAYLIST_URI).put("name", "CI 믹스").put("images", img("cover"))
        .put("owner", JSONObject().put("display_name", "CI").put("id", "me")).put("items", JSONObject().put("total", 6))
        .put("tracks", JSONObject().put("total", 6)).put("description", "")
    private fun page(l: List<JSONObject>) = JSONObject().put("items", JSONArray(l)).put("total", l.size).toString()
    private fun wrapped(key: String, l: List<JSONObject>) = JSONObject().put("items", JSONArray(l.map { JSONObject().put(key, it).put("added_at", "2026-12-01T00:00:00Z") })).put("total", l.size).toString()

    // ---- the session Spotify would hold ----
    private var list: List<Int> = emptyList()
    private var index = 0
    private var context: String? = null
    private var shuffle = false
    private var repeat = "off"
    private var active = false
    /** What the page last said (so /me/player answers as Spotify would). */
    @Volatile private var paused = true
    @Volatile private var position = 0L
    @Volatile private var at = 0L

    /** The stand-in SDK's state, as the bridge heard it. */
    fun heard(pausedNow: Boolean, pos: Long, trackId: String) {
        paused = pausedNow; position = pos; at = android.os.SystemClock.elapsedRealtime()
        val i = trackId.removePrefix("t").toIntOrNull()?.minus(1) ?: return
        val k = list.indexOf(i)
        if (k >= 0) index = k
    }

    private fun load(play: Boolean, pos: Long = 0) {
        active = true
        val o = JSONObject().put("tracks", JSONArray(list.map { sdkTrack(it) })).put("index", index).put("position", pos).put("play", play)
            .put("context", context ?: "").put("shuffle", shuffle).put("repeat", when (repeat) { "context" -> 1; "track" -> 2; else -> 0 })
        page("window.ciLoad && window.ciLoad($o)")
    }

    private fun sdkTrack(i: Int) = JSONObject().put("id", "t${i + 1}").put("uri", trackUri(i)).put("name", "Song 0${i + 1}").put("duration_ms", DURATION)
        .put("artists", JSONArray().put(JSONObject().put("name", "Prism Band").put("uri", "spotify:artist:a1")))
        .put("album", JSONObject().put("name", "Glass Rain Over The Quiet City").put("uri", ALBUM_URI).put("images", img("cover")))

    private fun ok(json: String = "") = HttpResponse(if (json.isEmpty()) 204 else 200, json)

    val http = Http { method, url, _, body ->
        if (url.startsWith("https://accounts.spotify.com/")) return@Http HttpResponse(200,
            """{"access_token":"ci","refresh_token":"ci","expires_in":3600,"scope":"streaming user-library-read user-read-playback-state user-modify-playback-state"}""")
        val full = url.removePrefix(SpotifyApi.API)
        val path = full.substringBefore('?')
        val q = full.substringAfter('?', "").split('&').filter { '=' in it }.associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
        synchronized(this) { answer(method, path, q, body) }
    }

    private fun answer(method: String, path: String, q: Map<String, String>, body: String?): HttpResponse {
        val all = (0 until 6).map { track(it) }
        return when {
            path == "/me" -> ok("""{"id":"me","display_name":"CI","product":"premium","images":[]}""")
            path == "/me/player" && method == "GET" -> if (!active || list.isEmpty()) ok() else ok(JSONObject()
                .put("is_playing", !paused).put("progress_ms", if (paused) position else position + (android.os.SystemClock.elapsedRealtime() - at))
                .put("item", track(list[index])).put("shuffle_state", shuffle).put("repeat_state", repeat)
                .put("context", context?.let { JSONObject().put("uri", it) } ?: JSONObject.NULL)
                .put("device", JSONObject().put("id", DEVICE).put("name", "Siren Next (CI)").put("type", "Computer").put("is_active", true)).toString())
            path == "/me/player" && method == "PUT" -> {
                // a transfer: Spotify hands over what was last played (here the album's first song, paused, part way in)
                val play = runCatching { JSONObject(body.orEmpty()).optBoolean("play") }.getOrDefault(false)
                if (list.isEmpty()) { list = (0 until 6).toList(); index = 0; context = ALBUM_URI; load(play, 147_000) } else load(play, position)
                ok()
            }
            path == "/me/player/play" -> {
                val b = runCatching { JSONObject(body.orEmpty()) }.getOrNull()
                val ctx = b?.optString("context_uri").orEmpty()
                val us = b?.optJSONArray("uris")
                when {
                    ctx.isNotEmpty() -> {
                        context = ctx; list = (0 until 6).toList()
                        val off = b?.optJSONObject("offset")
                        index = off?.optString("uri").orEmpty().removePrefix("spotify:track:t").toIntOrNull()?.minus(1) ?: off?.optInt("position", 0) ?: 0
                        load(true)
                    }
                    us != null && us.length() > 0 -> {
                        context = null
                        list = (0 until us.length()).mapNotNull { us.optString(it).removePrefix("spotify:track:t").toIntOrNull()?.minus(1) }
                        index = (b.optJSONObject("offset")?.optInt("position", 0) ?: 0).coerceIn(0, list.size - 1)
                        load(true)
                    }
                    list.isEmpty() -> return HttpResponse(404, """{"error":{"status":404,"message":"No active device","reason":"NO_ACTIVE_DEVICE"}}""")
                    else -> page("window.sirenPlayer && window.sirenPlayer.resume()")
                }
                ok()
            }
            path == "/me/player/pause" -> { page("window.sirenPlayer && window.sirenPlayer.pause()"); ok() }
            path == "/me/player/next" -> { page("window.sirenPlayer && window.sirenPlayer.nextTrack()"); ok() }
            path == "/me/player/previous" -> { page("window.sirenPlayer && window.sirenPlayer.previousTrack()"); ok() }
            path == "/me/player/seek" -> { page("window.sirenPlayer && window.sirenPlayer.seek(${q["position_ms"]?.toLongOrNull() ?: 0})"); ok() }
            path == "/me/player/shuffle" -> { shuffle = q["state"] == "true"; page("window.ciSet && window.ciSet({shuffle:$shuffle})"); ok() }
            path == "/me/player/repeat" -> { repeat = q["state"] ?: "off"; page("window.ciSet && window.ciSet({repeat:${when (repeat) { "context" -> 1; "track" -> 2; else -> 0 }}})"); ok() }
            path == "/me/player/devices" -> ok("""{"devices":[{"id":"$DEVICE","name":"Siren Next (CI)","type":"Computer","is_active":$active,"is_restricted":false},{"id":"tv","name":"거실 TV","type":"TV","is_active":false,"is_restricted":false}]}""")
            path == "/me/player/queue" -> if (list.isEmpty()) ok("""{"currently_playing":null,"queue":[]}""") else ok(JSONObject()
                .put("currently_playing", track(list[index])).put("queue", JSONArray((index + 1 until list.size).map { track(list[it]) })).toString())
            path == "/me/player/recently-played" -> ok(JSONObject().put("items", JSONArray(all.mapIndexed { i, t ->
                JSONObject().put("track", t).put("played_at", "2026-12-05T0$i:00:00Z").put("context", JSONObject().put("type", if (i % 2 == 0) "playlist" else "album").put("uri", if (i % 2 == 0) PLAYLIST_URI else ALBUM_URI))
            })).toString())
            path.startsWith("/me/top/tracks") -> ok(page(all))
            path.startsWith("/me/top/artists") -> ok(page(listOf(artist())))
            path == "/me/following" -> ok(JSONObject().put("artists", JSONObject(page(listOf(artist())))).toString())
            path == "/me/playlists" -> ok(page(listOf(playlist())))
            path == "/me/albums" -> ok(wrapped("album", listOf(album())))
            path == "/me/tracks" -> ok(wrapped("track", all))
            path.endsWith("/contains") -> ok(JSONArray(q.values.firstOrNull().orEmpty().split(',').map { false }).toString())
            path == "/playlists/p1" -> ok(playlist().toString())
            path == "/playlists/p1/items" || path == "/playlists/p1/tracks" -> ok(wrapped("track", all).let { JSONObject(it).also { o ->
                val a = o.getJSONArray("items"); for (i in 0 until a.length()) a.getJSONObject(i).put("item", a.getJSONObject(i).getJSONObject("track")) }.toString() })
            path == "/albums/al1" -> ok(album(true).toString())
            path == "/albums/al1/tracks" -> ok(page(all))
            path == "/artists/a1" -> ok(artist().toString())
            path == "/artists/a1/top-tracks" -> ok(JSONObject().put("tracks", JSONArray(all)).toString())
            path == "/artists/a1/albums" -> ok(page(listOf(album())))
            path.startsWith("/tracks/t") -> ok(track((path.removePrefix("/tracks/t").toIntOrNull() ?: 1) - 1).toString())
            method != "GET" -> ok()
            else -> HttpResponse(404, """{"error":{"status":404,"message":"ci: no answer for $path"}}""")
        }
    }

    /** Every picture is the cover the script put in the app's files. */
    fun image(url: String): ByteArray? = if (!url.startsWith(IMG)) null else runCatching { File(files, "ci_cover.png").readBytes() }.getOrNull()

    private val LINES = arrayOf(
        arrayOf("ひかりのなかで", "빛 속에서", "히카리노 나카데"),
        arrayOf("ゆっくりあるこう", "천천히 걷자", "윳쿠리 아루코-"),
        arrayOf("あめがやんだら", "비가 그치면", "아메가 얀다라"),
        arrayOf("そらをみあげて", "하늘을 올려다보며", "소라오 미아게테"),
        arrayOf("きみのなまえを", "너의 이름을", "키미노 나마에오"),
        arrayOf("そっとよぶよ", "살며시 부를게", "솟토 요부요"),
    )

    /** The old emulator run's sample lyrics: a line every 5 s from 2 s. */
    fun lyrics(): Lyrics {
        val out = ArrayList<Line>()
        var ms = 2000L
        var k = 0
        while (ms < DURATION - 4000) {
            val l = LINES[k % LINES.size]
            out += Line(ms, ms + 5000, l[0], trans = l[1], pron = l[2])
            ms += 5000; k++
        }
        return Lyrics(out, synced = true, source = "CI", srcDurationMs = DURATION)
    }
}

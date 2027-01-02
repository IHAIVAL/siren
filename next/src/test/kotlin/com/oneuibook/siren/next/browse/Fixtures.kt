package com.oneuibook.siren.next.browse

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.SpotifyApi
import com.oneuibook.siren.next.spotify.SpotifyAuth
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import kotlinx.coroutines.cancel
import org.json.JSONArray
import org.json.JSONObject
import org.robolectric.RuntimeEnvironment
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.Executor

/**
 * A signed-in Spotify answering API paths from [answers] (path without the host → JSON), counting what was sent.
 * [likedIo]: where the liked list is read; null: at once on the calling thread, its first minute's wait too.
 */
class Fixtures(name: String = "browse_test", private val likedIo: java.util.concurrent.Executor? = null) {
    init { com.oneuibook.siren.next.ui.Frames.firstPicture() }
    val ctx: Context = RuntimeEnvironment.getApplication()
    val prefs = ctx.getSharedPreferences(name, Context.MODE_PRIVATE).also { it.edit().clear().commit() }
    var clock = 1_000_000_000L
    val answers = HashMap<String, () -> HttpResponse>()
    /** (pages ask from several threads, and a test may look while they do) */
    val sent: MutableList<String> = java.util.concurrent.CopyOnWriteArrayList()
    /** Spotify's answer to a sign-in and to a token asked for again. */
    @Volatile var token = { HttpResponse(200, """{"access_token":"AT","refresh_token":"RT","expires_in":3600,"scope":"streaming user-library-read"}""") }
    /** A Spotify that keeps what it is told, asked before [answers] with the method, the path and the body; null: not its path. */
    @Volatile var server: ((String, String, String?) -> HttpResponse?)? = null
    private val http = Http { method, url, _, body ->
        if (url.startsWith("https://accounts.spotify.com/")) return@Http token()
        val path = url.removePrefix(SpotifyApi.API)
        sent += "$method $path"
        server?.invoke(method, path, body)?.let { return@Http it }
        // (API diet A2: lists go out as one canonical address; a fixture written for any of its sizes answers it)
        (answers[path] ?: answers["$method $path"] ?: answers.entries.firstOrNull { SpotifyBrowse.canonical(it.key) == path }?.value)
            ?.invoke() ?: HttpResponse(404, """{"error":{"status":404,"message":"no fixture"}}""")
    }
    val auth = SpotifyAuth(prefs, http) { clock }.also { it.switchClient("client123"); signIn(it) }
    val api = SpotifyApi(auth, prefs, http, { clock }, { clock += it })
    val dir = File(ctx.cacheDir, "$name-cache").apply { deleteRecursively() }
    val spotify = SpotifyBrowse(api, dir) { clock }
    val now = Executor { it.run() }
    /** Where the changes that Spotify was not told yet are kept. */
    val edits = File(ctx.filesDir, "$name-edits.json").apply { delete() }
    var model = model()
        private set
    private fun model() = BrowseModel(spotify, prefs, { true }, now, likedIo = likedIo, editsFile = edits)

    /** The app is closed at once, by Android or the user, and started again. */
    fun restart() { model.ui.cancel(); model = model() }

    /** [list] is on this Spotify, whose signed-in user is "me". */
    internal fun keeps(list: SpotifyListFake) {
        ok("/me", """{"id":"me","display_name":"맨하탄","product":"premium"}""")
        spotify.get("/me")
        server = { m, p, b -> list.answer(m, p, b) }
    }

    fun signIn(a: SpotifyAuth = auth) {
        val u = Uri.parse(a.authorizeUrl())
        a.handleRedirect(Uri.parse("sirenmusic://callback?code=C&state=" + u.getQueryParameter("state")))
    }

    fun ok(path: String, json: String) { answers[path] = { HttpResponse(200, json) } }

    companion object {
        private val colors = intArrayOf(0xFFE04050.toInt(), 0xFF3050C0.toInt(), 0xFF8040A0.toInt(), 0xFFE0A030.toInt(), 0xFF20A080.toInt(), 0xFF4A4A60.toInt())

        /** Pictures for [Images]: a two-tone square per URL. */
        fun fakeImage(url: String): ByteArray {
            val b = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            val k = (url.hashCode() and 0x7fffffff)
            c.drawColor(colors[k % colors.size])
            c.drawCircle(40f, 26f, 18f, Paint().apply { color = colors[(k / 7) % colors.size] })
            return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        }

        /** The artists of a song or an album made by several. */
        fun by(vararg names: String) = JSONArray(names.map { JSONObject().put("name", it).put("id", "ar_$it").put("uri", "spotify:artist:ar_$it") })
        fun img(id: String) = JSONArray().put(JSONObject().put("url", "https://i.scdn.co/image/$id").put("width", 300).put("height", 300))
        fun track(id: String, name: String, artist: String, album: String = "al_$id") = JSONObject().put("type", "track").put("id", id)
            .put("uri", "spotify:track:$id").put("name", name).put("duration_ms", 201_000)
            .put("artists", JSONArray().put(JSONObject().put("name", artist).put("id", "ar_$artist").put("uri", "spotify:artist:ar_$artist")))
            .put("album", JSONObject().put("type", "album").put("id", album).put("uri", "spotify:album:$album").put("name", "Album $name").put("images", img(album))
                .put("artists", JSONArray().put(JSONObject().put("name", artist))).put("release_date", "2024-03-01"))
        fun album(id: String, name: String, artist: String, type: String = "album", date: String = "2023-05-01") = JSONObject().put("type", "album").put("id", id)
            .put("uri", "spotify:album:$id").put("name", name).put("album_type", type).put("release_date", date).put("total_tracks", 12)
            .put("images", img(id)).put("artists", JSONArray().put(JSONObject().put("name", artist)))
        fun artist(id: String, name: String, genres: List<String> = emptyList()) = JSONObject().put("type", "artist").put("id", id).put("uri", "spotify:artist:$id")
            .put("name", name).put("images", img(id)).put("genres", JSONArray(genres))
        fun playlist(id: String, name: String, owner: String = "Me") = JSONObject().put("type", "playlist").put("id", id).put("uri", "spotify:playlist:$id")
            .put("name", name).put("images", img(id)).put("owner", JSONObject().put("display_name", owner).put("id", "me"))
            .put("items", JSONObject().put("total", 24)).put("description", "")
        fun page(vararg o: JSONObject) = JSONObject().put("items", JSONArray(o.toList())).toString()
        fun saved(vararg o: JSONObject, key: String = "track") = JSONObject().put("items", JSONArray(o.map { JSONObject().put(key, it) })).toString()
    }

    /** Every path the pages read, with believable answers (Korean and Japanese names as the user's library has). */
    fun library() {
        val tracks = listOf(track("t1", "Supernova Love", "IVE"), track("t2", "밤양갱", "비비"), track("t3", "アイドル", "YOASOBI"),
            track("t4", "Shooting Star", "XG"), track("t5", "Hype Boy", "NewJeans"), track("t6", "Magnetic", "ILLIT"))
        ok("/me", """{"id":"me","display_name":"맨하탄","product":"premium","images":[{"url":"https://i.scdn.co/image/me","width":160}]}""")
        val recent = JSONObject().put("items", JSONArray(tracks.mapIndexed { i, t ->
            JSONObject().put("track", t).put("context", if (i == 0) JSONObject().put("type", "playlist").put("uri", "spotify:playlist:p1")
                else if (i == 1) JSONObject().put("type", "collection").put("uri", "spotify:user:me:collection") else JSONObject.NULL)
        })).toString()
        ok("/me/player/recently-played?limit=50", recent)
        for (r in listOf("short_term", "medium_term", "long_term")) for (n in listOf(20, 50)) ok("/me/top/tracks?limit=$n&time_range=$r", page(*tracks.toTypedArray()))
        val artists = listOf(artist("a1", "IVE", listOf("k-pop")), artist("a2", "YOASOBI", listOf("j-pop")), artist("a3", "NewJeans"))
        for (n in listOf(15, 20, 50)) ok("/me/top/artists?limit=$n&time_range=medium_term", page(*artists.toTypedArray()))
        ok("/me/following?type=artist&limit=50", JSONObject().put("artists", JSONObject(page(*artists.toTypedArray()))).toString())
        ok("/me/playlists?limit=50", page(playlist("p1", "드라이브"), playlist("p2", "Workout"), playlist("p3", "Chill")))
        ok("/me/albums?limit=50", saved(album("b1", "I've IVE", "IVE"), album("b2", "THE BOOK", "YOASOBI"), key = "album"))
        ok("/me/tracks?limit=50", saved(*tracks.toTypedArray()))
        ok("/me/tracks?limit=20", saved(*tracks.toTypedArray()))
        ok("/playlists/p1?fields=id,uri,type,name,images,owner(display_name),description", playlist("p1", "드라이브").toString())
        for (a in artists) for (q in listOf("limit=3", "limit=5", "limit=10", "limit=20"))
            ok("/artists/${a.optString("id")}/albums?include_groups=album,single&$q", page(album("r_${a.optString("id")}", "${a.optString("name")} Release", a.optString("name"))))
        ok("/albums/al_t1", album("al_t1", "Album Supernova Love", "IVE").put("tracks", JSONObject(page(*tracks.take(4).toTypedArray()))).toString())
        ok("/artists/a1", artists[0].toString())
        ok("/tracks/t1", JSONObject(tracks[0].toString()).put("artists", JSONArray().put(JSONObject().put("name", "IVE").put("id", "a1").put("uri", "spotify:artist:a1"))).toString())
        ok("/artists/a1/top-tracks?market=from_token", JSONObject().put("tracks", JSONArray(tracks)).toString())
        for (g in listOf("album", "single", "compilation"))
            ok("/artists/a1/albums?include_groups=$g&limit=10", page(album("x$g", "IVE $g", "IVE", g, "2022-0${g.length % 9}-01"), album("y$g", "IVE $g 2", "IVE", g, "2025-01-01")))
        answers["/me/library/contains?uris=" + SpotifyBrowse.enc(tracks.joinToString(",") { "spotify:track:" + it.optString("id") })] =
            { HttpResponse(200, "[true,false,true,false,false,true]") }
    }
}

package com.oneuibook.prism

import android.animation.LayoutTransition
import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.MediaStore
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * U1 5: the song info panel, the second content of the phone player's sheet (the queue is the other, U1 4.6). Cards in a
 * fixed order, each shown once its data is there and left out when there is none or it could not be loaded:
 * the artist (picture, name, genres, follow), the other artists of the song, the album, more albums of the artist, the
 * next shows, and (device music only, with the album's other songs) the file. Spotify data comes from the official Web
 * API one request at a time through [Spotify.callCached] (its cache, allow-list and rate limits apply); nothing is asked
 * while the app is rate limited. The look follows the queue sheet: white on the sheet's glass, in soft cards.
 * Loaded only when the sheet shows it ([bind]); NowPlaying only switches the sheet's content and passes song changes.
 */
internal class SongInfoPanel(private val main: MainActivity, private val leave: Runnable) : ScrollView(main) {
    private val list = LinearLayout(main)
    /** One slot per card, in order; a card fills its slot when its data arrives (so the order never depends on timing). */
    private val slots = Array(CARDS) { LinearLayout(main) }
    private val failRow = LinearLayout(main)

    /** The song shown (its id; null: none yet). */
    @JvmField var boundId: String? = null
    /** Each bind starts a new generation: answers for an older one are dropped. */
    private var gen = 0
    private var waiting = 0

    init {
        isVerticalScrollBarEnabled = false
        isVerticalFadingEdgeEnabled = true
        setFadingEdgeLength(Ui.dp(24f))
        overScrollMode = OVER_SCROLL_NEVER
        list.orientation = LinearLayout.VERTICAL
        // (cards come in as they arrive and the height changes smoothly)
        list.layoutTransition = LayoutTransition().apply { enableTransitionType(LayoutTransition.CHANGING) }
        addView(list, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        for (s in slots) {
            s.orientation = LinearLayout.VERTICAL
            s.visibility = GONE
            list.addView(s, Widgets.MW)
        }
        failRow.orientation = LinearLayout.HORIZONTAL
        failRow.gravity = Gravity.CENTER_VERTICAL
        failRow.setPadding(Ui.dp(24f), Ui.dp(12f), Ui.dp(16f), Ui.dp(12f))
        val msg = Ui.text(main, main.getString(R.string.np_info_failed), 15f, Ui.regular, 0xCCFFFFFF.toInt())
        failRow.addView(msg, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val retry = pill(main.getString(R.string.retry))
        retry.setOnClickListener { bind(Player.track, true) }
        failRow.addView(retry)
        failRow.visibility = GONE
        list.addView(failRow, Widgets.MW)
    }

    /** Room under the last card (the gesture bar). */
    fun setBottomInset(px: Int) {
        if (list.paddingBottom != px) list.setPadding(0, Ui.dp(4f), 0, px)
    }

    /** Shows the cards for [t]: loads them unless they are this song's already ([force]: again, after a failure). */
    fun bind(t: Player.Track?, force: Boolean = false) {
        if (t == null) { clear(); return }
        if (!force && t.id == boundId) return
        clear()
        boundId = t.id
        val g = gen
        if (Player.local()) bindLocal(t, g) else bindSpotify(t, g)
        if (waiting == 0) finish(g)
    }

    /** Empties the panel (another song is coming, or none). */
    fun clear() {
        gen++
        waiting = 0
        boundId = null
        for (s in slots) { s.removeAllViews(); s.visibility = GONE }
        failRow.visibility = GONE
        scrollTo(0, 0)
    }

    /** How many cards are shown now (tests, TalkBack summaries). */
    fun shownCards(): Int = slots.count { it.visibility == VISIBLE }

    /** The card in slot [i] when it is shown (tests). */
    fun cardAt(i: Int): View? = slots[i].takeIf { it.visibility == VISIBLE }?.getChildAt(0)

    fun failed(): Boolean = failRow.visibility == VISIBLE

    // ---------------------------------------------------------------- Spotify songs
    private fun bindSpotify(t: Player.Track, g: Int) {
        // (rate limited: nothing is asked, the cards stay out)
        if (Spotify.isRateLimited()) return
        val artistId = idOf(t.artistUri, "artist")
        val albumId = idOf(t.albumUri, "album")
        if (artistId != null) {
            fetch("/artists/$artistId", g) { o -> fillArtist(o) }
            fetch("/artists/$artistId/albums?include_groups=album,single&limit=10", g) { o -> fillMoreAlbums(o, t) }
        }
        if (!t.id.isNullOrEmpty() && !t.id.startsWith("local")) fetch("/tracks/${t.id}", g) { o -> fillFeatured(o) }
        if (albumId != null) fetch("/albums/$albumId", g) { o -> fillAlbum(o) }
        val name = t.artist?.split(", ")?.firstOrNull()?.trim().orEmpty()
        if (name.isNotEmpty()) {
            waiting++
            Spotify.fetchArtistEvents(name) { a ->
                if (g != gen) return@fetchArtistEvents
                waiting--
                fillEvents(a)
                if (waiting == 0) finish(g)
            }
        }
    }

    /** One GET on the background pool; [fill] gets the answer on the main thread (null: failed). */
    private fun fetch(path: String, g: Int, fill: (JSONObject?) -> Unit) {
        waiting++
        Spotify.IO.execute {
            val o = try { Spotify.callCached(path) } catch (e: Exception) { null }
            Spotify.MAIN.post {
                if (g != gen) return@post
                waiting--
                try { fill(o) } catch (e: Exception) { /* a card that cannot be built stays out */ }
                if (waiting == 0) finish(g)
            }
        }
    }

    /** Everything answered: with no card at all, the message and a retry. */
    private fun finish(g: Int) {
        if (g != gen) return
        failRow.visibility = if (shownCards() == 0) VISIBLE else GONE
    }

    private fun fillArtist(o: JSONObject?) {
        if (o == null || o.optString("name").isEmpty()) return
        val c = card(R.string.np_info_artist)
        val row = row()
        val pic = Img.ArtView(main, 28f)
        pic.circle = true
        pic.placeholderIcon = Icons.ARTIST
        pic.setUrl(Spotify.image(o, 300))
        row.addView(pic, LinearLayout.LayoutParams(Ui.dp(56f), Ui.dp(56f)))
        val col = column()
        col.addView(line(o.optString("name"), 18f, true))
        val genres = o.optJSONArray("genres")
        if (genres != null && genres.length() > 0) {
            val g = (0 until minOf(3, genres.length())).joinToString(" · ") { genres.optString(it) }
            col.addView(line(g, 13f, false))
        }
        row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(followButton(o.optString("id")))
        val uri = o.optString("uri", "spotify:artist:" + o.optString("id"))
        row.setOnClickListener { go(uri, o.optString("name")) }
        c.addView(row, Widgets.MW)
        show(SLOT_ARTIST, c)
    }

    private fun fillFeatured(o: JSONObject?) {
        val a = o?.optJSONArray("artists") ?: return
        if (a.length() < 2) return
        val c = card(R.string.np_info_featured)
        for (i in 1 until a.length()) {
            val ar = a.optJSONObject(i) ?: continue
            val row = row()
            row.addView(line(ar.optString("name"), 16f, true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(followButton(ar.optString("id")))
            val uri = ar.optString("uri", "spotify:artist:" + ar.optString("id"))
            row.setOnClickListener { go(uri, ar.optString("name")) }
            c.addView(row, Widgets.MW)
        }
        if (c.childCount > 1) show(SLOT_FEATURED, c)
    }

    private fun fillAlbum(o: JSONObject?) {
        if (o == null || o.optString("name").isEmpty()) return
        val c = card(R.string.np_info_album)
        val row = row()
        val pic = Img.ArtView(main, 8f)
        pic.setUrl(Spotify.image(o, 300))
        row.addView(pic, LinearLayout.LayoutParams(Ui.dp(64f), Ui.dp(64f)))
        val col = column()
        col.addView(line(o.optString("name"), 17f, true))
        val meta = ArrayList<String>()
        when (o.optString("album_type")) {
            "single" -> meta.add(main.getString(R.string.np_type_single))
            "compilation" -> meta.add(main.getString(R.string.np_type_compilation))
            "album" -> meta.add(main.getString(R.string.np_type_album))
        }
        val year = o.optString("release_date").take(4)
        if (year.length == 4) meta.add(year)
        val n = o.optInt("total_tracks", 0)
        if (n > 0) meta.add(main.getString(R.string.n_tracks, n))
        if (meta.isNotEmpty()) col.addView(line(meta.joinToString(" · "), 13f, false))
        row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val uri = o.optString("uri", "spotify:album:" + o.optString("id"))
        row.setOnClickListener { go(uri, o.optString("name")) }
        c.addView(row, Widgets.MW)
        show(SLOT_ALBUM, c)
    }

    private fun fillMoreAlbums(o: JSONObject?, t: Player.Track) {
        val items = o?.optJSONArray("items") ?: return
        val strip = LinearLayout(main)
        strip.orientation = LinearLayout.HORIZONTAL
        var n = 0
        for (i in 0 until items.length()) {
            val al = items.optJSONObject(i) ?: continue
            val uri = al.optString("uri")
            if (uri.isEmpty() || uri == t.albumUri) continue
            val cell = LinearLayout(main)
            cell.orientation = LinearLayout.VERTICAL
            val pic = Img.ArtView(main, 8f)
            pic.setUrl(Spotify.image(al, 300))
            cell.addView(pic, LinearLayout.LayoutParams(Ui.dp(96f), Ui.dp(96f)))
            val name = line(al.optString("name"), 13f, false)
            name.maxLines = 2
            name.isSingleLine = false
            cell.addView(name, LinearLayout.LayoutParams(Ui.dp(96f), ViewGroup.LayoutParams.WRAP_CONTENT))
            cell.setOnClickListener { go(uri, al.optString("name")) }
            Ui.press(cell, 0.95f)
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            if (n > 0) lp.leftMargin = Ui.dp(12f)
            strip.addView(cell, lp)
            if (++n >= 10) break
        }
        if (n == 0) return
        val name = t.artist?.split(", ")?.firstOrNull().orEmpty()
        val c = card(0, main.getString(R.string.np_info_more_albums, name))
        val sc = HorizontalScrollView(main)
        sc.isHorizontalScrollBarEnabled = false
        sc.overScrollMode = OVER_SCROLL_NEVER
        sc.addView(strip)
        c.addView(sc, Widgets.MW)
        show(SLOT_MORE, c)
    }

    private fun fillEvents(a: JSONArray?) {
        if (a == null || a.length() == 0) return
        val c = card(R.string.np_info_events)
        val df = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM, Locale.getDefault())
        val iso = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)
        var n = 0
        for (i in 0 until a.length()) {
            val e = a.optJSONObject(i) ?: continue
            val v = e.optJSONObject("venue") ?: JSONObject()
            val raw = e.optString("datetime").take(10)
            val date = try { df.format(iso.parse(raw)!!) } catch (x: Exception) { raw }
            val place = listOf(v.optString("city"), v.optString("country")).filter { it.isNotEmpty() }.joinToString(", ")
            val row = column()
            row.setPadding(0, Ui.dp(6f), 0, Ui.dp(6f))
            row.addView(line(date, 15f, true))
            val where = listOf(place, v.optString("name")).filter { it.isNotEmpty() }.joinToString(" · ")
            if (where.isNotEmpty()) row.addView(line(where, 13f, false))
            c.addView(row, Widgets.MW)
            if (++n >= 3) break
        }
        if (n > 0) show(SLOT_EVENTS, c)
    }

    // ---------------------------------------------------------------- device songs
    private fun bindLocal(t: Player.Track, g: Int) {
        // the album's other songs, from the device library (in disc and track order)
        val same = LocalMusic.songs.filter { it.albumId == t.albumId && t.albumId >= 0 && it.id != t.id }
            .sortedWith(compareBy({ it.disc }, { it.trackNo }))
        if (same.isNotEmpty()) {
            val c = card(R.string.np_info_same_album)
            val all = LocalMusic.songs.filter { it.albumId == t.albumId }.sortedWith(compareBy({ it.disc }, { it.trackNo }))
            for (s in same.take(12)) {
                val row = row()
                row.setPadding(0, Ui.dp(6f), 0, Ui.dp(6f))
                row.addView(line(s.name ?: "", 15f, false), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                row.setOnClickListener { LocalMusic.play(ArrayList(all), all.indexOf(s), t.albumUri, t.album) }
                c.addView(row, Widgets.MW)
            }
            show(SLOT_SAME_ALBUM, c)
        }
        waiting++
        Spotify.IO.execute {
            val lines = try { probe(main, t) } catch (e: Exception) { emptyList() }
            Spotify.MAIN.post {
                if (g != gen) return@post
                waiting--
                if (lines.isNotEmpty()) {
                    val c = card(R.string.np_info_file)
                    for ((label, value) in lines) {
                        val row = row()
                        row.setPadding(0, Ui.dp(4f), 0, Ui.dp(4f))
                        row.addView(line(main.getString(label), 14f, false), LinearLayout.LayoutParams(Ui.dp(112f), ViewGroup.LayoutParams.WRAP_CONTENT))
                        val v = line(value, 14f, true)
                        v.isSingleLine = false
                        row.addView(v, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                        c.addView(row, Widgets.MW)
                    }
                    show(SLOT_FILE, c)
                }
                if (waiting == 0) finish(g)
            }
        }
    }

    // ---------------------------------------------------------------- pieces
    private fun show(slot: Int, card: View) {
        slots[slot].removeAllViews()
        slots[slot].addView(card)
        slots[slot].visibility = VISIBLE
        failRow.visibility = GONE
    }

    private fun card(title: Int, text: String? = null): LinearLayout {
        val c = LinearLayout(main)
        c.orientation = LinearLayout.VERTICAL
        c.background = Ui.round(0x1AFFFFFF, 20f)
        c.setPadding(Ui.dp(16f), Ui.dp(12f), Ui.dp(16f), Ui.dp(14f))
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.setMargins(Ui.dp(16f), 0, Ui.dp(16f), Ui.dp(12f))
        c.layoutParams = lp
        val h = Ui.text(main, text ?: main.getString(title), 13f, Ui.semibold, 0x99FFFFFF.toInt())
        h.setPadding(0, 0, 0, Ui.dp(8f))
        c.addView(h, Widgets.MW)
        return c
    }

    private fun row(): LinearLayout {
        val r = LinearLayout(main)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        return r
    }

    private fun column(): LinearLayout {
        val c = LinearLayout(main)
        c.orientation = LinearLayout.VERTICAL
        c.setPadding(Ui.dp(14f), 0, Ui.dp(8f), 0)
        return c
    }

    private fun line(s: String, sp: Float, strong: Boolean): TextView {
        val t = Ui.text(main, s, sp, if (strong) Ui.semibold else Ui.regular, if (strong) 0xFFFFFFFF.toInt() else 0xB3FFFFFF.toInt())
        t.isSingleLine = true
        t.ellipsize = TextUtils.TruncateAt.END
        return t
    }

    private fun pill(s: String): TextView {
        val b = Ui.text(main, s, 14f, Ui.semibold, 0xFFFFFFFF.toInt())
        b.background = Ui.round(0x29FFFFFF, 100f)
        b.setPadding(Ui.dp(14f), Ui.dp(7f), Ui.dp(14f), Ui.dp(7f))
        b.gravity = Gravity.CENTER
        Ui.press(b, 0.92f)
        return b
    }

    /** Follow / Following for an artist: the state from the library, a tap changes it (and goes back on failure). */
    private fun followButton(id: String): TextView {
        val b = pill(main.getString(R.string.follow))
        var on = false
        fun look(f: Boolean) {
            on = f
            b.text = main.getString(if (f) R.string.following else R.string.follow)
            b.background = Ui.round(if (f) 0xE6FFFFFF.toInt() else 0x29FFFFFF, 100f)
            b.setTextColor(if (f) 0xFF1C1C1E.toInt() else 0xFFFFFFFF.toInt())
        }
        if (id.isEmpty()) { b.visibility = GONE; return b }
        Spotify.isFollowingArtist(id) { f -> look(f) }
        b.setOnClickListener {
            val want = !on
            look(want)
            Spotify.setFollowArtist(id, want, object : Spotify.Cb {
                override fun ok(o: JSONObject) {}
                override fun err(code: Int, message: String) { look(!want) }
            })
        }
        return b
    }

    /** As the "…" menu's "Go to album / artist": the player closes and the page opens. */
    private fun go(uri: String, name: String) {
        leave.run()
        main.openUri(uri, name)
    }

    companion object {
        const val CARDS = 7
        const val SLOT_ARTIST = 0
        const val SLOT_FEATURED = 1
        const val SLOT_ALBUM = 2
        const val SLOT_MORE = 3
        const val SLOT_EVENTS = 4
        const val SLOT_SAME_ALBUM = 5
        const val SLOT_FILE = 6

        /** "spotify:artist:ID" → ID (null for other kinds or none). */
        @JvmStatic
        fun idOf(uri: String?, kind: String): String? {
            val p = "spotify:$kind:"
            return if (uri != null && uri.startsWith(p) && uri.length > p.length) uri.substring(p.length) else null
        }

        /** Reads a device song's file: (label, value) lines, a line only for a value that could be read. Replaced in tests. */
        @JvmField
        var probe: (Context, Player.Track) -> List<Pair<Int, String>> = ::readFile

        @JvmStatic
        fun readFile(c: Context, t: Player.Track): List<Pair<Int, String>> {
            val out = ArrayList<Pair<Int, String>>()
            val uri = Uri.parse(t.uri ?: return out)
            var fmt: MediaFormat? = null
            val ex = MediaExtractor()
            try {
                ex.setDataSource(c, uri, null)
                for (i in 0 until ex.trackCount) {
                    val f = ex.getTrackFormat(i)
                    if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) { fmt = f; break }
                }
            } catch (e: Exception) {
            } finally {
                ex.release()
            }
            fmt?.getString(MediaFormat.KEY_MIME)?.let { out.add(R.string.np_file_format to codecName(it)) }
            if (fmt?.containsKey(MediaFormat.KEY_SAMPLE_RATE) == true) {
                out.add(R.string.np_file_rate to String.format(Locale.ROOT, "%.1f kHz", fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) / 1000f))
            }
            val bits = when {
                fmt == null -> 0
                fmt.containsKey("bits-per-sample") -> fmt.getInteger("bits-per-sample")
                fmt.containsKey(MediaFormat.KEY_PCM_ENCODING) -> when (fmt.getInteger(MediaFormat.KEY_PCM_ENCODING)) {
                    android.media.AudioFormat.ENCODING_PCM_8BIT -> 8
                    android.media.AudioFormat.ENCODING_PCM_16BIT -> 16
                    android.media.AudioFormat.ENCODING_PCM_24BIT_PACKED -> 24
                    android.media.AudioFormat.ENCODING_PCM_32BIT, android.media.AudioFormat.ENCODING_PCM_FLOAT -> 32
                    else -> 0
                }
                else -> 0
            }
            if (bits > 0) out.add(R.string.np_file_bits to "$bits bit")
            if (fmt?.containsKey(MediaFormat.KEY_BIT_RATE) == true) {
                out.add(R.string.np_file_bitrate to "${fmt.getInteger(MediaFormat.KEY_BIT_RATE) / 1000} kbps")
            }
            if (t.duration > 0) {
                val s = t.duration / 1000
                out.add(R.string.np_file_length to String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60))
            }
            try {
                c.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.RELATIVE_PATH), null, null, null)?.use { cur ->
                    if (cur.moveToFirst()) {
                        val size = cur.getLong(0)
                        if (size > 0) out.add(R.string.np_file_size to String.format(Locale.ROOT, "%.1f MB", size / 1048576f))
                        val dir = cur.getString(1)
                        if (!dir.isNullOrEmpty()) out.add(R.string.np_file_folder to dir.trimEnd('/'))
                    }
                }
            } catch (e: Exception) {
            }
            return out
        }

        /** "audio/flac" → "FLAC", "audio/mp4a-latm" → "AAC", others: the part after the slash in capitals. */
        @JvmStatic
        fun codecName(mime: String): String = when (mime.lowercase(Locale.ROOT)) {
            "audio/mp4a-latm" -> "AAC"
            "audio/mpeg" -> "MP3"
            "audio/raw" -> "PCM"
            "audio/vorbis" -> "Vorbis"
            "audio/opus" -> "Opus"
            else -> mime.substringAfter('/').uppercase(Locale.ROOT)
        }
    }
}

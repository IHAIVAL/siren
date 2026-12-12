package com.oneuibook.siren.next.keep

import com.oneuibook.siren.next.browse.ArtistArt
import com.oneuibook.siren.next.browse.ArtistMotion
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track

/**
 * (2.0.0 b68 item 17 R5) The playing song's artist, and the next song's, made ready before their page is opened: when a
 * song starts, its first artist's record (Apple's colours, photo and logo, Spotify's kept photo) is brought up to date
 * if it is due, as the page would. Only Apple's public pages and the pictures are asked: nothing of Spotify (its kept
 * answers only). Under the same network rule as Canvas clips ([ArtistMotion.wanted]), with Apple's look on. Each
 * artist is asked at most once in [AGAIN_MS]; one at a time, [ArtistAhead.GAP_MS] apart.
 *
 * The songs' and records' titles are also handed to the page ([ArtistFetch.hint], R1) so it can ask Apple at once.
 */
object ArtistSoon {
    const val AGAIN_MS = 30 * 60 * 1000L

    /** Off in the tests' app and the emulator checks' build (they ask no one outside); tests switch it on with their own [run]. */
    @Volatile var off: Boolean = com.oneuibook.siren.next.ci.Ci.on || "robolectric" == android.os.Build.FINGERPRINT

    /** Where the look-ups run (one at a time). */
    @Volatile var run: (Runnable) -> Unit = { r -> exec.execute(r) }
    private val exec = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "artist-soon").apply { isDaemon = true } }

    /** One artist to make ready: its Spotify id, the name the player gave, and the titles of its songs and records here. */
    data class Want(val id: String, val name: String, val titles: List<String>)

    /** Pure: the first artists of this song and the next one (Spotify songs with an artist id only), each once. */
    fun wanted(s: PlayerState): List<Want> {
        val out = LinkedHashMap<String, Want>()
        for (t in listOfNotNull(s.track, s.upNext.firstOrNull())) {
            if (t.id.source != Source.SPOTIFY || t.artistId.isEmpty()) continue
            val titles = listOf(t.title, t.album).filter { it.isNotEmpty() }
            out[t.artistId] = out[t.artistId]?.let { it.copy(titles = (it.titles + titles).distinct()) } ?: Want(t.artistId, firstName(t), titles)
        }
        return out.values.toList()
    }

    /** The player's artist line is every artist joined with ", "; the first is taken (a name with a comma in it is cut: the page asks again). */
    private fun firstName(t: Track): String = t.artist.substringBefore(", ").trim()

    private var lastKey = ""
    private val asked = HashMap<String, Long>()

    /**
     * Called on every player change (cheap when the songs are the same): hints handed over; the artists due asked,
     * when [allowed]. [ask] makes one artist's record (the app's: [ArtistFetch.refresh] with the kept titles and photo).
     */
    fun follow(s: PlayerState, allowed: () -> Boolean, due: (String) -> Boolean, ask: (Want) -> Unit, now: () -> Long = System::currentTimeMillis,
               warm: (Want) -> Unit = {}) {
        val want = wanted(s)
        val key = want.joinToString(",") { it.id }
        synchronized(this) { if (key == lastKey) return; lastKey = key }
        for (w in want) ArtistFetch.hint(w.id, w.titles)
        if (off) return
        // (b92 "빗코드는 아티스트 폰트 바로바로 뜨는데": the kept logo and photo read into memory now, so the page draws them at once)
        for (w in want) runCatching { warm(w) }
        if (want.isEmpty() || !allowed()) return
        val todo = synchronized(this) {
            val t = now()
            want.filter { w -> t - (asked[w.id] ?: Long.MIN_VALUE / 2) >= AGAIN_MS }.onEach { asked[it.id] = t }
        }
        if (todo.isEmpty()) return
        run(Runnable {
            for ((i, w) in todo.withIndex()) {
                if (!runCatching { due(w.id) }.getOrDefault(false)) continue
                if (i > 0) runCatching { Thread.sleep(ArtistAhead.GAP_MS) }
                runCatching { ask(w) }
                runCatching { warm(w) }
            }
        })
    }

    /** The app's wiring (SirenApp, on each player change). */
    fun follow(app: com.oneuibook.siren.next.SirenApp, s: PlayerState) {
        val keep by lazy { ArtistKeep.of(app) }
        val spotify = app.browse.spotify
        follow(s,
            allowed = {
                val cm = app.getSystemService(android.net.ConnectivityManager::class.java)
                com.oneuibook.siren.next.settings.Looks.appleArtist &&
                    ArtistMotion.wanted(com.oneuibook.siren.next.settings.Looks.canvas, cm?.activeNetwork != null, cm?.isActiveNetworkMetered != false)
            },
            due = { id ->
                val r = keep.get(id)
                keep.due(r) || (r?.found == true && keep.file(id, ArtistKeep.HERO) == null)
            },
            ask = { w ->
                val r = keep.get(w.id)
                val saved = runCatching { spotify.fromSaved { com.oneuibook.siren.next.browse.Items.item(spotify.get("/artists/${w.id}")) } }.getOrNull()
                val name = r?.name?.ifEmpty { null } ?: saved?.title?.ifEmpty { null } ?: w.name
                val titles = (ArtistFetch.hints(w.id) + runCatching { ArtistAhead.keptTitles(spotify, w.id) }.getOrDefault(emptyList())).distinct()
                val country = runCatching { spotify.fromSaved { spotify.get("/me") }.optString("country") }.getOrNull().orEmpty()
                // (asked with a song or two: Apple's "not this artist" is left for the page to say, R1)
                ArtistFetch.refresh(keep, w.id, name, titles, saved?.let { it.bigImage ?: it.image }, country, apple = true,
                    px = ArtistArt.Px.of(app.resources.displayMetrics.density), final = false, who = "playing song")
            },
            warm = { w ->
                if (com.oneuibook.siren.next.settings.Looks.appleArtist) {
                    val kp = com.oneuibook.siren.next.browse.KeptPics
                    kp.warm(keep.file(w.id, ArtistKeep.LOGO), kp.LOGO_SIDE, fast = true)
                    kp.warm(keep.file(w.id, ArtistKeep.HERO), kp.HERO_SIDE)
                }
            })
    }
}

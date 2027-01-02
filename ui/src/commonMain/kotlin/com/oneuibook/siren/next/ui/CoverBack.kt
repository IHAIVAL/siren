package com.oneuibook.siren.next.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Type
import com.oneuibook.siren.next.ci.ciMark
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.ArtistPick
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.ByArtist
import com.oneuibook.siren.next.browse.DetailLoad
import com.oneuibook.siren.next.browse.ItemMenu
import com.oneuibook.siren.next.browse.Mark
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.openArtist
import com.oneuibook.siren.next.look.softEdges
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToLong
import kotlin.math.sign

/**
 * The cover's own gestures on the one-column player (old NowPlaying U1 4.4 / 4.5; diff items 35-36):
 *  - a sideways swipe takes the cover and its mirror, the next / previous cover coming in beside it; let go past 35 % of
 *    the width or faster than 800dp/s that way the song changes (the cover goes out in at most 200 ms and the incoming
 *    one holds the place until the new song's own is drawn, 3 s at most), else it springs back (420 ms). Toward no song
 *    it gives at most an eighth of the width (old rubber). While the new song is waited for, a pull starts from the cover
 *    that stands there: back the way it came it brings the song before again, on the same way it asks for the next one;
 *  - a long press lifts it a little (3.5 %) and shrinks it into the small cover of the album's songs ([AlbumBack],
 *    [CoverFlight]), 400 ms; a tap on that small cover or an empty part brings it back.
 */
class CoverMoves(private val scope: CoroutineScope) {
    /** The cover's pull sideways (dp, + = right) and the song coming in (+1 the next, −1 the previous). */
    val swipe = Animatable(0f)
    var dir by mutableIntStateOf(0)
    /** Let go past the threshold: the song was asked for and the incoming cover holds until [holdFor] is no longer shown. */
    var holdFor by mutableStateOf<TrackId?>(null)
    /**
     * The song coming in, taken once when the pull turns its way (old incoming(dir): Player.neighbor(dir)); null where
     * it is not known. (b42, user "앨범 스크롤 하면 한틱씩 튄다": read from the queue on every frame, it became the song
     * after the next the moment the queue moved on, for the frames until the new song's own cover was drawn.)
     */
    var incoming by mutableStateOf<Track?>(null)
        private set
    private var from = 0f
    /** The finger's way since it went down, and whether it is still there. */
    private var travel = 0f
    private var held = false
    /** Where the pull stands while the song asked for is waited for, its cover in the middle: a width to the side; else 0. */
    private var rest = 0f
    private var near: (Int) -> Track? = { null }
    private var job: Job? = null
    private var holdJob: Job? = null

    /** 0 the cover, 1 the album side (FlipFrame says what a frame between them shows). */
    val flip = Animatable(0f)
    var flipTo by mutableStateOf(0f)
    /** The held cover's rise (0..1). */
    val lift = Animatable(0f)

    val busy get() = swipe.value != 0f || holdFor != null || dir != 0

    fun grab() {
        job?.cancel()
        holdJob?.cancel()
        sliding = false
        from = swipe.value
        travel = 0f
        held = true
        // (the slide was under way and its song is there already)
        if (landedEarly) { landedEarly = false; endHold() }
    }

    /** The finger is [travel] dp from where it went down; [has] whether a song is that way, [neighbor] which. */
    fun drag(travel: Float, width: Float, has: (Int) -> Boolean, neighbor: (Int) -> Track? = { null }) {
        this.travel = travel
        near = neighbor
        val raw = from + travel
        // (the song asked for stands in the middle, the one it came from beside it: both as they are)
        if (holdFor != null) { job = scope.launch { swipe.snapTo(raw) }; return }
        val d = if (raw < 0f) 1 else -1
        if (d != dir || incoming == null) incoming = neighbor(d)
        dir = d
        val x = if (has(d)) raw else rubber(raw, width)
        job = scope.launch { swipe.snapTo(x) }
    }

    fun release(vxDp: Float, width: Float, has: (Int) -> Boolean, go: (Int) -> Unit, showing: TrackId?) {
        held = false
        if (holdFor != null) { releaseWaiting(vxDp, width, has, go); return }
        val x = swipe.value
        val d = if (x < 0f) 1 else -1
        val fast = abs(vxDp) >= FLING_DP && sign(vxDp) == sign(x)
        val ok = x != 0f && has(d) && (abs(x) >= width * COMMIT || fast)
        job?.cancel()
        job = scope.launch {
            if (!ok) { springBack(BACK_MS, POPUP_ENTER); return@launch }
            val ms = slideMs(x, width)
            // (skip latency K1: the song is asked for as the slide starts, its sound's fade inside the slide)
            holdFor = showing
            go(d)
            slideOut(if (d > 0) -width else width, ms)
        }
    }

    /** The finger is gone without letting go of anything (another gesture took it, the window changed): as it was before it. */
    fun cancel() {
        if (!held) return
        held = false
        job?.cancel()
        job = scope.launch { if (holdFor != null) slideOut(rest, BACK_MS, POPUP_ENTER) else springBack(BACK_MS, POPUP_ENTER) }
    }

    /**
     * Let go while the song asked for is waited for (audit 12-25 PLAYER1-2: the way was read from the whole pull, a width
     * out already, so every touch asked for the next song again). The finger's own way counts, from the cover that stands
     * there: back, the cover of the song it came from is in its place again and nothing is waited for; on, the next one is
     * asked for as well; not far enough, it waits on.
     */
    private fun releaseWaiting(vxDp: Float, width: Float, has: (Int) -> Boolean, go: (Int) -> Unit) {
        val d = if (travel < 0f) 1 else -1
        val back = travel != 0f && sign(travel) != sign(rest)
        val fast = abs(vxDp) >= FLING_DP && sign(vxDp) == sign(travel)
        val ok = travel != 0f && (back || has(d)) && (abs(travel) >= width * COMMIT || fast)
        job?.cancel()
        if (ok) go(d)
        if (ok && back) { holdFor = null; rest = 0f }
        job = scope.launch {
            when {
                !ok -> slideOut(rest, BACK_MS, POPUP_ENTER)
                back -> springBack(slideMs(travel, width), EMPHASIZED)
                else -> slideOut(rest, slideMs(travel, width))
            }
        }
    }

    private suspend fun springBack(ms: Int, easing: androidx.compose.animation.core.Easing) {
        swipe.animateTo(0f, tween(ms, easing = easing))
        dir = 0
        incoming = null
    }

    /** The slide out, the song already asked for; one that arrives during it is put down on the slide's last frame. */
    private suspend fun slideOut(to: Float, ms: Int, easing: androidx.compose.animation.core.Easing = EMPHASIZED) {
        rest = to
        landedEarly = false
        sliding = true
        try { swipe.animateTo(to, tween(ms, easing = easing)) } finally { sliding = false }
        holdJob?.cancel()
        if (landedEarly) { landedEarly = false; endHold(); return }
        holdJob = scope.launch { delay(HOLD_MS); endHold() }
    }

    /** The slide out is running (go already called). */
    var sliding by mutableStateOf(false)
        private set
    private var landedEarly = false

    /**
     * ⏭ / ⏮ (old skipByButton): the song is asked for at the press and the cover slides out and the next one in over
     * 200 ms meanwhile (skip latency K1: it was asked for only after the slide, 310–450 ms after the press). False when
     * a swipe is under way: the caller asks for the song at once.
     */
    fun byButton(d: Int, width: Float, neighbor: (Int) -> Track?, go: (Int) -> Unit, showing: TrackId?): Boolean {
        if (busy || width <= 0f) return false
        incoming = neighbor(d)
        dir = d
        job?.cancel()
        holdFor = showing
        go(d)
        job = scope.launch { slideOut(if (d > 0) -width else width, BUTTON_MS) }
        return true
    }

    /**
     * The new song's cover is drawn (or it took too long): the cover is back in its place; during the slide out, on its
     * last frame (K1: never cut short).
     */
    fun shown(id: TrackId?) {
        if (holdFor == null || id == holdFor) return
        if (sliding) landedEarly = true else endHold()
    }

    /**
     * The song asked for is the one shown now ([showing] is no longer the one the hold began on): the cover is in its
     * place and nothing comes in beside it, from this very frame; [endHold] puts the values away after it. (b42: the
     * incoming cover went a frame before the pull was back at 0, the stage still a width away for that frame.)
     */
    fun landed(showing: TrackId?): Boolean = holdFor != null && showing != holdFor && !sliding

    /** Where the stage stands in that frame: in its place, or where a finger has pulled the cover meanwhile. */
    val landedAt: Float get() = if (held) swipe.value - rest else 0f

    private fun endHold() {
        holdJob?.cancel()
        job?.cancel()
        if (held) {
            // (a finger has the cover: it is the shown song's own now, and stays under the finger)
            val x = swipe.value - rest
            from -= rest
            rest = 0f
            holdFor = null
            dir = if (x < 0f) 1 else if (x > 0f) -1 else 0
            incoming = if (dir == 0) null else near(dir)
            job = scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { swipe.snapTo(x) }
            return
        }
        // (at once where nothing else moves the pull, as when the hold ends; the values are put away whatever happens)
        job = scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
            try { swipe.snapTo(0f) } finally { holdFor = null; rest = 0f; dir = 0; incoming = null }
        }
    }

    /** Puts a swipe away at once (another layout, the lyrics, the player closing). */
    fun reset() { if (busy) endHold() }

    fun toggleFlip() {
        val to = if (flipTo > 0.5f) 0f else 1f
        flipTo = to
        pressJob?.cancel()
        pressJob = scope.launch { lift.animateTo(0f, tween(320)) }
        scope.launch {
            val m = com.oneuibook.siren.next.ci.FrameStats.moveBegan(if (to > 0.5f) "cover turn" else "cover turn back")
            com.oneuibook.siren.next.look.Moving.begin()
            try {
            // (3.7.2: toward the album side, the shrinking picture is put where the cover stands and drawn once before it
            // moves, so its first frame does not jump by the time it took to build, FlipFrame.PREP)
            if (to > 0.5f && flip.value <= FlipFrame.FLAT) {
                flip.snapTo(FlipFrame.PREP)
                androidx.compose.runtime.withFrameNanos { }
                androidx.compose.runtime.withFrameNanos { }
            }
            val ms = max(120L, (FLIP_MS * abs(to - flip.value)).roundToLong()).toInt()
            launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { androidx.compose.runtime.withFrameNanos {
                com.oneuibook.siren.next.ci.FrameStats.moveStarted(m, it) { ns -> SINE_80.transform((ns / 1e6f / ms).coerceIn(0f, 1f)) } } }
            flip.animateTo(to, tween(ms, easing = SINE_80))
            } finally { com.oneuibook.siren.next.look.Moving.end(); com.oneuibook.siren.next.ci.FrameStats.moveEnded(m) }
        }
    }

    /** 1: the album side has a menu of its own; 0: it has none (a file's album, one that could not be read). */
    private val albumMenu = Animatable(1f)

    /** Told by the album side. Before it shows it is so at once, later (the album could not be read) it fades. */
    suspend fun albumMenu(there: Boolean) {
        val to = if (there) 1f else 0f
        if (FlipFrame.listK(FlipFrame.shrink(flip.value)) <= 0f) albumMenu.snapTo(to) else albumMenu.animateTo(to, tween(200))
    }

    /**
     * How much of the player's ⋮ there is (user 2027-01-02: it stood right over the album side's own menu): it goes as the
     * album's songs come, and comes as they go. One menu button at a time; a side without one leaves the player's.
     */
    fun moreK(): Float = 1f - FlipFrame.listK(FlipFrame.shrink(flip.value)) * albumMenu.value

    /** Back to the cover at once (another song, the player leaving). */
    fun flipBackNow() { if (flipTo > 0f || flip.value > 0f) { flipTo = 0f; scope.launch { flip.snapTo(0f) } } }

    private var pressJob: Job? = null

    /**
     * A finger down on the cover ([on]) or gone. (One at a time: let go within the wait before the rise, the rise still
     * came after it and nothing took it back, so after any quick tap the cover stayed 3.5 % bigger; Ally QA 12-06.)
     */
    fun press(on: Boolean) {
        pressJob?.cancel()
        pressJob = scope.launch {
            if (on) { delay(LIFT_DELAY_MS); lift.animateTo(1f, tween(LIFT_MS, easing = STANDARD)) }
            else lift.animateTo(0f, tween(180, easing = EMPHASIZED))
        }
    }

    companion object {
        const val COMMIT = 0.35f
        const val FLING_DP = 800f
        const val BACK_MS = 420
        const val BUTTON_MS = 200
        const val HOLD_MS = 3000L
        const val FLIP_MS = 400f
        const val LIFT_GROW = 0.035f
        const val LIFT_DELAY_MS = 110L
        /** The long press (ViewConfiguration's 400 ms) less the delay before the rise. */
        const val LIFT_MS = 290
        val EMPHASIZED = CubicBezierEasing(0.2f, 0f, 0f, 1f)
        val STANDARD = CubicBezierEasing(0.2f, 0f, 0f, 1f)
        val POPUP_ENTER = CubicBezierEasing(0.22f, 0.25f, 0f, 1f)
        val SINE_80 = CubicBezierEasing(0.33f, 0f, 0.2f, 1f)

        /** The rest of a slide out or in, [x] of the width gone already. */
        private fun slideMs(x: Float, width: Float): Int = max(100L, (200 * (1f - abs(x) / width)).roundToLong()).toInt()

        /** Toward no song: at most an eighth of the width, less and less the further the finger goes. */
        fun rubber(raw: Float, width: Float): Float {
            val lim = max(1f, width) * 0.125f
            return sign(raw) * lim * (1f - exp(-abs(raw) / lim))
        }
    }
}

/** One album as the back shows it (old AlbumBack.Album). [local]: the album's songs on this device. */
private class BackAlbum(
    val uri: String, val name: String, val artist: String, val artists: List<ByArtist>, val meta: String, val image: String?,
    val songs: List<BrowseItem>, val local: List<com.oneuibook.siren.next.local.LocalSong>? = null,
    /** A YouTube Music album (YTM mode): its pages are YouTube Music's, its songs play from YouTube Music, no Spotify save. */
    val ytm: Boolean = false,
)

/** A YouTube Music song's album from YouTube Music (its album id came with the song), null when it named none. */
private fun ytmAlbum(ctx: android.content.Context, t: Track): BackAlbum? {
    if (t.albumId.isEmpty()) return null
    val p = com.oneuibook.siren.next.browse.YtmPages.load(BrowseItem(com.oneuibook.siren.next.ytm.Ytm.TYPE_ALBUM, t.albumId, "ytm:" + t.albumId, t.album))
    val h = p.head
    val type = ctx.getString(if (h.albumType == "single") R.string.np_type_single else R.string.np_type_album)
    return BackAlbum(h.uri, h.title, h.artistName.ifEmpty { t.artist }, com.oneuibook.siren.next.browse.ByLine.album(h, p.songs, emptyList()).artists,
        listOfNotNull(h.releaseDate.take(4).ifEmpty { null }, type).joinToString(" · "), h.image, p.songs, ytm = true)
}

/**
 * A song on this device: its album's songs in track order from the library (old AlbumBack for LocalMusic; it said "앨범
 * 정보 없음" in Next), or null when the song is not in the library.
 */
private fun localAlbum(app: SirenApp, t: Track): BackAlbum? {
    val lib = app.library
    val song = lib.byId()[t.id.value] ?: return null
    val songs = com.oneuibook.siren.next.local.LocalLibrary.sorted(lib.tracksFor(song.albumKey).filter { it.albumKey == song.albumKey }, "track")
    if (songs.isEmpty()) return null
    return BackAlbum(song.albumKey, song.albumGroup ?: song.album.ifEmpty { song.title }, song.artist, emptyList(), "", song.art.ifEmpty { null },
        songs.map(com.oneuibook.siren.next.local.LocalLibrary::item), songs)
}

/**
 * The back of the cover (old AlbumBack): a header (thumbnail, album, artist, "year · type · genre", save and ⋮) over the
 * album's songs with the playing one marked; a tap on a song plays the album from it; a tap on the thumbnail or an
 * empty part brings the cover back. White on the dark, deeply blurred ground the player draws behind it.
 *
 * [thumb] is what stands in the small cover: the player's own picture that shrank into it ([LandedCover]), nothing while
 * that is on its way; null (the player has no picture): the album's from the net. [onThumb]: where the small cover lies.
 * [onMenu]: whether the side has its own ⋮ (or will, the album on its way): the player's stands there only without it.
 */
@Composable
fun AlbumBack(app: SirenApp, track: Track?, top: Float, thumb: (@Composable () -> Unit)?, onThumb: (LayoutCoordinates) -> Unit, onMenu: suspend (Boolean) -> Unit,
              back: () -> Unit, leave: () -> Unit) {
    val ctx = LocalContext.current
    var album by remember(track?.id) { mutableStateOf<BackAlbum?>(null) }
    var failed by remember(track?.id) { mutableStateOf<Int?>(null) }
    var saved by remember(track?.id) { mutableStateOf(false) }
    LaunchedEffect(track?.id) {
        val t = track ?: return@LaunchedEffect
        if (t.id.source == Source.LOCAL) {
            val a = withContext(Dispatchers.IO) { runCatching { localAlbum(app, t) }.getOrNull() }
            if (a == null) failed = R.string.np_album_none else album = a
            return@LaunchedEffect
        }
        if (t.id.source == Source.YTM) {
            val r = withContext(Dispatchers.IO) { runCatching { ytmAlbum(ctx, t) } }
            val a = r.getOrNull()
            if (a == null) failed = if (r.isFailure) R.string.load_failed else R.string.np_album_none else album = a
            return@LaunchedEffect
        }
        if (t.id.source != Source.SPOTIFY) { failed = R.string.np_album_none; return@LaunchedEffect }
        val s = app.browse.spotify
        val got = withContext(Dispatchers.IO) {
            runCatching {
                // (API diet A8: the album id comes with the song; the song is asked only when it didn't)
                val id = t.albumId.ifEmpty { null } ?: s.get("/tracks/${t.id.local}").optJSONObject("album")?.optString("id")?.ifEmpty { null }
                    ?: return@runCatching null
                val o = s.get("/albums/$id")
                val item = BrowseItem("album", id, "spotify:album:$id", o.optString("name", t.album))
                val songs = DetailLoad.album(s, item)
                val who = artists(o).ifEmpty { t.artist }
                val by = com.oneuibook.siren.next.browse.ByLine.album(item, songs, com.oneuibook.siren.next.browse.Items.byArtists(o)).artists
                val date = o.optString("release_date")
                val type = when (o.optString("album_type").lowercase()) {
                    "single" -> ctx.getString(R.string.np_type_single)
                    "compilation" -> ctx.getString(R.string.np_type_compilation)
                    "album" -> ctx.getString(R.string.np_type_album)
                    else -> null
                }
                val genre = o.optJSONArray("genres")?.optString(0)?.ifEmpty { null }
                val meta = listOfNotNull(date.takeIf { it.length >= 4 }?.substring(0, 4), type, genre).joinToString(" · ")
                val img = o.optJSONArray("images")?.optJSONObject(0)?.optString("url")?.ifEmpty { null } ?: t.artUrl
                // (API_MIN_PLAN C2: from the kept list of saved albums, not asked each time)
                val isSaved = runCatching { com.oneuibook.siren.next.browse.SavedLists.albumSaved(s, item.uri.substringAfterLast(':')) }.getOrDefault(false)
                BackAlbum(item.uri, item.title, who, by, meta, img, songs) to isSaved
            }
        }
        val a = got.getOrNull()
        if (a == null) failed = if (got.isFailure) R.string.load_failed else R.string.np_album_none
        else { album = a.first; saved = a.second }
    }
    val ownMenu = failed == null && track != null && track.id.source != Source.LOCAL
    LaunchedEffect(ownMenu) { onMenu(ownMenu) }
    val menus = LocalMenus.current
    fun goArtist(a: BackAlbum) = ArtistPick.go(a.artists, { leave(); app.browse.openArtist(it, a.ytm) }) { menus?.sheet(a.name, a.artist, a.image, it) }
    val toCover = stringResource(R.string.canvas_show_cover)
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().softEdges(scroll).verticalScroll(scroll).tap(Mark.NONE, toCover, back).padding(top = top.dp, bottom = 24.dp)) {
        val a = album
        Row(Modifier.fillMaxWidth().tap(Mark.NONE, onClick = back).padding(start = 24.dp, end = 14.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(Flight.THUMB.dp).onGloballyPositioned(onThumb).ciMark("back_thumb").testTag(TAG_BACK_THUMB).tap(Mark.PLAYER, toCover, back)) {
                if (thumb != null) thumb()
                else com.oneuibook.siren.next.browse.Art(a?.image ?: track?.artUrl, Modifier.fillMaxSize(), RoundedCornerShape(Flight.THUMB_RADIUS.dp), px = 192)
            }
            Column(Modifier.weight(1f).padding(start = 14.dp, end = 6.dp)) {
                // (b83 item 5, user 12-12 "앨범면에서 앨범이름을": the album's name opens its page, the artist's theirs; the
                // thumbnail and the rest still turn the cover back)
                val toAlbum: (() -> Unit)? = a?.takeIf { it.local == null }?.let { al -> { leave(); app.browse.open(Route.Detail(albumItem(al))) } }
                val toArtist: (() -> Unit)? = a?.takeIf { it.artists.isNotEmpty() }?.let { al -> { goArtist(al) } }
                BasicText(a?.name ?: track?.album.orEmpty(), Modifier.testTag(TAG_BACK_ALBUM).tap(toAlbum ?: back),
                    style = TextStyle(color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                BasicText(a?.artist ?: track?.artist.orEmpty(), Modifier.testTag(TAG_BACK_ARTIST).tap(toArtist ?: back),
                    style = TextStyle(color = Color(0xB3FFFFFF), fontSize = 15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                // (its line kept while the album is asked for: coming in with it, it moved the small cover, the row's middle, under
                // the picture on its way there)
                val meta = if (a == null && failed == null && track?.id?.source != Source.LOCAL) " " else a?.meta
                if (!meta.isNullOrEmpty()) BasicText(meta, style = TextStyle(color = Color(0x99FFFFFF), fontSize = 13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (a != null && a.local == null) {
                // (saving is Spotify's: a YouTube Music album has no heart here)
                if (!a.ytm) Box(Modifier.size(40.dp).tap(Mark.PLAYER, stringResource(if (saved) R.string.unlike else R.string.a11y_like)) {
                    val to = !saved
                    saved = to
                    app.io.execute {
                        val ok = runCatching { app.browse.spotify.change(if (to) "PUT" else "DELETE", "/me/library?uris=" + SpotifyBrowse.enc(a.uri)) }.isSuccess
                        if (!ok) app.main.post { saved = !to; app.browse.menu.say(R.string.action_failed) }
                    }
                }, contentAlignment = Alignment.Center) {
                    com.oneuibook.siren.next.browse.Icon(if (saved) BIcon.HEART_FILL else BIcon.HEART, if (saved) ACCENT else Color.White, Modifier.size(23.dp))
                }
                // (⋮ as on an album's page, docs/DESIGN.md 11)
                Box(Modifier.size(40.dp).testTag(TAG_BACK_MORE).tap(Mark.PLAYER, stringResource(R.string.a11y_more)) {
                    val e = ArrayList<MenuEntry>()
                    e += MenuEntry(ctx.getString(R.string.go_album), BIcon.ALBUM) { leave(); app.browse.open(Route.Detail(albumItem(a))) }
                    if (a.artists.isNotEmpty()) e += MenuEntry(ctx.getString(R.string.go_artist), BIcon.ARTIST) { goArtist(a) }
                    if (!a.ytm) e += MenuEntry(ctx.getString(R.string.open_in_spotify), BIcon.LINK) { ItemMenu.openInSpotify(ctx, a.uri) }
                    if (a.ytm || ItemMenu.webUrl(a.uri) != null) e += MenuEntry(ctx.getString(R.string.share), BIcon.LINK) {
                        if (!ItemMenu.share(ctx, albumItem(a).copy(subtitle = a.artist))) app.browse.menu.say(R.string.action_failed)
                    }
                    menus?.sheet(a.name, a.artist, a.image, e)
                }, contentAlignment = Alignment.Center) {
                    com.oneuibook.siren.next.browse.Icon(BIcon.MORE_V, Color.White, Modifier.size(23.dp))
                }
            }
        }
        val f = failed
        if (a == null) {
            if (f != null) BasicText(stringResource(f), Modifier.padding(horizontal = 24.dp, vertical = 8.dp), style = TextStyle(color = Color(0x99FFFFFF), fontSize = 15.sp))
            return@Column
        }
        if (a.songs.isEmpty()) BasicText(stringResource(R.string.np_album_none), Modifier.padding(horizontal = 24.dp, vertical = 8.dp), style = TextStyle(color = Color(0x99FFFFFF), fontSize = 15.sp))
        a.songs.forEachIndexed { i, it ->
            val cur = track != null && (it.id == track.id.local || it.id == track.id.value)
            val no = it.trackNumber.takeIf { n -> n > 0 } ?: (i + 1)
            val who = it.subtitle
            val ms = it.durationMs
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 1.dp).clip(RoundedCornerShape(14.dp))
                .then(if (cur) Modifier.background(Color(0x1FFFFFFF), RoundedCornerShape(14.dp)).border(1.5.dp, ACCENT.copy(alpha = 0.8f), RoundedCornerShape(14.dp)) else Modifier)
                .ciMark("back_row_$i").tap { playAlbum(app, a, i); back() }.padding(start = 12.dp, top = 10.dp, end = 14.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
                    if (cur) GlyphIcon(Glyph.PLAY, ACCENT, Modifier.size(16.dp))
                    else BasicText(no.toString(), style = TextStyle(color = Color(0x80FFFFFF), fontSize = 14.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center))
                }
                Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
                    BasicText(it.title, style = TextStyle(color = if (cur) ACCENT else Color.White, fontSize = 15.sp,
                        fontWeight = if (cur) FontWeight.Bold else FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!remember(who, a.artist) { com.oneuibook.siren.next.browse.ByLine.same(who, a.artist) }) BasicText(who, style = TextStyle(color = Color(0x99FFFFFF), fontSize = 13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (ms > 0) BasicText(time(ms), style = TextStyle(color = Color(0x80FFFFFF), fontSize = Type.LENGTH, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"))
            }
        }
        Spacer(Modifier.height(8.dp).width(1.dp))
    }
}

/** The album's page, its cover along (b83 item 7: the page drew the grey note until it had one). */
private fun albumItem(a: BackAlbum) = BrowseItem(if (a.ytm) com.oneuibook.siren.next.ytm.Ytm.TYPE_ALBUM else "album", a.uri.substringAfterLast(':'), a.uri, a.name, a.artist, image = a.image, artists = if (a.ytm) emptyList() else a.artists)

/** The album as the context from that song, with a window of its songs if Spotify refuses the context (old playSpotify). */
private fun playAlbum(app: SirenApp, a: BackAlbum, idx: Int) {
    a.local?.let { l -> app.play.playLocal(l, idx, a.uri, a.name); return }
    if (a.ytm) {
        // (the album from YouTube Music's stream, as its page plays it)
        val l = a.songs.map { com.oneuibook.siren.next.ytm.Ytm.ytmItem(it) }.filter { it.playable }
            .map { com.oneuibook.siren.next.local.LocalSong.ofYtm(it.id, it.title, it.artist.ifEmpty { it.subtitle }, it.album, it.durationMs, it.thumb, it.albumId, it.artistId) }
        if (l.isNotEmpty()) app.play.playLocal(l, idx.coerceIn(0, l.size - 1), a.uri, a.name)
        return
    }
    val uris = ArrayList<String>()
    var pos = 0
    for (i in max(0, idx - 15) until minOf(a.songs.size, idx + 50)) {
        val u = a.songs[i].uri
        if (!u.startsWith("spotify:track:")) continue
        if (i == idx) pos = uris.size
        uris += u
    }
    app.play.playContext(a.uri, a.songs[idx].uri, uris, pos)
}

private fun artists(o: JSONObject): String {
    val a = o.optJSONArray("artists") ?: return ""
    return (0 until a.length()).mapNotNull { a.optJSONObject(it)?.optString("name")?.ifEmpty { null } }.joinToString(", ")
}

private fun time(ms: Long): String { val s = ms / 1000; return "%d:%02d".format(s / 60, s % 60) }

/** The app's accent (Settings > 화면 > 강조 색상; 3.6.0: was red always, old Ui.ACCENT). */
private val ACCENT: Color @Composable get() = com.oneuibook.siren.next.browse.LocalLook.current.accent

/** The album side's small picture (tests find it). */
const val TAG_BACK_THUMB = "back_thumb"
const val TAG_BACK_ALBUM = "back_album"
const val TAG_BACK_ARTIST = "back_artist"
const val TAG_BACK_MORE = "back_more"

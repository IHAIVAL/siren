package com.oneuibook.siren.next.browse

import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.keep.ArtistFetch
import com.oneuibook.siren.next.keep.ArtistKeep
import com.oneuibook.siren.next.playback.free
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.max

internal const val TAG_ARTIST_PHOTO = "artist_photo"
internal const val TAG_ARTIST_ROUND = "artist_round"
internal const val TAG_ARTIST_LOGO = "artist_logo"
internal const val TAG_ARTIST_NAME = "artist_name"
internal const val TAG_ARTIST_PLAY = "artist_play"
internal const val TAG_ARTIST_SHUFFLE = "artist_shuffle"
internal const val TAG_ARTIST_FOLLOW = "artist_follow"

/**
 * The artist page's colours (ARTIST_PAGE_PLAN C1): the page's background is the artist's colour; the text, cards and
 * chips follow Siren's own light/dark rules for whichever reads better on it; the accent is the artist's key colour,
 * else its first text colour, else white or black, whichever has at least 3:1 against the background.
 */
object ArtistLook {
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val BLACK = 0xFF000000.toInt()
    /** The page darkens to this much less at its foot (C2). */
    const val FOOT_DARKER = 0.12f
    /** The page keeps its colour flat down to here (the photo's foot at most), then darkens: no seam under the photo. */
    const val FLAT_TO = 0.62f

    fun contrast(a: Int, b: Int): Double {
        val la = AlbumWash.lum(a); val lb = AlbumWash.lum(b)
        return (max(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    /** Dark text reads worse than light on [bg]: the page is "dark". */
    fun darkOn(bg: Int): Boolean = contrast(WHITE, bg) >= contrast(BLACK, bg)

    fun accent(bg: Int, key: Int, text1: Int): Int =
        listOf(key, text1).firstOrNull { it != 0 && contrast(it, bg) >= 3.0 } ?: if (darkOn(bg)) WHITE else BLACK

    fun of(base: Look, bg: Int, key: Int, text1: Int): Look =
        base.copy(dark = darkOn(bg), accent = Color(accent(bg, key, text1)), page = Color(bg or 0xFF000000.toInt()), second = null)

    fun darker(c: Int, by: Float = FOOT_DARKER): Int {
        fun ch(s: Int) = (((c shr s) and 255) * (1f - by)).toInt().coerceIn(0, 255) shl s
        return (0xFF000000.toInt()) or ch(16) or ch(8) or ch(0)
    }

    /** The page's background (C2): its colour, flat to under the photo, then down to [FOOT_DARKER] darker. */
    fun backdrop(bg: Color): Brush = Brush.verticalGradient(0f to bg, FLAT_TO to bg, 1f to Color(darker(bg.toArgbInt())))

    private fun Color.toArgbInt(): Int = ((alpha * 255 + 0.5f).toInt() shl 24) or ((red * 255 + 0.5f).toInt() shl 16) or
        ((green * 255 + 0.5f).toInt() shl 8) or (blue * 255 + 0.5f).toInt()

    /** The round head (G12 12-1): the circle's share of the page's width, and how small or large it may get. */
    const val ROUND_PART = 0.42f
    val ROUND_MIN = 160.dp
    val ROUND_MAX = 280.dp
    /** The round head's backdrop: how far the preview is blurred, and how much of the page's colour lies over it. */
    val BACKDROP_BLUR = 26.dp
    const val BACKDROP_WASH = 0.35f

    /**
     * What the page shows of an artist's record (plan L6: one look, only the data differs): Apple's photo, logo and
     * colours when [apple] is on and Apple had the artist, else Spotify's photo and the colours taken from it.
     * [wide]: the photo goes across the page; false (Apple's round-avatar artists only, G12 12-1): the round photo over
     * the blurred backdrop.
     */
    data class Shown(val bg: Int, val key: Int, val text1: Int, val thumb: String, val hero: File?, val logo: File?,
                     val logoW: Int, val logoH: Int, val apple: Boolean, val motion: String = "", val wide: Boolean = true,
                     val motionAspect: Float = 1f)

    fun shown(keep: ArtistKeep, r: ArtistKeep.Rec?, apple: Boolean): Shown? {
        if (r == null) return null
        if (apple && r.found && r.bg != 0) {
            val logo = keep.file(r.id, ArtistKeep.LOGO)
            // (2.0.0 b68 item 17 R2) Apple's colours come the moment its page is read: until its photo is in, Spotify's
            // photo (and its preview) under them
            val hero = keep.file(r.id, ArtistKeep.HERO)
            val thumb = if (hero != null) r.thumb.ifEmpty { r.spotThumb } else r.spotThumb.ifEmpty { r.thumb }
            return Shown(r.bg, r.key, r.text1, thumb, hero ?: keep.file(r.id, ArtistKeep.SPOT), logo,
                if (logo != null) r.logoW else 0, if (logo != null) r.logoH else 0, true, r.motion, r.wide, r.motionAspect)
        }
        // (12-1: Spotify's photo has no padded band, so it keeps the full-width shape)
        if (r.spotBg == 0) return null
        return Shown(r.spotBg, r.spotKey, 0, r.spotThumb, keep.file(r.id, ArtistKeep.SPOT), null, 0, 0, false)
    }
}

/**
 * The artist's moving photo (ARTIST_PAGE_PLAN A8): Apple's HLS square played silent and looping by Canvas's
 * [com.oneuibook.siren.next.playback.ClipPlayer] straight from its address (never kept), over the still photo once its
 * first picture is there; only with the Canvas setting letting clips come on this network, and online.
 */
object ArtistMotion {
    /** For the tests: the addresses opened. */
    val opened = java.util.concurrent.CopyOnWriteArrayList<String>()

    /** The last artist page with a wide head: whether its record has a moving photo (the self test). */
    @Volatile var lastPage = "none since the app started"
    /** What the last moving photo did, step by step (the self test): no address in it, only what kind it was. */
    @Volatile var last = "none since the app started"

    /**
     * What the player is given for the stream at [master] (user 12-13 "아티스트 영상 아직도 안됨": the phone had found
     * Imagine Dragons' address and the photo stood still; the address is an HLS playlist of one .mp4 in byte ranges,
     * and the platform player was handed the playlist): the one .mp4 itself, as the album's moving cover takes it
     * ([com.oneuibook.siren.next.art.AppleMotion.oneFile]: H.264, at most 1080 wide), played straight from its
     * address, never kept; the playlist only when it is not one file. Two small playlists are read: a worker thread.
     */
    fun source(master: String): Pair<String, String> {
        val (one, why) = runCatching { com.oneuibook.siren.next.art.AppleMotion.oneFile(master) }.getOrElse { null to it.javaClass.simpleName }
        return if (one != null) one.url to "one file .mp4 ${one.w}x${one.h}" else master to "the playlist itself ($why)"
    }

    /** One moving photo's steps into [last]. */
    class Note(private val kind: String, private val clock: () -> Long = android.os.SystemClock::elapsedRealtime) {
        private val t0 = clock()
        private var seen = false
        init { last = "$kind: asked" }
        fun opened() { if (!seen) last = "$kind: opened after ${clock() - t0} ms, no picture yet" }
        fun picture(by: String) { if (!seen) { seen = true; last = "$kind: first picture after ${clock() - t0} ms ($by)" } }
        fun left() {
            if (!seen) last = "$kind: left after ${clock() - t0} ms without a picture; clip player: " + com.oneuibook.siren.next.playback.ClipStats.line()
        }
    }

    /** Pure: [mode] Canvas's setting, [online] a network, [metered] a paid one. */
    fun wanted(mode: com.oneuibook.siren.next.art.CanvasStore.Mode, online: Boolean, metered: Boolean): Boolean = online && when (mode) {
        com.oneuibook.siren.next.art.CanvasStore.Mode.OFF -> false
        com.oneuibook.siren.next.art.CanvasStore.Mode.WIFI -> !metered
        com.oneuibook.siren.next.art.CanvasStore.Mode.ALWAYS -> true
    }

    @Composable
    fun wanted(c: android.content.Context): Boolean {
        val cm = remember { c.getSystemService(android.net.ConnectivityManager::class.java) }
        val mode = com.oneuibook.siren.next.settings.Looks.canvas
        val online = cm?.activeNetwork != null; val metered = cm?.isActiveNetworkMetered != false
        val ok = wanted(mode, online, metered)
        if (!ok) androidx.compose.runtime.SideEffect { last = "not played: Canvas setting $mode, " + (if (online) "online" else "offline") + (if (metered) ", metered network" else "") }
        return ok
    }

    @Composable
    fun Layer(url: String, modifier: Modifier) {
        // (none under another page, nor before its own stands, as an album's: [AlbumMotion.Layer])
        val life = LocalPageLife.current
        if (life?.covered == true || !rememberStood()) return
        val app = LocalContext.current.applicationContext as? com.oneuibook.siren.next.SirenApp ?: return
        val players = app.clips
        val src by androidx.compose.runtime.produceState<Pair<String, String>?>(null, url) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { source(url) }
        }
        val (address, kind) = src ?: return
        val player = remember(address) { players.make() }
        val note = remember(address) { Note(kind) }
        var shown by remember(address) { mutableStateOf(false) }
        val a by androidx.compose.animation.core.animateFloatAsState(if (shown) 1f else 0f, tween(300), label = "motion")
        DisposableEffect(address) { onDispose { player.release(); note.left() } }
        val holds = life?.moves == true
        LaunchedEffect(player, holds) { player.play(!holds) }
        if (!players.needsSurface) {
            LaunchedEffect(address) { opened += address; note.opened(); player.openUrl(address, null) { shown = true; note.picture("player") }; player.play(true) }
            return
        }
        androidx.compose.ui.viewinterop.AndroidView({ ctx ->
            android.view.TextureView(ctx).apply {
                isOpaque = false
                surfaceTextureListener = object : android.view.TextureView.SurfaceTextureListener {
                    var surface: android.view.Surface? = null
                    override fun onSurfaceTextureAvailable(st: android.graphics.SurfaceTexture, w: Int, h: Int) {
                        surface = android.view.Surface(st)
                        opened += address
                        note.opened()
                        player.openUrl(address, surface) { shown = true; note.picture("player") }
                        player.play(true)
                    }
                    override fun onSurfaceTextureSizeChanged(st: android.graphics.SurfaceTexture, w: Int, h: Int) {}
                    override fun onSurfaceTextureDestroyed(st: android.graphics.SurfaceTexture): Boolean {
                        player.release(); shown = false; players.free(surface, st); surface = null; return false
                    }
                    // (a picture drawn into the view is a picture, whether or not the player said so)
                    override fun onSurfaceTextureUpdated(st: android.graphics.SurfaceTexture) {
                        if (!shown && surface != null) { shown = true; note.picture("surface") }
                    }
                }
            }
        }, modifier.graphicsLayer { alpha = a })
    }
}

/** Pictures kept as files (the artists' photos and logos), decoded off the main thread, held in memory a while. */
object KeptPics {
    private val mem = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }
    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "siren-kept-pics").apply { isDaemon = true } }
    /** The logos' own thread: a small file, never queued behind a big photo's decoding (b92 "폰트 한박자 느리지"). */
    private val fastIo = Executors.newSingleThreadExecutor { r -> Thread(r, "siren-kept-logos").apply { isDaemon = true } }
    private val main = Handler(Looper.getMainLooper())

    private fun key(f: File) = f.path + "#" + f.lastModified() + "#" + f.length()

    fun cached(f: File): ImageBitmap? = mem.get(key(f))

    /** The ones on no page now go (the PC's window is out of sight): read from their files again. */
    fun clearMemory() = mem.evictAll()

    fun load(f: File, maxSide: Int, fast: Boolean = false, done: (ImageBitmap?) -> Unit) {
        mem.get(key(f))?.let { done(it); return }
        (if (fast) fastIo else io).execute {
            mem.get(key(f))?.let { b -> main.post { done(b) }; return@execute }
            val b = runCatching {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(f.path, o)
                var s = 1
                while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= maxSide) s *= 2
                BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })?.asImageBitmap()
            }.getOrNull()
            if (b != null) mem.put(key(f), b)
            main.post { done(b) }
        }
    }

    /** Read ahead into memory (the playing song's artist, b92): the page then draws its logo and photo at once. */
    fun warm(f: File?, maxSide: Int, fast: Boolean = false) {
        if (f == null || mem.get(key(f)) != null) return
        load(f, maxSide, fast) {}
    }

    /** The sizes the head reads them at (the same picture is one entry whatever size asked). */
    const val LOGO_SIDE = 840
    const val HERO_SIDE = 1280
}

/**
 * A kept picture: at once when it is in memory, else faded in over 150 ms once read (plan K1). [fast] (the logo, b92
 * "아티스트 폰트 한박자 느리지"): read on its own thread, never behind the photo, and drawn at once, no fade.
 */
@Composable
internal fun KeptImage(f: File, modifier: Modifier, scale: ContentScale, align: Alignment, maxSide: Int, fast: Boolean = false) {
    val first = remember(f.path) { KeptPics.cached(f) }
    var img by remember(f.path) { mutableStateOf(first) }
    val a = remember(f.path) { Animatable(if (first != null || fast) 1f else 0f) }
    if (img == null) DisposableEffect(f.path) {
        var live = true
        KeptPics.load(f, maxSide, fast) { if (live) img = it }
        onDispose { live = false }
    }
    LaunchedEffect(img) { if (img != null && a.value < 1f) a.animateTo(1f, tween(150)) }
    img?.let { Image(it, null, modifier.graphicsLayer { alpha = a.value }, contentScale = scale, alignment = align) }
}

/**
 * The artist page's head (ARTIST_PAGE_PLAN §1, A3) in the two shapes Apple's own page has (G12 12-1):
 *
 * - the photo across the page, cut from its top, melting into the page's colour over its lowest 35% ([WideHead]);
 * - for an artist whose only photo is the square avatar file, the round photo over the record's preview laid blurred
 *   across the head ([RoundHead]).
 *
 * Either way the artist's logo (or the name in big letters) is centred under the photo and one centred row under that:
 * shuffle · play · follow — one implementation of each, used by both shapes. Drawn first from the kept record (its
 * colour, then its preview, then the photo and logo from their files, A5); without a record, Spotify's photo.
 */
@Composable
fun ArtistHero(title: String, spotImage: String?, shown: ArtistLook.Shown?, follow: Follow?, scrolledPast: Boolean,
               onPlay: () -> Unit, onShuffle: () -> Unit, scrolled: () -> Float = { 0f }) {
    val look = LocalLook.current
    val move = LocalSplitMove.current
    val win = rememberWin()
    Column(Modifier.fillMaxWidth().splitWidth(move)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val pageW = maxWidth
            val wide = shown?.wide != false
            val thumb = remember(shown?.thumb) { shown?.thumb?.let { ArtistFetch.thumbBitmap(it) } }
            // (C3) the status bar's icons over the photo follow its top's brightness; past the photo, and over the
            // round head (where the page's colour lies over the backdrop), the page's
            val photoLight = remember(thumb) { thumb?.let { ArtistFetch.topLight(it) } }
            StatusIcons(if (photoLight == null) null else if (scrolledPast || !wide) !look.dark else photoLight, pageW.value >= win.w * 0.9f)
            if (wide) WideHead(title, spotImage, shown, thumb, pageW, win, scrolled) else RoundHead(title, shown, thumb, pageW)
        }
        ArtistButtons(follow, onPlay, onShuffle)
    }
}

/**
 * The photo across the page (A3), the logo or name on its melt; the moving photo (A8) belongs to this shape only.
 * (user 12-07 22:26 KST, Apple Music's recording: "가수 폰트 따로 움직이는거만") scrolled, the logo or name and the
 * buttons go up with the page while the photo behind them lags ([PHOTO_LAG] of the way back down, [scrolled] the px the
 * head has gone up), the melt staying with the head, so the page slides over the photo.
 */
@Composable
private fun WideHead(title: String, spotImage: String?, shown: ArtistLook.Shown?, thumb: android.graphics.Bitmap?,
                     pageW: androidx.compose.ui.unit.Dp, win: Win, scrolled: () -> Float) {
    val look = LocalLook.current
    val h = min(pageW * 1.15f, (win.h * 0.62f).dp)
    val lead = coverLead()
    Box(Modifier.fillMaxWidth().height(h + lead).clipToBounds().testTag(TAG_ARTIST_PHOTO)) {
        // (read while drawing only: a scroll moves the layer without composing the head again)
        Box(Modifier.matchParentSize().graphicsLayer { translationY = scrolled().coerceAtLeast(0f) * PHOTO_LAG }.padding(top = lead).testTag(TAG_ARTIST_PHOTO_LAYER)) {
            val hero = shown?.hero
            if (thumb != null) Image(thumb.asImageBitmap(), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
            if (hero != null) KeptImage(hero, Modifier.matchParentSize(), ContentScale.Crop, Alignment.TopCenter, KeptPics.HERO_SIDE)
            else if (thumb == null) Art(spotImage, Modifier.matchParentSize(), RectangleShape, px = 640, glyph = BIcon.ARTIST)
            // (A8) the moving photo over it, online only, never kept; square, cut like the photo (from its top)
            val motion = shown?.motion.orEmpty()
            androidx.compose.runtime.SideEffect { ArtistMotion.lastPage = if (shown == null) "no record yet" else if (motion.isNotEmpty()) "a moving photo in the record" else "no moving photo in the record" }
            if (motion.isNotEmpty() && ArtistMotion.wanted(LocalContext.current)) {
                // (a square one cut like the photo; a wide one (b92) as wide as it takes to cover the head, its own shape)
                val ar = shown?.motionAspect?.takeIf { it > 0f } ?: 1f
                val mw = if (ar == 1f) max(pageW.value, h.value) else max(pageW.value, h.value * ar)
                Box(Modifier.align(Alignment.TopCenter).wrapContentSize(Alignment.TopCenter, unbounded = true).requiredSize(mw.dp, (mw / ar).dp)) {
                    ArtistMotion.Layer(motion, Modifier.matchParentSize())
                }
            }
        }
        // (beside the tablet's column the photo starts under the status bar, its mirror over it; it goes with the photo)
        if (lead > 0.dp) CoverMirror(rememberHeadTop(shown?.hero, thumb, spotImage, pageW.value, h.value), pageW, lead, win.h,
            Modifier.graphicsLayer { translationY = scrolled().coerceAtLeast(0f) * PHOTO_LAG }.fillMaxWidth().height(lead))
        // the melt: the photo's lowest 35% into the page's colour, no line between them
        Box(Modifier.matchParentSize().padding(top = lead).background(Brush.verticalGradient(0f to look.bg.copy(alpha = 0f), 0.65f to look.bg.copy(alpha = 0f), 1f to look.bg)))
        LogoOrName(title, shown, pageW, Modifier.align(Alignment.BottomCenter), bottom = 14.dp)
    }
}

/** The picture [WideHead] shows, as its mirror takes it ([topSquare]): the photo, or what stands in its place until it is read. */
@Composable
private fun rememberHeadTop(hero: File?, thumb: android.graphics.Bitmap?, spotImage: String?, w: Float, h: Float): android.graphics.Bitmap? {
    var photo by remember(hero?.path) { mutableStateOf(hero?.let(KeptPics::cached)) }
    if (hero != null && photo == null) DisposableEffect(hero.path) {
        var live = true
        KeptPics.load(hero, KeptPics.HERO_SIDE) { if (live) photo = it }
        onDispose { live = false }
    }
    val spot = if (hero == null && thumb == null) rememberPicture(spotImage, 640) else null
    val b = photo?.asAndroidBitmap() ?: thumb ?: spot?.asAndroidBitmap() ?: return null
    return remember(b, w, h) { topSquare(b, w, h) }
}

/**
 * The round head (12-1): the record's 24 px preview stretched over the head and blurred, the page's colour over it, its
 * lowest 35% melting into the page as the photo does; the round photo centred on it, the logo or name under it. Nothing
 * new is read for it — the backdrop is the preview the record already carries.
 */
@Composable
private fun RoundHead(title: String, shown: ArtistLook.Shown?, thumb: android.graphics.Bitmap?, pageW: androidx.compose.ui.unit.Dp) {
    val look = LocalLook.current
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + LocalPageHead.current.room
    val side = (pageW * ArtistLook.ROUND_PART).coerceIn(ArtistLook.ROUND_MIN, ArtistLook.ROUND_MAX)
    Box(Modifier.fillMaxWidth().clipToBounds()) {
        if (thumb != null) Image(thumb.asImageBitmap(), null, Modifier.matchParentSize().then(if (com.oneuibook.siren.next.look.Without.BLUR.now) Modifier else Modifier.blur(ArtistLook.BACKDROP_BLUR)),
            contentScale = ContentScale.Crop, alignment = Alignment.Center)
        Box(Modifier.matchParentSize().background(look.bg.copy(alpha = ArtistLook.BACKDROP_WASH)))
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to look.bg.copy(alpha = 0f), 0.65f to look.bg.copy(alpha = 0f), 1f to look.bg)))
        Column(Modifier.fillMaxWidth().padding(top = statusBar + 20.dp, bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(side).shadow(8.dp, CircleShape).testTag(TAG_ARTIST_ROUND)) {
                if (thumb != null) Image(thumb.asImageBitmap(), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop, alignment = Alignment.Center)
                shown?.hero?.let { KeptImage(it, Modifier.matchParentSize(), ContentScale.Crop, Alignment.Center, 840) }
            }
            LogoOrName(title, shown, pageW, Modifier.padding(top = 16.dp))
        }
    }
}

/** How much of the head's scroll the wide photo gives back (0: scrolls with the page, 1: stays where it is). */
internal const val PHOTO_LAG = 0.7f

internal const val TAG_ARTIST_PHOTO_LAYER = "artist_photo_layer"

/** The artist's logo, or the name in big letters where Apple has none (A3): one implementation, both head shapes. */
@Composable
private fun LogoOrName(title: String, shown: ArtistLook.Shown?, pageW: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier,
                       bottom: androidx.compose.ui.unit.Dp = 0.dp) {
    val look = LocalLook.current
    val logo = shown?.logo
    if (logo != null && shown!!.logoW > 0 && shown.logoH > 0) {
        val ratio = shown.logoW.toFloat() / shown.logoH
        var w = min(pageW * 0.78f, 420.dp)
        var lh = w / ratio
        if (lh > 120.dp) { lh = 120.dp; w = lh * ratio }
        Box(modifier.padding(bottom = bottom).size(w, lh).testTag(TAG_ARTIST_LOGO)) {
            KeptImage(logo, Modifier.matchParentSize(), ContentScale.Fit, Alignment.Center, KeptPics.LOGO_SIDE, fast = true)
        }
    } else BasicText(title, modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp,
        bottom = if (bottom > 2.dp) bottom - 2.dp else bottom).testTag(TAG_ARTIST_NAME),
        style = TextStyle(fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, color = look.text, textAlign = TextAlign.Center, lineHeight = 40.sp),
        maxLines = 2, overflow = TextOverflow.Ellipsis)
}

/** The head's one centred row (A3): shuffle · play · follow, the same in both head shapes. */
@Composable
private fun ArtistButtons(follow: Follow?, onPlay: () -> Unit, onShuffle: () -> Unit) {
    val look = LocalLook.current
    Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically) {
        val soft = look.text.copy(alpha = 0.14f)
        Box(Modifier.size(48.dp).testTag(TAG_ARTIST_SHUFFLE).pressable(Press.ICON, onShuffle, stringResource(R.string.shuffle)).background(soft, CircleShape),
            contentAlignment = Alignment.Center) { Icon(BIcon.SHUFFLE, look.text, Modifier.size(22.dp)) }
        val on = if (ArtistLook.contrast(0xFFFFFFFF.toInt(), look.accent.toArgb()) >= ArtistLook.contrast(0xFF000000.toInt(), look.accent.toArgb())) Color.White else Color.Black
        Box(Modifier.size(72.dp).testTag(TAG_ARTIST_PLAY).shadow(6.dp, CircleShape).pressable(Press.ICON, onPlay, stringResource(R.string.play)).background(look.accent, CircleShape),
            contentAlignment = Alignment.Center) { Icon(BIcon.PLAY_SMALL, on, Modifier.size(30.dp)) }
        // (null: no follow for this artist's source, YouTube Music's; the place stays so play stays in the middle)
        if (follow == null) Spacer(Modifier.size(48.dp))
        else Box(Modifier.size(48.dp).testTag(TAG_ARTIST_FOLLOW).pressable(Press.ICON, { follow.toggle() }, stringResource(if (follow.on) follow.labelOn else follow.label))
            .background(soft, CircleShape), contentAlignment = Alignment.Center) {
            Icon(if (follow.on) BIcon.HEART_FILL else BIcon.HEART, if (follow.on) look.accent else look.text, Modifier.size(22.dp))
        }
    }
}

private fun Color.toArgb(): Int = ((alpha * 255 + 0.5f).toInt() shl 24) or ((red * 255 + 0.5f).toInt() shl 16) or
    ((green * 255 + 0.5f).toInt() shl 8) or (blue * 255 + 0.5f).toInt()

/**
 * (C3) The status bar's icons dark over a light top ([light]: whether they should be dark now; null: as the
 * theme has them), while the page has the whole window's width (beside the player the bar is over both). Put back
 * when the page goes.
 */
@Composable
internal fun StatusIcons(light: Boolean?, full: Boolean) {
    // (nor where the page's card begins under the bar: the ground is behind it there)
    val want = if (full && !(com.oneuibook.siren.next.layout.Cards.emptyBar && LocalPageHead.current.startNow != null)) light else null
    // (2.0.1: said through StatusInk, so the player over the bar and the app's theme are weighed in one place)
    DisposableEffect(want) {
        if (want == null) return@DisposableEffect onDispose {}
        com.oneuibook.siren.next.ui.StatusInk.page = want
        onDispose { if (com.oneuibook.siren.next.ui.StatusInk.page == want) com.oneuibook.siren.next.ui.StatusInk.page = null }
    }
}


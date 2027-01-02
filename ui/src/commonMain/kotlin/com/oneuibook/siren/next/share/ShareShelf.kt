package com.oneuibook.siren.next.share

import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.IntState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.Art
import com.oneuibook.siren.next.art.Clip
import com.oneuibook.siren.next.browse.AlbumMotion
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Press
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.browse.ShareJob
import com.oneuibook.siren.next.browse.ShareLine
import com.oneuibook.siren.next.browse.SquircleShape
import com.oneuibook.siren.next.look.androidCanvas
import com.oneuibook.siren.next.look.softEdges
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

internal const val TAG_SHARE_SHOT = "share_shot"
internal const val PREF_LOOK = "share_look"
internal const val PREF_KIND = "share_kind"
internal const val PREF_SOUND = "share_sound"

/** What is sent (user 12-25): the picture standing still, or a film: of its lines being sung ([ShareMotion]), or of a song with its clip ([ShareClip]); silent but for a file's own sound ([ShareChoice.sound]). */
internal enum class ShareKind { PICTURE, VIDEO }

/** What is chosen on the share sheet, for as long as it is up. */
@Stable
internal class ShareChoice(val job: ShareJob, last: String?, lastKind: String?, lastSound: Boolean = false) {
    private val wanted = ShareKind.entries.firstOrNull { it.name == lastKind } ?: ShareKind.PICTURE
    var lines by mutableStateOf(if (job.at in job.lines.indices) setOf(job.at) else emptySet())
        private set
    var trans by mutableStateOf(true)
    var size by mutableStateOf(ShareCard.Size.CARD)
    var look by mutableStateOf(ShareCard.Look.entries.firstOrNull { it.name == last } ?: ShareCard.Look.entries.first())

    /** A song's lyrics can move, and a song with a [clip]; anything else is a picture, unless it is to be heard. */
    private var picked by mutableStateOf(if (job.lines.isEmpty()) ShareKind.PICTURE else wanted)
    val kind: ShareKind get() = if (sound) ShareKind.VIDEO else picked

    /** "소리 넣기" (docs/SHARE_SOUND_PLAN.md 3): what is shared is a film that sounds as the user's own file does. For such files alone. */
    val sound: Boolean get() = asked && why == null
    private var asked by mutableStateOf(job.file != null && lastSound)
    /** It was on when a picture was chosen, and what was chosen before it came on. */
    private var had = false
    private var before = picked
    /** Where in the song the chosen lines are sung; null: a song alone, no file, or lines without times. */
    val sungIn: Stretch? get() = job.file?.let { f -> SharePart.ofLines(lines.map { job.lines[it] }, f.durationMs) }
    /** Why the chosen lines can't be heard (a text); null: they can. */
    val why: Int? get() = when {
        job.file == null || lines.isEmpty() -> null
        sungIn == null -> R.string.share_sound_no_times
        sungIn!!.lenMs > SharePart.MOST_MS -> R.string.share_sound_apart
        else -> null
    }

    /** The picture or the film chosen; a picture is silent, and the film sounds again if it did. */
    fun pick(k: ShareKind) {
        if (k == ShareKind.PICTURE) { had = sound; asked = false } else if (had) asked = true
        picked = k
    }

    /** The box tapped. */
    fun sound(on: Boolean) {
        if (on) { before = picked; if (moves) picked = ShareKind.VIDEO }
        asked = on
        had = on
    }

    /** What was tapped last is what the share sheet opens with next time; a song that has no such choice leaves it as it is. */
    fun keep(p: SharedPreferences) {
        val e = p.edit()
        if (moves) e.putString(PREF_KIND, picked.name)
        if (job.file != null) e.putBoolean(PREF_SOUND, sound)
        e.apply()
    }

    /** The song can't be heard after all: as before the box was tapped. No silent film goes in its stead. */
    fun soundless() { asked = false; had = false; picked = before }

    /** The clip the player shows with the song, once it is here: a song alone is a film with it, and a song's lines are sung over it. */
    var clip by mutableStateOf<Clip?>(null)
        private set
    val moves: Boolean get() = job.lines.isNotEmpty() || clip != null

    /** The song's clip is here; [seen]: a song's pictures stand already, and stay the ones chosen. */
    fun found(c: Clip, seen: Boolean) { clip = c; if (!seen && job.lines.isEmpty()) { picked = wanted; before = wanted } }

    val full: Boolean get() = lines.size >= ShareJob.MOST
    val hasTrans: Boolean get() = lines.any { job.lines[it].trans != null }

    /** Line [i] tapped: on the picture, or off it again; one more than fits is left out, and the answer is false. */
    fun toggle(i: Int): Boolean {
        if (i in lines) lines -= i else if (full) return false else lines += i
        return true
    }

    /** All lines [from] one [to] the other onto the picture, the nearest to [from] first; false: not all fitted. */
    fun run(from: Int, to: Int): Boolean {
        val more = (if (from <= to) from..to else from downTo to).filter { it in job.lines.indices && it !in lines }
        lines += more.take(ShareJob.MOST - lines.size)
        return more.all { it in lines }
    }

    /** The picture's words: the chosen lines in the song's order. */
    fun words() = ShareCard.Words(job.title, job.artist, ShareLine.together(lines.sorted().map { i -> job.lines[i].let { if (trans) it else it.copy(trans = null) } }))
}

// ---- the pictures ----

/** The most room a picture is shown in, px. */
internal data class Seen(val w: Int, val h: Int) {
    /** How wide one is there that is [tall] at [ShareCard.W]. */
    fun wide(tall: Int) = minOf(w, (h.toFloat() * ShareCard.W / tall).roundToInt()).coerceIn(1, ShareCard.W)
}

/**
 * The pictures laid out for [words] and [size], and those drawn already: whole, or [over] the song's [clip], whose first picture is [still].
 * Made on a worker thread, which gets them ready for the screen too ([shown]): as large as they are, on the window's thread that held the PC's for 20 to 70 ms.
 * [seen]: the phone's screen draws copies no larger than it shows them (user 12-28 "가사 공유 좀 버벅이는 듯": three as large as their files
 * are 16 to 40 MB of its graphics memory, sent there anew with each frame once that is full).
 */
internal class Shots(val words: ShareCard.Words, val size: ShareCard.Size, val plans: List<ShareCard.Plan>, val made: Map<ShareCard.Look, Bitmap>, val art: Art?,
                    val clip: Clip? = null, val over: Map<ShareCard.Look, ShareCard.Over> = emptyMap(), val still: Bitmap? = null, private val seen: Seen? = null) {
    /** How wide the screen shows a look, px; null: whatever its size, it draws the file's own. */
    fun wide(l: ShareCard.Look): Int? = seen?.wide(plans.first { it.look == l }.h)
    /** What the screen draws of them. */
    val shown: Map<ShareCard.Look, ImageBitmap> = (made + over.mapValues { it.value.picture }).mapValues { (l, b) -> ShareCard.shown(b, wide(l)).asImageBitmap() }
    val stillShown: ImageBitmap? = still?.let { b ->
        // (one for all the looks: as wide as the widest of them shows it)
        ShareCard.shown(b, if (seen == null || clip == null) null else over.maxOfOrNull { (l, o) -> (ShareClip.whole(clip, o.at).width() * wide(l)!! / ShareCard.W).roundToInt() }).asImageBitmap()
    }
    fun has(l: ShareCard.Look?) = l in made || l in over
    /** What is chosen now, not what was before it: what is shared is the picture shown. */
    fun of(c: ShareChoice) = words == c.words() && size == c.size && clip == c.clip.takeIf { c.kind == ShareKind.VIDEO }
}

/**
 * The finished pictures of what is chosen, all three drawn on worker threads. Their empty places stand first; once there
 * are pictures, those stay until all of the next ones are there and change places with them at once. [seen]: see [Shots].
 */
@Composable
internal fun shots(app: SirenApp, c: ShareChoice, seen: Seen? = null): Shots? {
    val job = c.job
    val words = c.words()
    val size = c.size
    val clip = c.clip.takeIf { c.kind == ShareKind.VIDEO }
    var now by remember(job) { mutableStateOf<Shots?>(null) }
    val art = remember(job) { arrayOfNulls<Result<Art?>>(1) }
    LaunchedEffect(words, size, clip, seen) {
        fun plans(cover: Boolean) = if (clip == null || clip.onCover) ShareCard.looks(cover).map { ShareCard.plan(it, size, words) }
            else (if (words.lines.isEmpty()) ShareCard.TALL else ShareCard.Look.entries).map { ShareCard.tall(it, size, words, clip.w, clip.picH) }
        if (now == null) now = Shots(words, size, withContext(Dispatchers.Default) { plans(job.artUrl != null) }, emptyMap(), null)
        val a = art[0] ?: withContext(Dispatchers.IO) { runCatching { app.art.once(job.track, job.artUrl) } }.also { art[0] = it }
        now = withContext(Dispatchers.Default) {
            val plans = plans(a.getOrNull() != null)
            if (clip != null) {
                val over = plans.map { p -> async { runCatching { p.look to ShareCard.over(p, a.getOrNull()) }.getOrNull() } }.awaitAll()
                return@withContext Shots(words, size, plans, emptyMap(), a.getOrNull(), clip, over.filterNotNull().toMap(), clip.still?.let { BitmapFactory.decodeFile(it.path) }, seen)
            }
            val made = plans.map { p -> async { runCatching { ShareCard.draw(p, a.getOrNull()) }.getOrNull()?.let { p.look to it } } }.awaitAll()
            Shots(words, size, plans, made.filterNotNull().toMap(), a.getOrNull(), seen = seen)
        }
    }
    return now
}

/** The pictures of [s] as films, once all of them are there to start together; none while still pictures are chosen, nor of a song alone with its clip, whose picture stands over that. [part]: what is heard of the song with them. */
@Composable
internal fun motions(s: Shots?, kind: ShareKind, part: Stretch? = null): Map<ShareCard.Look, ShareMotion> {
    var now by remember { mutableStateOf<Triple<Shots, Stretch?, Map<ShareCard.Look, ShareMotion>>?>(null) }
    LaunchedEffect(s, kind, part) {
        now = if (s == null || kind == ShareKind.PICTURE || s.words.lines.isEmpty() && part == null) null else Triple(s, part, withContext(Dispatchers.Default) {
            s.plans.map { p -> async {
                val over = s.over[p.look]?.takeIf { s.words.lines.isNotEmpty() }
                (over?.picture ?: s.made[p.look])?.let { b -> runCatching { p.look to ShareMotion(p, s.art, b, s.words, part, over?.at, s.wide(p.look)) }.getOrNull() }
            } }.awaitAll().filterNotNull().toMap()
        })
    }
    return now?.takeIf { it.first === s && it.second == part && kind != ShareKind.PICTURE }?.third.orEmpty()
}

/**
 * The frame up of a film of [frames], played over and over from when [film] came; none without one. The screen is asked for a picture
 * only when the film's next one is due: it has two or four of its own for each of those, and on the PC every one asked for draws the
 * whole window again.
 */
@Composable
internal fun filmClock(film: Any?, frames: Int?): IntState {
    val clock = remember { mutableIntStateOf(0) }
    LaunchedEffect(film) {
        clock.intValue = 0
        val n = frames ?: return@LaunchedEffect
        val from = withFrameNanos { it }
        while (true) {
            val rest = withFrameNanos {
                // (one that is as good as due is up: else it would be asked for twice)
                val at = it - from + EARLY_NS
                val i = at / FRAME_NS
                clock.intValue = (i % n).toInt()
                (i + 1) * FRAME_NS - at
            }
            delay(rest / 1_000_000)
        }
    }
    return clock
}

private const val FRAME_NS = 1_000_000_000L / ShareMotion.FPS.toLong()
private const val EARLY_NS = 4_000_000L

/** A film played over and over, [clock] being the frame up; the same frames as in the file. Over a clip it is a layer of its own: what it leaves open is open to that alone. */
@Composable
private fun Film(m: ShareMotion, clock: () -> Int) {
    val brush = remember(m) { m.Brush(coarse = true) }
    Box(Modifier.fillMaxSize().then(if (m.clipAt != null) Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen } else Modifier).drawBehind {
        drawIntoCanvas {
            val c = it.androidCanvas
            c.save()
            c.scale(size.width / ShareCard.W, size.height / m.plan.h)
            brush.draw(c, m.frame(clock().coerceAtMost(m.frames - 1)))
            c.restore()
        }
    })
}

/** [o] ([over] for the screen), or its [film], over [clip], which plays in its open place if this is the one [chosen] and stands there as its [first] picture if not: one video at a time. */
@Composable
private fun Clipped(o: ShareCard.Over, over: ImageBitmap, clip: Clip, first: ImageBitmap?, chosen: Boolean, film: ShareMotion?, clock: () -> Int) {
    val at = remember(o, clip) { ShareClip.whole(clip, o.at) }
    // (all of the clip's file where it is on the picture, whatever of that is in sight)
    val there = Modifier.layout { m, room ->
        val k = room.maxWidth / ShareCard.W.toFloat()
        val p = m.measure(Constraints.fixed((at.width() * k).roundToInt(), (at.height() * k).roundToInt()))
        layout(room.maxWidth, room.maxHeight) { p.place((at.left * k).roundToInt(), (at.top * k).roundToInt()) }
    }
    if (first != null) Image(first, null, there, contentScale = ContentScale.FillBounds, filterQuality = FilterQuality.Medium)
    if (chosen) AlbumMotion.Layer(clip, there)
    if (film != null) Film(film, clock) else Image(over, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds, filterQuality = FilterQuality.Medium)
}

/** What a look is called: its picture says it to TalkBack. */
@Composable
internal fun nameOf(l: ShareCard.Look) = stringResource(when (l) {
    ShareCard.Look.COVER -> R.string.share_look_cover
    ShareCard.Look.PAGE -> R.string.share_look_page
    ShareCard.Look.GLASS -> R.string.share_look_glass
})

/** The finished picture [p] of [s] in its rounded corners, its rim round it; its [film] where that plays, over the clip if there is one ([on]: which plays too). */
@Composable
internal fun Face(s: Shots, p: ShareCard.Plan, film: ShareMotion?, on: Boolean, clock: () -> Int) {
    val look = LocalLook.current
    val shape = RoundedCornerShape(CORNER.dp)
    val img = s.shown[p.look]
    Box(Modifier.fillMaxSize().clip(shape).background(look.placeholder)) {
        val over = s.over[p.look]
        if (over != null && img != null && s.clip != null) Clipped(over, img, s.clip, s.stillShown, on, film, clock)
        else if (film != null) Film(film, clock)
        else if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds, filterQuality = FilterQuality.Medium)
    }
    Box(Modifier.fillMaxSize().border(0.8.dp, look.coverRim, shape))
}

/** The pictures side by side ([SharePlaces]), as large as the room shows all of them; those with a film in [moving] play it, and the [chosen] one its clip. */
@Composable
internal fun Shelf(s: Shots?, moving: Map<ShareCard.Look, ShareMotion>, chosen: ShareCard.Look?, modifier: Modifier,
                   /** What more a picture has under the hand: on the PC it is dragged out of the window. */
                   each: (ShareCard.Look) -> Modifier = { Modifier }, pick: (ShareCard.Look) -> Unit) {
    val look = LocalLook.current
    // (one clock: the same lines take the same time on each)
    val clock = filmClock(moving, moving.values.firstOrNull()?.frames)
    BoxWithConstraints(modifier) {
        if (s == null) return@BoxWithConstraints
        val laid = SharePlaces.of(maxWidth.value - 2 * SIDE, maxHeight.value - 2 * EDGE, s.plans.map { it.h / ShareCard.W.toFloat() })
        val scroll = rememberScrollState()
        Box(Modifier.fillMaxSize().softEdges(scroll).verticalScroll(scroll)) {
            Box(Modifier.fillMaxWidth().height((laid.h + 2 * EDGE).dp.coerceAtLeast(this@BoxWithConstraints.maxHeight)))
            for ((i, p) in s.plans.withIndex()) {
                val b = laid.at[i]
                val on = p.look == chosen
                val name = nameOf(p.look)
                Box(Modifier.offset((SIDE + b.l - RING).dp, (EDGE + b.t - RING).dp).size((b.w + 2 * RING).dp, (b.h + 2 * RING).dp)
                    .then(each(p.look)).testTag("$TAG_SHARE_SHOT:${p.look.name.lowercase()}").pressable(Press.ROW, { pick(p.look) }).semantics { contentDescription = name; selected = on }
                    .then(if (on) Modifier.border(2.5.dp, look.accent, RoundedCornerShape((CORNER + RING).dp)) else Modifier).padding(RING.dp)) {
                    Face(s, p, moving[p.look], on) { clock.intValue }
                }
            }
            // (on the ring's corner, off the picture's words)
            laid.at.getOrNull(s.plans.indexOfFirst { it.look == chosen })?.let { b ->
                Icon(BIcon.CHECK, Color.White, Modifier.offset((SIDE + b.r + OUT - CHECK).dp, (EDGE + b.b + OUT - CHECK).dp).size(CHECK.dp).background(look.accent, SquircleShape), size = 15f)
            }
        }
    }
}

/** The pictures' distance from the shelf's sides and ends, their corners, the chosen one's ring round it, its check and how far that stands out (dp). */
private const val SIDE = 20f
private const val EDGE = 10f
internal const val CORNER = 16f
private const val RING = 5f
private const val CHECK = 26f
private const val OUT = 10f

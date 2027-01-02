package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.view.Surface
import android.view.TextureView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import com.oneuibook.siren.next.art.Clip
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.look.Ambient
import com.oneuibook.siren.next.look.androidCanvas
import com.oneuibook.siren.next.playback.ClipPlayer
import com.oneuibook.siren.next.playback.ClipPlayers
import com.oneuibook.siren.next.playback.VideoClip
import com.oneuibook.siren.next.playback.free
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The Canvas clip on the player's stage (docs/CANVAS_PLAN.md 4): its player, how strongly it shows and its ambient glow.
 * One per player; the stage draws the glow ([CanvasAmbient], its own layer) and the clip ([CanvasClip]), the plateau's
 * card the glow alone ([drawAmbient]). The lyrics preview over it is always white with a strong soft shadow (b65 G3,
 * user "가사 색변경 대신 그걸로"): nothing here reads the picture for an ink.
 *
 * [k] = [shown] (0 until the clip's first picture, then up) × [want] (the user's cover / clip choice); both turn over
 * [SWITCH_MS] with the one ease the cover, the mirror, the card and the lyrics pane follow (b65 G8). The player screen
 * multiplies it by what hides it (lyrics page, sheet, turn, swipe).
 *
 * The glow is read from the clip's file once, off the main thread (0.0.15 frame report B: never back from the screen
 * while it plays), as tiny frames every [FRAME_EVERY_MS]; the frame for where the clip is now becomes the glow, which
 * fades into the next over [GLOW_FADE_MS] at about 30 frames a second.
 */
class ClipShow(private val scope: CoroutineScope, private val players: ClipPlayers) {
    val shown = Animatable(0f)
    val want = Animatable(1f)
    val k: Float get() = shown.value * want.value

    /** The clip being played (null: none), and its glow now and the one it fades from. */
    var clip by mutableStateOf<Clip?>(null)
        private set
    var glow by mutableStateOf<Ambient.Glow?>(null)
        private set
    var glowWas by mutableStateOf<Ambient.Glow?>(null)
        private set
    /** 0 → 1 while [glowWas] fades into [glow]; set at about 30 frames a second. */
    var glowIn by mutableFloatStateOf(1f)
        private set

    /**
     * 2.5.0 S4: the glow the two-column seam band shows ([CanvasSeam]), following [glow] slowly (over [SEAM_FADE_MS]) so the
     * band by the lyrics never flickers with the clip (2.0.1 "정신 없음"); [seamWas] fades into it by [seamIn].
     */
    var seamGlow by mutableStateOf<Ambient.Glow?>(null)
        private set
    var seamWas by mutableStateOf<Ambient.Glow?>(null)
        private set
    var seamIn by mutableFloatStateOf(1f)
        private set
    private var seamJob: Job? = null
    private var seamNext: Ambient.Glow? = null

    /** 2.5.0 S4: the seam's glow moves on to [g]: at once when [now] (the clip's place moved) or none is there, else slowly. */
    private fun follow(g: Ambient.Glow, now: Boolean = false) {
        if (now || seamGlow == null) {
            seamJob?.cancel(); seamJob = null; seamNext = null
            seamWas = g; seamGlow = g; seamIn = 1f
            return
        }
        if (seamJob?.isActive == true) { seamNext = g; return }
        seamWas = seamGlow; seamGlow = g; seamIn = 0f
        seamJob = scope.launch {
            val t0 = android.os.SystemClock.uptimeMillis()
            while (seamIn < 1f) {
                delay(GLOW_STEP_MS)
                seamIn = ((android.os.SystemClock.uptimeMillis() - t0) / SEAM_FADE_MS.toFloat()).coerceIn(0f, 1f)
            }
            seamJob = null
            seamNext?.let { n -> seamNext = null; follow(n) }
        }
    }

    private fun dropSeam() {
        seamJob?.cancel(); seamJob = null; seamNext = null
        seamGlow = null; seamWas = null; seamIn = 1f
    }

    /**
     * b67 N1 (user "넘길때 이건 어케 못하나벼": old clip → cover → new clip at every skip): the last picture of the clip
     * that was showing, held where it was while the next song's clip opens; [fresh] brings the new clip in over it once
     * its first picture is there. With no first picture in [HOLD_MS], or no clip for the new song, the held picture
     * goes to the cover over [SWITCH_MS] instead.
     */
    var held by mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
        private set
    /** The clip [held] is a picture of. */
    var heldClip by mutableStateOf<Clip?>(null)
        private set
    /** The new clip over the held picture: 0 → 1 from its first picture (1 when nothing is held). */
    val fresh = Animatable(1f)
    /** The clip whose place shows now: the playing one, else the held one. */
    val face: Clip? get() = clip ?: heldClip
    /** A song's own video shows its own pictures, not the still it comes in with or left behind. */
    val filmOn: Boolean get() = clip is VideoClip && held == null && k > 0.5f
    private var holdJob: Job? = null
    /** For the tests: how many song changes held the last picture. */
    var holds = 0
        private set

    /**
     * b67 N2/N3: the stills of the clips about to play (the shown song's and the next ones'), read off the main thread
     * by [prime]: a song's clip is on the stage, and coming in on a pull, the moment the song is, its player opening
     * under it. (In place of a second open player: no second decoder, nothing more to stop when the app goes behind.)
     */
    private val stills = androidx.compose.runtime.mutableStateMapOf<File, androidx.compose.ui.graphics.ImageBitmap>()
    private var priming: Job? = null
    /** For the tests: reads a still (null: none). */
    internal var readStill: (File) -> androidx.compose.ui.graphics.ImageBitmap? = { f ->
        android.graphics.BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap()
    }

    private fun firstOf(c: Clip) = c.picture()?.asImageBitmap() ?: c.still?.let(readStill)

    /** The still of [c], when it is read. */
    fun still(c: Clip?): androidx.compose.ui.graphics.ImageBitmap? = c?.let { stills[it.file] }

    /** Reads the stills of [want] (the shown song's clip and the next ones'); the others are let go. */
    fun prime(want: List<Clip>) {
        val files = want.map { it.file }.toSet()
        stills.keys.retainAll(files)
        val todo = want.filter { it.file !in stills }
        if (todo.isEmpty()) return
        priming?.cancel()
        priming = scope.launch {
            for (c in todo) {
                val pic = withContext(Dispatchers.IO) { runCatching { firstOf(c) }.getOrNull()?.also { if (c !is VideoClip) frameOf(c, it) } } ?: continue
                stills[c.file] = pic
            }
        }
    }

    /** 3.9.1: counts the clip's pictures while [beats] (its top's blur is drawn from them, [TopBlur]). */
    var beat by androidx.compose.runtime.mutableIntStateOf(0)
        internal set
    internal var beats = false
    /** Whether the mirror round a moving cover follows its pictures ([clipMirror]); null: none is seen now. Asked with each picture, for the frame record. */
    internal var mirrored: (() -> Boolean?)? = null
    /** How much of a moving cover's own mirror stands there, its strength aside ([LiveMirror]); null: none follows the clip. */
    internal var mirrorShare by mutableStateOf<(() -> Float)?>(null)
    /** What is left of the cover's still sheet under that: nothing once it is whole, and all of it until it nearly is, so what is behind them never shows through. */
    internal val sheetK: Float get() { val t = (((mirrorShare?.invoke() ?: 0f) - 0.7f) / 0.3f).coerceIn(0f, 1f); return 1f - t * t * (3f - 2f * t) }

    var view: TextureView? = null
    /** The clip's last picture from its view (the tests give their own). */
    internal var grab: () -> Bitmap? = { view?.takeIf { it.isAvailable }?.bitmap }
    private var player: ClipPlayer? = null
    private var surface: Surface? = null
    private var texture: SurfaceTexture? = null
    private var playing = false
    /** Nothing of the clip can be seen ([hide]). */
    private var hidden = false
    private var lastCover = false
    private var away: Job? = null
    private var reader: Job? = null
    private var frames: List<IntArray>? = null
    private var frameH = 0
    private var frameAt = -1
    /** The stage (px) and the clip's place in it (px, the stage's own corner at 0,0), for the glow. */
    private var stageW = 0f
    private var stageH = 0f
    private val fit = android.graphics.RectF()
    /** For the tests: the clip's player is open now; how many frames were read from the file. */
    val open: Boolean get() = player != null
    var framesRead = 0
        private set

    /**
     * What should play: [c] while [active] (the player open, the app in front, not saving power), playing with the
     * song. [away]: not active only because the app is behind another one (b65 G4, back from the recent apps): the
     * clip and its paused player are kept up to [AWAY_KEEP_MS], so on the way back the clip is just there, no cover
     * between.
     */
    fun set(c: Clip?, active: Boolean, playing: Boolean, cover: Boolean, away: Boolean = false,
            /**
             * b68 item 5 J1: the song came by a completed slide, its face (its clip's first picture, or its cover) already
             * standing on the screen: the old clip is not held, the new one starts from what slid in.
             */
            slid: Boolean = false) {
        // (a song's own video is let go at once with the app off the screen: nothing of it is fetched or decoded there)
        val keep = !active && away && c != null && c.file == clip?.file && c !is VideoClip
        val f = if (active || keep) c else null
        if (keep) {
            if (this.away == null) this.away = scope.launch { delay(AWAY_KEEP_MS); this@ClipShow.away = null; drop() }
        } else {
            this.away?.cancel(); this.away = null
        }
        // (a video's last picture stands where it was, [left], for the same song alone)
        if (rests && c?.file != heldClip?.file) { rests = false; letGoHeld(); snapNow(shown, 0f) }
        if (f == null && c != null && c.file == clip?.file && c is VideoClip) { left(); return }
        if (f?.file != clip?.file) {
            rests = false
            // (b67 N1: a clip showing whole, the next song's clip or none: its last picture stays until the next one is
            // there; a clip hidden, behind, or turning to the cover picked for the new song goes as before)
            val old = clip
            // (b67 N2/N3: the new clip's still, when it is read: the new song's clip is there at once, with its title)
            val first = if (f != null && active && !cover) stills[f.file] else null
            // (b68 J1, user "캔버스 전환 프레임 튀는거 여전함": after a slide the new song's face has already come in, so
            // the old clip's last picture is never brought back over it; b67 N1 only for changes without a slide)
            val pic = if (!slid && first == null && old != null && active && shown.value > 0.5f && want.value > 0.5f && !cover) lastOf(old) else null
            drop(keepLook = pic != null || (first != null && old != null))
            clip = f
            lastCover = cover
            // (b68 J2: the values change at once, not a frame later in a launched coroutine)
            snapNow(want, if (cover) 0f else 1f)
            ClipTrace.change(f?.file?.nameWithoutExtension, when { first != null -> "still"; pic != null -> "old clip held"; f == null -> "no clip"; else -> "cover" }, slid)
            if (first != null) {
                holds++
                held = first; heldClip = f
                snapNow(fresh, 0f); snapNow(shown, 1f)
            } else if (pic != null) {
                holds++
                held = pic; heldClip = old
                if (f != null) snapNow(fresh, 0f)
                holdJob = scope.launch {
                    if (f != null) delay(HOLD_MS)
                    // (no new clip, or none in time: the held picture goes to the cover, as a clip-less song's)
                    shown.animateTo(0f, tween(SWITCH_MS, easing = PlayerMotion.EASE))
                    letGoHeld()
                }
            }
            if (f != null) read(f)
            openIfReady()
        } else if (cover != lastCover) {
            lastCover = cover
            scope.launch {
                want.animateTo(if (cover) 0f else 1f, tween(SWITCH_MS, easing = PlayerMotion.EASE))
                playNow()
            }
        }
        this.playing = playing && !keep
        playNow()
    }

    /**
     * 12-25 (battery): [on]: what is over the clip hides all of it (the lyrics page, the whole sheet). It waits there on its
     * picture, as it does under the cover picked for its song, and goes on from it as soon as something of it shows: until
     * then a video was played that nobody saw.
     */
    fun hide(on: Boolean) {
        if (on == hidden) return
        hidden = on
        playNow()
    }

    /** Plays with the song, while something of the clip can be seen. (Its first picture comes also when paused, [ClipPlayer].) */
    private fun playNow() { player?.play(plays()) }
    private fun plays() = playing && !hidden && !(lastCover && want.value <= 0f)

    /**
     * Lets the clip go: its player, its view's surface, its frames and its glow. [keepLook]: its look stays, how strongly
     * it shows and its glow, for the held picture (b67 N1); the next clip's glow fades in from it.
     */
    private fun drop(keepLook: Boolean = false) {
        player?.release(); player = null
        players.free(surface); surface = null; texture = null
        reader?.cancel(); reader = null
        stillJob?.cancel(); stillJob = null
        frames = null; frameAt = -1
        clip = null
        holdJob?.cancel(); holdJob = null
        if (keepLook) return
        letGoHeld()
        glow = null; glowWas = null; glowIn = 1f
        dropSeam()
        snapNow(shown, 0f)
    }

    /** The picture of [c] on the screen now: its player's last one, or while that has not come its first ([held]). */
    private fun lastOf(c: Clip): androidx.compose.ui.graphics.ImageBitmap? {
        if (c is VideoClip) held?.let { if (heldClip?.file == c.file && fresh.value < 0.5f) return it }
        return runCatching { grab() }.getOrNull()?.asImageBitmap()
    }

    /**
     * The app left the screen, or the screen went off (at that moment, whatever is drawn after), or the cover's place is hidden: a
     * song's own video stops, its decoder and what it fetches let go. Its last picture stands there until it goes on.
     */
    fun left() {
        val c = clip as? VideoClip ?: return
        val pic = if (shown.value > 0.5f) lastOf(c) else null
        drop(keepLook = pic != null)
        if (pic == null) return
        stills[c.file] = pic
        held = pic; heldClip = c; rests = true
    }

    /** [held] is a video's last picture with nothing playing under it ([left]). */
    private var rests = false

    /** The clip's picture now (b68 X1: what the long press sends to the album side), or null. */
    fun snapshot(): androidx.compose.ui.graphics.ImageBitmap? {
        // (3.3.0 E4: a still-only clip's picture is the one shown)
        if (clip?.stillOnly == true) return held
        // (a clip still standing as its first picture, its own frames not there yet: that picture; the view was read, empty)
        held?.let { if (heldClip?.file == clip?.file && fresh.value < 0.5f) return it }
        return runCatching { sharp() ?: grab() }.getOrNull()?.asImageBitmap()
    }

    /** 2.0.1 R4: the view's picture read at the clip file's own size (it was read at the view's and drawn back soft). */
    private fun sharp(): Bitmap? {
        val v = view?.takeIf { it.isAvailable } ?: return null
        val c = clip ?: return null
        if (c.w <= 0 || c.h <= 0 || c is VideoClip) return null
        return v.getBitmap(c.w, c.h)
    }

    /** Snaps [a] to [v] now, in this call (the snap does not wait when nothing else is moving it). */
    private fun snapNow(a: Animatable<Float, *>, v: Float) {
        scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { a.snapTo(v) }
    }

    private fun letGoHeld() {
        held = null; heldClip = null
        snapNow(fresh, 1f)
        if (clip == null) { glow = null; glowWas = null; glowIn = 1f; dropSeam() }
    }

    /** Reads the clip's tiny frames once, off the main thread. */
    private fun read(c: Clip) {
        // (a song's own video has no glow: its mirror goes round it, and follows it, [VideoMirror])
        if (c is VideoClip) return
        val fh = frameH(c)
        // (3.6.0 item 4: while its frames are read, the glow is the one its still makes (the glow it came in with, [StillFace]),
        // so it is round the clip from its first frame and fades into the frames' own; it was none until they were read)
        val seed = stills[c.file]?.let { frameOf(c, it) }
        if (seed != null) { frames = listOf(seed); frameH = fh; frameAt = -1 }
        reader = scope.launch {
            val seeding = if (seed != null) launch { glowOn() } else null
            val got = withContext(Dispatchers.IO) { if (c.stillOnly) stillFrames(c.file, FRAME_W, fh) else players.frames(c.file, FRAME_EVERY_MS, FRAME_W, fh) }
            seeding?.cancel()
            if (clip?.file != c.file) return@launch
            framesRead++
            // (b84, user 12-12 "앰비언트 모든 화면에서 실시간 제거하고 걍 평균값 블러 하나만 띄우기": the frames averaged into one,
            // so the glow is made once for the clip and only moves with it, never with its colours; none read: its still's)
            frames = got?.let { Ambient.average(it) }?.let { listOf(it) } ?: seed?.let { listOf(it) }; frameH = fh; frameAt = -1
            // (user 12-12 "커버도 걍 평균값 벹어": the plateau and the bar take that still's colours too, its bands left out)
            if (!c.onCover) frames?.firstOrNull()?.let { avg ->
                val cut = c.cut
                val top = cut?.let { (it.top * fh / c.h.toFloat()).toInt() } ?: 0
                val bottom = cut?.let { fh - (it.bottom * fh / c.h.toFloat()).toInt() } ?: fh
                com.oneuibook.siren.next.art.CoverPalette.ofFrame(avg, FRAME_W, fh, top, bottom)?.let { com.oneuibook.siren.next.art.ClipColors.put(c.file, it) }
            }
            // (the glow follows the clip's own place in its loop, and the clip's place on the stage as it moves, 0.0.16
            // C2: never a glow made for where the clip was, stretched over where it is)
            glowOn()
        }
    }

    /** Something the glow is made from has changed ([place]). */
    private val changed = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)

    /**
     * Makes the glow, and again whenever something it is made from changes, at most every [GLOW_STEP_MS]. (12-25, battery: it
     * was looked at 30 times a second as long as there was a clip, also paused; since b84 the clip's own time changes nothing.)
     */
    private suspend fun glowOn() {
        while (true) {
            val up = tick()
            delay(GLOW_STEP_MS)
            if (up) changed.receive()
        }
    }

    /**
     * The stage is [w] × [h] px with the clip's picture at [l],[t],[r],[b] in it; [cutT] / [cutB]: the share of the file's
     * height above and under that picture, cut away (b68 B2': a banded clip on a main screen; its glow is read from its
     * picture alone, not from the black bands). [strength]: the glow's (12-08 앰비언트 강도: a new one is drawn at once, as a move is).
     */
    fun place(w: Float, h: Float, l: Float, t: Float, r: Float, b: Float, cutT: Float = 0f, cutB: Float = 0f,
              strength: Float = com.oneuibook.siren.next.settings.CanvasLook.strength) {
        if (w == stageW && h == stageH && fit.left == l && fit.top == t && fit.right == r && fit.bottom == b && cutT == this.cutT && cutB == this.cutB &&
            strength == this.strength) return
        stageW = w; stageH = h; fit.set(l, t, r, b)
        this.cutT = cutT; this.cutB = cutB; this.strength = strength
        moved = true
        changed.trySend(Unit)
    }

    private var cutT = 0f
    private var cutB = 0f

    private var moved = false
    /** The glow's strength the last glow was made with (settings, [com.oneuibook.siren.next.settings.CanvasLook]). */
    private var strength = com.oneuibook.siren.next.settings.CanvasLook.strength

    /** The glow as it should be now; false: not to be made yet (the clip has not shown, or its place is not known). */
    private suspend fun tick(): Boolean {
        val fs = frames ?: return true
        if (stageW <= 0f || stageH <= 0f || fit.width() <= 0f || shown.targetValue <= 0f) return false
        val at = (((player?.positionMs ?: 0L) / FRAME_EVERY_MS) % fs.size).toInt()
        val newFrame = at != frameAt
        val st = strength
        if (!newFrame && !moved) return true
        frameAt = at
        moved = false
        val sw = stageW; val sh = stageH; val l = fit.left; val t = fit.top; val r = fit.right; val b = fit.bottom
        val (px, fh) = picRows(fs[at], frameH, cutT, cutB)
        val g = withContext(Dispatchers.Default) { Ambient.make(px, FRAME_W, fh, sw, sh, l, t, r, b, st) }
        // (moved only: the same frame where the clip is now, at once, no fade)
        if (!newFrame) { if (glowIn >= 1f) { glowWas = g; glow = g }; follow(g, now = true); return true }
        glowWas = glow ?: g
        glow = g
        follow(g)
        // (about 30 frames a second: the glow's fade asks for no more of the screen than that)
        // (12-08 색 응답 속도: the fade's length is the user's; the next colour is read once this one is in)
        val fade = com.oneuibook.siren.next.settings.CanvasLook.fadeMs
        val t0 = android.os.SystemClock.uptimeMillis()
        glowIn = 0f
        while (glowIn < 1f) {
            delay(GLOW_STEP_MS)
            glowIn = ((android.os.SystemClock.uptimeMillis() - t0) / fade.toFloat()).coerceIn(0f, 1f)
        }
        return true
    }

    fun surfaceReady(st: SurfaceTexture) {
        if (st === texture) return
        val old = surface
        texture = st
        val s = Surface(st)
        surface = s
        // (b65 G4: the view came back, its player still open and paused where it was: it draws into the new surface,
        // no second opening, no fade from the cover)
        val p = player
        if (p != null) p.attach(s) else openIfReady()
        players.free(old)
    }

    /**
     * A view's surface went: the player keeps its place and draws nowhere until [surfaceReady]. [st] is let go here, after the
     * player that drew into it ([ClipPlayers.free]); it may have been let go just before ([drop]) and still be on its way out.
     */
    fun surfaceGone(st: SurfaceTexture) {
        if (st !== texture) return players.free(null, st)
        player?.attach(null)
        players.free(surface, st); surface = null; texture = null
    }

    /** The player screen left: everything let go. */
    fun dispose() {
        away?.cancel(); away = null
        drop()
    }

    private fun openIfReady() {
        val c = clip ?: return
        if (c.stillOnly) { showStill(c); return }
        val by = c.players ?: players
        if (player != null || (by.needsSurface && surface == null)) return
        val p = by.make()
        player = p
        p.open(c.file, surface) {
            if (player !== p) return@open
            ClipTrace.first(c.file.nameWithoutExtension, p.positionMs)
            if (c is VideoClip) c.there()
            holdJob?.cancel(); holdJob = null
            scope.launch {
                // (b67 N1: over the held picture the new clip comes in; the held one goes once it is whole)
                launch { shown.animateTo(1f, tween(SWITCH_MS, easing = PlayerMotion.EASE)) }
                if (held != null) fresh.animateTo(1f, tween(SWITCH_MS, easing = PlayerMotion.EASE)) else fresh.snapTo(1f)
                if (clip?.file == c.file) { held = null; heldClip = null }
            }
        }
        p.play(plays())
    }

    /**
     * 3.3.0 E4 (docs/COVER_EDIT_PLAN.md 3, user card 12-20 01:41 KST "B. 모양 그대로도"): a still-only clip (the user's tall
     * cover photo) opens no player: its picture is held where a clip's last picture would be, for good, and comes in as a
     * clip's first picture does (over what was held, or from the cover).
     */
    private fun showStill(c: Clip) {
        val have = stills[c.file]
        if (have == null) {
            if (stillJob?.isActive == true) return
            stillJob = scope.launch {
                val pic = withContext(Dispatchers.IO) { c.still?.let { f -> runCatching { readStill(f) }.getOrNull()?.also { frameOf(c, it) } } } ?: return@launch
                if (clip?.file != c.file) return@launch
                stills[c.file] = pic
                showStill(c)
            }
            return
        }
        holdJob?.cancel(); holdJob = null
        val over = held != null && heldClip?.file != c.file
        ClipTrace.first(c.file.nameWithoutExtension, 0L)
        held = have; heldClip = c
        scope.launch {
            if (over || shown.value < 1f) {
                // (in over what was there, as a clip's first picture comes in)
                if (shown.value < 1f) launch { shown.animateTo(1f, tween(SWITCH_MS, easing = PlayerMotion.EASE)) }
            }
            fresh.snapTo(1f)
        }
    }

    private var stillJob: Job? = null

    /** 3.6.0 item 4: the tiny frames of still pictures (a clip's still, the leaving face's picture), made once each. */
    private val stillPx = java.util.WeakHashMap<androidx.compose.ui.graphics.ImageBitmap, IntArray>()

    /**
     * The [FRAME_W] × [frameH] frame of [pic], a picture of [c] (its still, or the picture of it that leaves), as a clip's
     * frames are read: what its glow is made of ([stillGlow]).
     */
    fun frameOf(c: Clip, pic: androidx.compose.ui.graphics.ImageBitmap): IntArray {
        synchronized(stillPx) { stillPx[pic]?.let { return it } }
        val fh = frameH(c)
        val small = Bitmap.createScaledBitmap(pic.asAndroidBitmap(), FRAME_W, fh, true)
        val px = IntArray(FRAME_W * fh)
        small.getPixels(px, 0, FRAME_W, 0, 0, FRAME_W, fh)
        synchronized(stillPx) { stillPx[pic] = px }
        return px
    }

    /**
     * 3.6.0 item 4: the glow [pic] (a picture of [c]) makes over a [sw] × [sh] stage with it at [l],[t],[r],[b] (px), [cutT] /
     * [cutB] of its height cut away: the one a clip makes standing there ([tick]), from that one picture.
     */
    fun stillGlow(c: Clip, pic: androidx.compose.ui.graphics.ImageBitmap, sw: Float, sh: Float, l: Float, t: Float, r: Float, b: Float,
                  cutT: Float, cutB: Float): Ambient.Glow {
        val (px, fh) = picRows(frameOf(c, pic), frameH(c), cutT, cutB)
        return Ambient.make(px, FRAME_W, fh, sw, sh, l, t, r, b, com.oneuibook.siren.next.settings.CanvasLook.strength)
    }

    companion object {
        /** The tiny frames' height for [c] (FRAME_W wide, its shape). */
        internal fun frameH(c: Clip): Int = (FRAME_W * c.h / c.w.toFloat()).toInt().coerceIn(4, 96)

        /** 3.3.0 E4: a still picture's one tiny frame ([w] × [h], ARGB) for its glow, as a clip's frames are read. */
        internal fun stillFrames(f: File, w: Int, h: Int): List<IntArray>? = runCatching {
            val b = android.graphics.BitmapFactory.decodeFile(f.absolutePath) ?: return@runCatching null
            val small = Bitmap.createScaledBitmap(b, w, h, true)
            val px = IntArray(w * h)
            small.getPixels(px, 0, w, 0, 0, w, h)
            listOf(px)
        }.getOrNull()

        /**
         * b68 B2': a tiny frame's rows inside its picture, [cutT] / [cutB] of its height cut away above and under (rounded
         * inwards, so no band row is read); the frame itself when nothing is cut.
         */
        internal fun picRows(px: IntArray, fh: Int, cutT: Float, cutB: Float): Pair<IntArray, Int> {
            if (cutT <= 0f && cutB <= 0f) return px to fh
            val a = kotlin.math.ceil(cutT * fh).toInt().coerceIn(0, fh - 1)
            val z = (fh - kotlin.math.ceil(cutB * fh).toInt()).coerceIn(a + 1, fh)
            return px.copyOfRange(a * FRAME_W, z * FRAME_W) to (z - a)
        }

        /** The clip's coming in and the cover / clip choice: one length, one ease (b65 G8). */
        const val SWITCH_MS = 400
        const val SHOW_MS = SWITCH_MS
        const val FRAME_W = 18
        const val FRAME_EVERY_MS = 500L
        /** b67 N4: one glow into the next over the one switch time (the lyrics pane beside the stage takes it too). */
        const val GLOW_FADE_MS = SWITCH_MS.toLong()
        const val GLOW_STEP_MS = 33L
        /** 2.5.0 S4: the two-column seam band's glow follows the clip's over this long. */
        const val SEAM_FADE_MS = 2000L
        /** How long the last clip's picture waits for the next one's first (b67 N1). */
        const val HOLD_MS = 600L
        /** How long the clip waits, paused, while the app is behind another one (b65 G4). */
        const val AWAY_KEEP_MS = 30_000L
    }
}

/**
 * b68 item 5 J6: one line per song change of the clip for the self test's `canvas:` line: what came in (its clip's
 * first picture, its cover, the old clip held), whether a slide brought it, what the first frame after the change drew,
 * and how long until the new clip's first picture, at which place of the clip.
 */
object ClipTrace {
    const val KEEP = 10
    private class Change(val key: String?, val face: String, val slid: Boolean, val at: Long) {
        @Volatile var drew: String? = null
        @Volatile var firstMs = -1L
        @Volatile var firstPos = -1L
    }
    private val changes = ArrayDeque<Change>()
    /** What the player screen drew on the frame the song changed, before the clip had changed (see PlayerScreen). */
    @Volatile private var drewEarly: String? = null

    @Synchronized fun drewOnChange(what: String) { drewEarly = what }

    /**
     * b68 D7: how the stage changed for each song: "slide", "dissolve", "cross-fade", or "plain (why)"; 2.8.0 also the
     * chosen style's key (fade, push, zoom, iris, wipe), " (button)" after a ⏭ ⏮ press's.
     */
    private val paths = ArrayDeque<String>()

    @Synchronized fun path(song: String?, p: String) {
        paths.addLast("${song ?: "-"}: $p")
        while (paths.size > KEEP) paths.removeFirst()
    }

    @Synchronized fun paths(): List<String> = paths.toList()

    @Synchronized fun change(key: String?, face: String, slid: Boolean) {
        val c = Change(key, face, slid, android.os.SystemClock.elapsedRealtime())
        c.drew = drewEarly ?: face
        drewEarly = null
        changes.addLast(c)
        while (changes.size > KEEP) changes.removeFirst()
    }

    @Synchronized fun first(key: String, posMs: Long) {
        val c = changes.lastOrNull()?.takeIf { it.key == key && it.firstMs < 0 } ?: return
        c.firstMs = android.os.SystemClock.elapsedRealtime() - c.at
        c.firstPos = posMs
    }

    @Synchronized fun lines(): List<String> = changes.map { c ->
        "${c.key ?: "-"}: ${if (c.slid) "slide" else "no slide"}, came in as ${c.face}, first frame ${c.drew}, clip's first picture " +
            (if (c.firstMs < 0) "-" else "${c.firstMs} ms at ${c.firstPos} ms")
    }

    /** b68 X5: what the last long press sent to the album side: the clip's picture, or the cover. */
    @Volatile var lastFlip: String? = null
        private set

    @Synchronized fun flip(face: String) {
        lastFlip = face
        flipFrames = 0; flipCover = 0; flipJumps = 0; flipLastK = -1f; flipOpen = true; flipLastFk = -1f; flipStep = 0f
    }

    // (2.0.1 R6: the last long-press turn, there and back: frames drawn, frames that showed the cover with the clip's
    // picture turning, and one-frame jumps of the clip round the slab)
    private var flipFrames = 0
    private var flipCover = 0
    private var flipJumps = 0
    private var flipLastK = -1f
    private var flipOpen = false
    // (3.7.2: the turn's largest step between two frames, 0..1 of the half turn; the first turn's first frame jumped 0.26)
    private var flipLastFk = -1f
    private var flipStep = 0f

    /** How strongly the player last drew the clip (0 none, 1 whole), for the self test and the behaviour checks (2.5.0 round CA1). */
    @Volatile var shownK = 0f
        private set

    /** One frame of the turn: [face] the clip's picture turns, what filled the cover's place, the clip's strength round it; [done] it is back flat. */
    @Synchronized fun flipFrame(face: Boolean, region: FlipFrame.Region, clipK: Float, done: Boolean, fk: Float = -1f) {
        shownK = clipK
        if (!flipOpen) return
        flipFrames++
        if (fk >= 0f) { if (flipLastFk >= 0f) flipStep = maxOf(flipStep, kotlin.math.abs(fk - flipLastFk)); flipLastFk = fk }
        if (face && region == FlipFrame.Region.COVER) flipCover++
        if (flipLastK >= 0f && kotlin.math.abs(clipK - flipLastK) >= 0.25f) flipJumps++
        flipLastK = clipK
        if (done && flipFrames > 1) flipOpen = false
    }

    @Synchronized fun flipLine(): String? = if (lastFlip == null) null else
        "flip: face = $lastFlip, frames $flipFrames, cover frames $flipCover, one-frame jumps $flipJumps" +
            (if (flipLastFk >= 0f) ", largest turn step ${Math.round(flipStep * 100f)} %" else "") + (if (flipOpen) " (turned, not back yet)" else "")

    /** 3.7.2: the last turn's largest step between two drawn frames (0..1 of the half turn). */
    @Synchronized fun flipLargestStep(): Float = flipStep

    /** 2.0.1 D11: the last dissolve: how much the leaving stage covered on its first frame, the share wiped at 25 / 50 / 75 %. */
    @Volatile var lastDissolve: String? = null
        private set

    fun dissolved(line: String) { lastDissolve = line }

    @Synchronized fun clear() { changes.clear(); paths.clear(); drewEarly = null; lastFlip = null; lastDissolve = null }
}

@Composable
fun rememberClipShow(players: ClipPlayers): ClipShow {
    val scope = rememberCoroutineScope()
    val s = remember(players) { ClipShow(scope, players) }
    DisposableEffect(s) { onDispose { s.dispose() } }
    return s
}

/**
 * The glow over [stage] (px, this canvas), [k] strong: the last glow fading into the new one. Also the plateau card's
 * ground while the clip shows (it stands in for the mirror there).
 */
fun DrawScope.drawAmbient(show: ClipShow, stage: android.graphics.RectF, k: Float) {
    if (k <= 0.004f) return
    val g = show.glow ?: return
    val was = show.glowWas
    val t = show.glowIn
    val ft = com.oneuibook.siren.next.ci.FrameStats.begin("canvas.ambient")
    drawIntoCanvas { cv ->
        val c = cv.androidCanvas
        if (was != null && was !== g && t < 1f) paintGlow(c, was, stage, k)
        paintGlow(c, g, stage, k * (if (was != null && was !== g) t else 1f))
    }
    com.oneuibook.siren.next.ci.FrameStats.end("canvas.ambient", ft)
}

private val glowPaint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG or android.graphics.Paint.DITHER_FLAG)
private val glowBitmaps = java.util.WeakHashMap<Ambient.Glow, Bitmap>()

internal fun paintGlow(c: android.graphics.Canvas, g: Ambient.Glow, stage: android.graphics.RectF, a: Float) {
    if (a <= 0.004f) return
    val b = glowBitmaps.getOrPut(g) { Bitmap.createBitmap(g.px, g.w, g.h, Bitmap.Config.ARGB_8888) }
    glowPaint.alpha = (255f * a.coerceIn(0f, 1f)).toInt()
    c.drawBitmap(b, null, stage, glowPaint)
}

/**
 * The glow over [stage] (dp, this box's coordinates) in a layer of its own (frame report B: its fade redraws it alone),
 * [k] read while drawing. Drawn right over the stage's ground, under everything else of the stage.
 */
@Composable
fun CanvasAmbient(show: ClipShow, stage: LBox, fit: LBox, k: () -> Float, owns: Boolean = true,
                  crop: com.oneuibook.siren.next.layout.CanvasFit.Placed? = null) {
    if (show.face == null) return
    val d = LocalDensity.current.density
    val fileH = crop?.file?.h ?: 0f
    val cutT = if (crop != null && crop.cropped && fileH > 0f) (crop.pic.t - crop.file.t) / fileH else 0f
    val cutB = if (crop != null && crop.cropped && fileH > 0f) (crop.file.b - crop.pic.b) / fileH else 0f
    // (one place sets the glow's geometry; another draw of the same glow only draws it)
    val strength = com.oneuibook.siren.next.settings.CanvasLook.strength
    if (owns) SideEffect { show.place(stage.w * d, stage.h * d, (fit.l - stage.l) * d, (fit.t - stage.t) * d, (fit.r - stage.l) * d, (fit.b - stage.t) * d, cutT, cutB, strength) }
    val stageR = remember { android.graphics.RectF() }
    Canvas(Modifier.place(stage).graphicsLayer { }) {
        stageR.set(0f, 0f, size.width, size.height)
        if (!com.oneuibook.siren.next.look.Trial.NO_CANVAS.now) drawAmbient(show, stageR, k())
    }
}

/**
 * The clip at [fit] (dp, this box's coordinates), [k] strong (read while drawing). A TextureView in the stage's own box,
 * so the pane's scale, the cover's fade, a song change's slide and the two-column clip and melt apply to it as to the
 * cover (a SurfaceView would float apart, 4.1).
 */
@Composable
fun CanvasClip(show: ClipShow, fit: LBox, k: () -> Float, stage: LBox? = null, pane: LBox? = null,
               /** The whole file's box: past [fit] above and below when its baked bands are cut away (b68 B2'). */
               file: LBox = fit,
               /** The side, foot and top soft bands' widths (dp, [com.oneuibook.siren.next.layout.CanvasFit.Placed]). */
               soft: Float = com.oneuibook.siren.next.layout.CanvasFit.SOFT * minOf(fit.w, fit.h), foot: Float = soft, top: Float = soft,
               /** False: no glow round it, the clip's edges fade into what is under it (2.5.0 round CA1; since 2.8.2 no window asks for that). */
               glow: Boolean = true,
               /** 2.5.2 M4: a moving cover's corner radius (dp; 0 square corners), clipped to it with no soft edges; -1: a clip. */
               round: Float = -1f,
               /** What lies under the clip and shows it too (its mirror, [clipMirror]): called with what draws its picture, the corner at [fit]'s. */
               under: (@Composable (DrawScope.() -> Unit) -> Unit)? = null) {
    if (show.face == null) return
    @Suppress("NAME_SHADOWING") val k = remember(k) { { if (com.oneuibook.siren.next.look.Trial.NO_CANVAS.now) 0f else k() } }
    val cropped = file.t < fit.t - 0.01f || file.b > fit.b + 0.01f || file.l < fit.l - 0.01f || file.r > fit.r + 0.01f || round >= 0f
    // (b68 B2': the file laid round its picture, the bands outside the picture's box and clipped off; 3.7.2: and its sides,
    // a clip grown to a divider line, CanvasFit.toLines)
    val inner = LBox(file.l - fit.l, file.t - fit.t, file.l - fit.l + file.w, file.t - fit.t + file.h)
    val fading = !glow && stage != null && round < 0f
    fun Modifier.clipped() = (if (round > 0f) this.clip(androidx.compose.foundation.shape.RoundedCornerShape(androidx.compose.ui.unit.Dp(round))) else if (cropped) this.clipToBounds() else this)
        .then(if (fading) Modifier.fadeEdges(fit, stage!!, soft, foot, top) else Modifier)
    val c = show.clip
    // (3.9.1: the live picture a second time, for the blur over its top, [TopBlur], or a video's mirror; recorded only where
    // there is one)
    val stripOn = glow && round < 0f && stage != null && pane != null && topBlurK(fit, stage, top) > 0.004f
    val live = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val twice = stripOn || under != null
    fun DrawScope.now() {
        show.held?.let { pic -> pictureAt(pic, inner) }
        if (c != null && !c.stillOnly && !live.isReleased) {
            // (what is drawn here is drawn again with every picture of the clip)
            show.beat
            live.alpha = if (show.held == null) 1f else show.fresh.value.coerceIn(0f, 1f)
            drawLayer(live)
        }
    }
    if (under != null) {
        androidx.compose.runtime.SideEffect { show.beats = true }
        under { now() }
    } else if (round >= 0f) androidx.compose.runtime.SideEffect { show.beats = false }
    // (b67 N1: the last clip's picture, held under the next one until that one is whole)
    show.held?.let { pic ->
        Box(Modifier.placeTop(fit).clipped().graphicsLayer { alpha = k().coerceIn(0f, 1f) }) {
            Canvas(Modifier.placeTop(inner)) {
                whole(pic, androidx.compose.ui.unit.IntOffset.Zero, androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()))
            }
        }
    }
    // (drawn whole until its first picture, when it is still empty: a view never drawn gets no surface to play into;
    // over a held picture it comes in by [ClipShow.fresh], never quite 0 for the same reason; 3.3.0 E4: a still-only clip
    // has no view, its picture is the held one)
    if (c != null && !c.stillOnly) Box(Modifier.placeTop(fit).clipped().graphicsLayer {
        val fr = show.fresh.value
        alpha = if (show.shown.value < 0.001f) 1f else if (fr >= 1f) k().coerceIn(0f, 1f) else (k() * fr).coerceIn(0.004f, 1f)
    }.then(if (twice) Modifier.drawWithContent {
        drawContent()
        show.beat
        live.record { this@drawWithContent.drawContent() }
    } else Modifier)) {
      androidx.compose.runtime.key(c.file) {
        AndroidView(factory = { ctx ->
            TextureView(ctx).apply {
                isOpaque = false
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) = show.surfaceReady(st)
                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean { show.surfaceGone(st); return false }
                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {
                        if (show.beats) show.beat++
                        show.mirrored?.invoke()?.let { com.oneuibook.siren.next.ci.FrameStats.coverPicture(it) }
                    }
                }
                show.view = this
                // (a view made again after its surface went: the clip goes on in the new one)
                surfaceTexture?.let { show.surfaceReady(it) }
            }
        }, modifier = Modifier.placeTop(inner), onRelease = { v -> if (show.view === v) show.view = null })
      }
    }
    // (0.0.16 C3, user "canvas와 테두리 앰비언트 사이 전환이 부드럽게": where the clip's edge meets the glow, the glow is
    // laid over the clip's last [com.oneuibook.siren.next.layout.CanvasFit.SOFT] of its short side, from nothing to whole, so neither sharpness nor light steps there.
    // An edge at the stage's own edge has no seam and no band; redrawn only when the glow changes, never per clip frame.
    // b68 C3: the sides too, where a clip stands whole in the middle of a wide stage with its glow either side)
    if (glow && round < 0f && stage != null && pane != null) {
        CanvasEdges(show, fit, k, stage, pane, soft, foot, top)
        androidx.compose.runtime.SideEffect { show.beats = stripOn }
        if (stripOn) TopBlur(fit, stage, top, k) { now() }
    }
}

/** [pic], a clip's whole file, drawn at [at] (dp, this canvas). */
private fun DrawScope.pictureAt(pic: androidx.compose.ui.graphics.ImageBitmap, at: LBox) = whole(pic,
    androidx.compose.ui.unit.IntOffset((at.l * density).toInt(), (at.t * density).toInt()),
    androidx.compose.ui.unit.IntSize((at.w * density).toInt(), (at.h * density).toInt()))

/**
 * [pic] filling [size] at [at], its middle where its shape is another: a video's still picture is 16:9 whatever the video
 * turns out to be. A clip's own has the clip's shape, to a pixel, and is drawn as it is.
 */
private fun DrawScope.whole(pic: androidx.compose.ui.graphics.ImageBitmap, at: androidx.compose.ui.unit.IntOffset, size: androidx.compose.ui.unit.IntSize) {
    if (size.width <= 0 || size.height <= 0) return
    val k = maxOf(size.width / pic.width.toFloat(), size.height / pic.height.toFloat())
    val w = Math.round(size.width / k).coerceIn(1, pic.width); val h = Math.round(size.height / k).coerceIn(1, pic.height)
    val other = pic.width - w > pic.width * 0.02f || pic.height - h > pic.height * 0.02f
    drawImage(pic, srcOffset = if (other) androidx.compose.ui.unit.IntOffset((pic.width - w) / 2, (pic.height - h) / 2) else androidx.compose.ui.unit.IntOffset.Zero,
        srcSize = if (other) androidx.compose.ui.unit.IntSize(w, h) else androidx.compose.ui.unit.IntSize(pic.width, pic.height),
        dstOffset = at, dstSize = size, filterQuality = androidx.compose.ui.graphics.FilterQuality.Low)
}

/**
 * 3.9.1: how much of the room over a picture's top ([fit] in [stage]) is its own blur ([TopBlur]) and not the glow: all of it
 * where the room is no more than three quarters of the picture's [top] fade (a picture moved down to meet the title,
 * [com.oneuibook.siren.next.layout.ClipPlace.toTitle]: half a fade, and up to 8dp since the line above the title is half way
 * between the lyrics and the title), none where it is as wide as the fade or wider (a wide picture in the
 * middle of its space, a tall cover photo from the cover's top).
 */
internal fun topBlurK(fit: LBox, stage: LBox, top: Float): Float {
    val room = fit.t - stage.t
    if (room <= 0.5f || top <= 0f) return 0f
    return ((1f - room / top) / 0.25f).coerceIn(0f, 1f)
}

/**
 * 3.9.1 (폴드 울트라 cover, HERO at a black picture, 12-22 22:28 KST: the strip under the status bar stood grey over it): the
 * room over a picture's top is the picture's own top, turned up over its edge and blurred, as it is at that moment, and
 * the picture comes out of it over its [top] fade. The glow there is the average of all the clip's pictures (b84), so on a
 * picture darker than most it stood out as a lit strip. [picture] draws the picture, this canvas's corner at [fit]'s.
 */
@Composable
private fun TopBlur(fit: LBox, stage: LBox, top: Float, k: () -> Float, picture: DrawScope.() -> Unit) {
    val room = fit.t - stage.t
    val s = topBlurK(fit, stage, top)
    if (s <= 0.004f) return
    Box(Modifier.placeTop(LBox(fit.l, stage.t, fit.r, fit.t + top)).graphicsLayer {
        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
        alpha = k().coerceIn(0f, 1f) * s
    }.drawWithContent {
        drawContent()
        val stops = SOFT_STOPS.map { (x, a) -> x to androidx.compose.ui.graphics.Color.Black.copy(alpha = 1f - a) }.toTypedArray()
        drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(*stops, startY = room * density, endY = size.height),
            blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
    }) {
        Canvas(Modifier.fillMaxSize().graphicsLayer {
            clip = true
            val r = TOP_BLUR * density
            renderEffect = if (com.oneuibook.siren.next.look.Without.BLUR.now) null else androidx.compose.ui.graphics.BlurEffect(r, r, androidx.compose.ui.graphics.TileMode.Clamp)
        }) {
            val y = room * density
            // (turned up a little inside the picture: its first rows hold what is left of a black band's edge)
            val fold = kotlin.math.ceil(y + TOP_FOLD * density)
            clipRect(top = fold) { translate(0f, y) { picture() } }
            clipRect(bottom = fold) { scale(1f, -1f, Offset(0f, fold)) { translate(0f, y) { picture() } } }
        }
    }
}

/** The blur of the strip over a picture's top (dp). */
private const val TOP_BLUR = 14f
/** How far inside the picture its top is turned up (dp). */
private const val TOP_FOLD = 2f

/**
 * 2.5.0 round CA1: with no glow (the phone-shaped windows), the clip's own edges at [fit] (dp, in [stage]) fade out over the
 * same soft bands the glow had ([band] at the sides, [foot] at the foot, [top] at the top), so it melts into the cover's mirror under it. An
 * edge at the stage's own edge has no band.
 */
internal fun Modifier.fadeEdges(fit: LBox, stage: LBox, band: Float, foot: Float, top: Float = band): Modifier {
    val footOn = fit.b < stage.b - 0.5f
    val leftOn = fit.l > stage.l + 0.5f
    val rightOn = fit.r < stage.r - 0.5f
    val topOn = fit.t > stage.t + 0.5f
    if (!footOn && !leftOn && !rightOn && !topOn) return this
    return this.graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val keep = SOFT_STOPS.map { (x, a) -> x to androidx.compose.ui.graphics.Color.Black.copy(alpha = 1f - a) }.toTypedArray()
        val fromLeft = SOFT_STOPS.map { (x, a) -> x to androidx.compose.ui.graphics.Color.Black.copy(alpha = a) }.toTypedArray()
        val dst = androidx.compose.ui.graphics.BlendMode.DstIn
        if (footOn) {
            val f = foot * density
            drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(*keep, startY = size.height - f, endY = size.height),
                topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - f), size = androidx.compose.ui.geometry.Size(size.width, f), blendMode = dst)
        }
        val b = band * density
        if (topOn) drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(*fromLeft, startY = 0f, endY = top * density),
            size = androidx.compose.ui.geometry.Size(size.width, top * density), blendMode = dst)
        if (leftOn) drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(*fromLeft, startX = 0f, endX = b),
            size = androidx.compose.ui.geometry.Size(b, size.height), blendMode = dst)
        if (rightOn) drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(*keep, startX = size.width - b, endX = size.width),
            topLeft = androidx.compose.ui.geometry.Offset(size.width - b, 0f), size = androidx.compose.ui.geometry.Size(b, size.height), blendMode = dst)
    }
}

/**
 * The clip's soft bands where it meets its glow (0.0.16 C3, b68 B3 / C3), [fit] in [stage]; also over its turning picture
 * (2.0.1 R3), so the slab has the edges the clip has standing.
 */
@Composable
fun CanvasEdges(show: ClipShow, fit: LBox, k: () -> Float, stage: LBox, pane: LBox, band: Float, foot: Float, top: Float = band) {
    if (show.face == null) return
    Edges(fit, k, stage, pane, band, foot, top) { r, a -> drawAmbient(show, r, a) }
}

/** The soft bands at [fit]'s edges inside [stage], each [glow] drawn over [pane] and faded in from the picture. */
@Composable
private fun Edges(fit: LBox, k: () -> Float, stage: LBox, pane: LBox, band: Float, foot: Float, top: Float, glow: DrawScope.(android.graphics.RectF, Float) -> Unit) {
    // (3.9.1: where the picture's own blur is over its top, [TopBlur], the glow's band there gives way to it)
    val own = topBlurK(fit, stage, top)
    for (e in edgeBands(fit, stage, band, foot, top)) {
        if (e.side == Side.TOP && own >= 0.996f) continue
        SoftBand(e.at, pane, if (e.side == Side.TOP) ({ k() * (1f - own) }) else k, e.side, glow, EDGE_PAD)
    }
}

/** One soft band: its box (past the picture's edge by [EDGE_PAD] on its outer side) and which edge it is on. */
internal class EdgeBand(val at: LBox, val side: Side)

/**
 * The soft bands at [fit]'s edges inside [stage] ([band] wide at the sides, [foot] at the foot, [top] at the top); an edge on the
 * stage's own edge has none.
 *  - 3.6.1 (user 12-20 "블러랑 커버 사이 선 보여?"): each band reaches [EDGE_PAD] past the picture's edge, its glow whole
 *    there. The picture's box and the band's are rounded to pixels apart (offset and size each), and the picture's last
 *    row of pixels showed as a light line between the band and the glow. Sideways only where that side has a band.
 *  - 3.6.1 (user 12-20 "위쪽 미러도 있어야할듯"): a picture standing under the stage's top (a user's tall cover photo from
 *    the cover's top, a clip the position setting moved down) melts into the glow above it as at its foot; it had a hard
 *    top edge.
 */
internal fun edgeBands(fit: LBox, stage: LBox, band: Float, foot: Float, top: Float = band): List<EdgeBand> {
    val p = EDGE_PAD
    val leftOn = fit.l > stage.l + 0.5f
    val rightOn = fit.r < stage.r - 0.5f
    val fl = if (leftOn) fit.l - p else fit.l
    val fr = if (rightOn) fit.r + p else fit.r
    val out = ArrayList<EdgeBand>(4)
    if (fit.b < stage.b - 0.5f) out += EdgeBand(LBox(fl, fit.b - foot, fr, fit.b + p), Side.FOOT)
    if (fit.t > stage.t + 0.5f) out += EdgeBand(LBox(fl, fit.t - p, fr, fit.t + top), Side.TOP)
    if (leftOn) out += EdgeBand(LBox(fit.l - p, fit.t, fit.l + band, minOf(fit.b, stage.b)), Side.LEFT)
    if (rightOn) out += EdgeBand(LBox(fit.r - band, fit.t, fit.r + p, minOf(fit.b, stage.b)), Side.RIGHT)
    return out
}

/** 3.6.1: how far (dp) a soft band reaches past the picture's edge, the glow whole there (more than a pixel's rounding). */
internal const val EDGE_PAD = 1.5f

/**
 * 3.6.0 item 4 (user 12-20 "플래토 껐을때 전환효과 이상"): a picture of a clip standing where its clip stands, as the clip
 * stands there: its glow over the stage [pane] under it, the picture at [pc] (its file round its picture, clipped to it),
 * its soft bands over its edges into that glow (CanvasAmbient + CanvasClip + CanvasEdges). One implementation for every
 * place a picture stands in for a clip: a song's still coming in on a slide, the still on the frame a song lands, the
 * leaving face of a cover change and the picture a long press sends to the album side. They were the picture alone, clipped square
 * over the album's flat ground, which the card used to hide.
 *  - [live]: the glow is the playing clip's ([ClipShow.glow], the picture a turn of it); else the one [pic] makes
 *    ([ClipShow.stillGlow]), the glow its clip comes in with.
 *  - [glow] false (a moving cover in the cover's place): no glow; [round] ≥ 0 its corners as the cover's, else its edges
 *    fade into what is under it ([fadeEdges]), as [CanvasClip] has them.
 */
@Composable
fun StillFace(show: ClipShow, c: Clip, pic: androidx.compose.ui.graphics.ImageBitmap, pc: com.oneuibook.siren.next.layout.CanvasFit.Placed,
              pane: LBox, edgeStage: LBox, k: () -> Float, glow: Boolean, round: Float = -1f, live: Boolean = false,
              /** The picture shown [shown] times this size is read from its halves (look/Halves). */
              halves: com.oneuibook.siren.next.look.Halves? = null, shown: () -> Float = { 1f },
              /** What moves over the picture, in its file's place ([SideNow]). */ over: @Composable (Modifier) -> Unit = {}) {
    val d = LocalDensity.current.density
    val fileH = pc.file.h
    val cutT = if (pc.cropped && fileH > 0f) (pc.pic.t - pc.file.t) / fileH else 0f
    val cutB = if (pc.cropped && fileH > 0f) (pc.file.b - pc.pic.b) / fileH else 0f
    val strength = com.oneuibook.siren.next.settings.CanvasLook.strength
    val own = if (!glow || live) null else remember(pic, c.file, pane, pc, d, strength) {
        show.stillGlow(c, pic, pane.w * d, pane.h * d, (pc.pic.l - pane.l) * d, (pc.pic.t - pane.t) * d, (pc.pic.r - pane.l) * d, (pc.pic.b - pane.t) * d, cutT, cutB)
    }
    val paint: DrawScope.(android.graphics.RectF, Float) -> Unit = { r, a ->
        if (live) drawAmbient(show, r, a) else if (own != null) drawIntoCanvas { paintGlow(it.androidCanvas, own, r, a) }
    }
    val stageR = remember { android.graphics.RectF() }
    val halvesR = remember { android.graphics.RectF() }
    if (glow) Canvas(Modifier.place(pane).graphicsLayer { }) {
        stageR.set(0f, 0f, size.width, size.height)
        paint(stageR, k())
    }
    val inner = LBox(pc.file.l - pc.pic.l, pc.file.t - pc.pic.t, pc.file.l - pc.pic.l + pc.file.w, pc.file.t - pc.pic.t + pc.file.h)
    val shape = if (round > 0f) Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(androidx.compose.ui.unit.Dp(round))) else Modifier.clipToBounds()
    Box(Modifier.placeTop(pc.pic).then(shape).then(if (!glow && round < 0f) Modifier.fadeEdges(pc.pic, edgeStage, pc.soft, pc.foot, pc.top) else Modifier)
        .graphicsLayer { alpha = k().coerceIn(0f, 1f) }) {
        Canvas(Modifier.placeTop(inner)) {
            if (halves != null) drawIntoCanvas {
                halvesR.set(0f, 0f, size.width.toInt().toFloat(), size.height.toInt().toFloat())
                halves.draw(it.androidCanvas, pic.asAndroidBitmap(), halvesR, shown())
            } else drawImage(pic, dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()))
        }
        over(Modifier.placeTop(inner))
    }
    if (glow && round < 0f) {
        Edges(pc.pic, k, edgeStage, pane, pc.soft, pc.foot, pc.top, paint)
        TopBlur(pc.pic, edgeStage, pc.top, k) { pictureAt(pic, inner) }
    }
}

/** Which edge of the clip a soft band is on: the glow is whole at that edge. */
internal enum class Side { FOOT, LEFT, RIGHT, TOP }

@Composable
private fun SoftBand(at: LBox, pane: LBox, k: () -> Float, side: Side, glow: DrawScope.(android.graphics.RectF, Float) -> Unit,
                     /** dp of [at] past the picture's edge (at its outer side): the glow whole over it. */
                     pad: Float = 0f) {
    val paneR = remember { android.graphics.RectF() }
    Canvas(Modifier.placeTop(at).graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }) {
        paneR.set((pane.l - at.l) * density, (pane.t - at.t) * density, (pane.r - at.l) * density, (pane.b - at.t) * density)
        glow(paneR, k())
        val stops = when (side) {
            Side.LEFT, Side.TOP -> SOFT_STOPS.map { (x, a) -> x to androidx.compose.ui.graphics.Color.Black.copy(alpha = 1f - a) }
            else -> SOFT_STOPS.map { (x, a) -> x to androidx.compose.ui.graphics.Color.Black.copy(alpha = a) }
        }.toTypedArray()
        val pd = pad * density
        // (the gradient over the band on the picture; past the picture's edge the glow stays whole, as the stops end there)
        val brush = when (side) {
            Side.FOOT -> androidx.compose.ui.graphics.Brush.verticalGradient(*stops, startY = 0f, endY = size.height - pd)
            Side.LEFT -> androidx.compose.ui.graphics.Brush.horizontalGradient(*stops, startX = pd, endX = size.width)
            Side.RIGHT -> androidx.compose.ui.graphics.Brush.horizontalGradient(*stops, startX = 0f, endX = size.width - pd)
            Side.TOP -> androidx.compose.ui.graphics.Brush.verticalGradient(*stops, startY = pd, endY = size.height)
        }
        drawRect(brush, blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
    }
}

/** Smoothstep over the band, top (nothing of the glow) to foot (the glow whole). */
private val SOFT_STOPS = (0..8).map { i -> val x = i / 8f; x to x * x * (3f - 2f * x) }

/**
 * 2.0.1 b69 item 6 W1–W3 (user "가운데 구분줄 영상에 맞춘 블러로 움직이니까 정신 없음. 캔버스일땐 가사색블러로"): on two
 * columns the band between the stage and the lyrics held the clip's glow, which moved with every picture. With a clip
 * shown the stage now melts out at the clip column's own edge (the same width and curve), so the clip itself fades over
 * the lyrics pane's colours (the cover's, still) and the band's outer half past the column is those colours alone; no
 * glow past the column and no glow band at the clip's right edge. The glow below and at the window's side stays.
 */
object CanvasSeam {
    /** Where the stage's melt ends (dp): the stage's right [stageR] with no clip, the column's ([stageR] − [melt]) with one shown [k]. */
    fun meltRight(stageR: Float, melt: Float, k: Float): Float = stageR - melt * k.coerceIn(0f, 1f)

    /** The box the clip's soft glow bands are judged in: the stage, its right edge the clip column's (no band there). */
    fun bandStage(stage: LBox, column: LBox): LBox = LBox(stage.l, stage.t, minOf(stage.r, column.r), stage.b)

    /**
     * 2.5.0 S1–S3 (user "분할 블러 가사만인것도 이상하네. 반반"): the seam band, [melt] each side of the clip [column]'s
     * edge C. The clip itself still ends at C (2.0.1 W1); the clip's glow runs on over it, whole at C − [melt], half at C
     * and gone at C + [melt] ([glowAt]), over the lyrics pane's colours: at C half the clip's colours, half the lyrics'.
     */
    fun band(column: LBox, melt: Float): LBox = LBox(column.r - melt, column.t, column.r + melt, column.b)

    /** The seam glow's strength at [x] across a band from [l] to [r]: 1 at [l], 0.5 in its middle, 0 at [r] (smoothstep). */
    fun glowAt(x: Float, l: Float, r: Float): Float {
        if (r <= l) return 0f
        val t = ((x - l) / (r - l)).coerceIn(0f, 1f)
        return 1f - t * t * (3f - 2f * t)
    }
}

/**
 * 2.5.0 S3: the two-column seam band ([CanvasSeam.band]) at [band], under the stage's own layer: the clip's slow glow
 * ([ClipShow.seamGlow]) laid out over [pane] as the stage's, faded from whole at its left to nothing at its right.
 */
@Composable
fun CanvasSeamBand(show: ClipShow, band: LBox, pane: LBox, k: () -> Float,
                   /** 3.7.3: laid over the band's own glow, given the band's top (dp): the veil behind the controls. */
                   veil: (DrawScope.(Float) -> Unit)? = null) {
    if (show.face == null || band.w <= 0.5f) return
    val paneR = remember { android.graphics.RectF() }
    Canvas(Modifier.placeTop(band).graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }) {
        val a = k()
        if (a <= 0.004f) return@Canvas
        val g = show.seamGlow ?: return@Canvas
        paneR.set((pane.l - band.l) * density, (pane.t - band.t) * density, (pane.r - band.l) * density, (pane.b - band.t) * density)
        val was = show.seamWas
        val t = show.seamIn
        drawIntoCanvas { cv ->
            val c = cv.androidCanvas
            if (was != null && was !== g && t < 1f) paintGlow(c, was, paneR, a)
            paintGlow(c, g, paneR, a * (if (was != null && was !== g) t else 1f))
        }
        veil?.invoke(this, band.t)
        val stops = SOFT_STOPS.map { (x, s) -> x to androidx.compose.ui.graphics.Color.Black.copy(alpha = 1f - s) }.toTypedArray()
        drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(*stops), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
    }
}

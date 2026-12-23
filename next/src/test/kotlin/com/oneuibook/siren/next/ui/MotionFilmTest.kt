package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import java.io.File
import java.time.Duration

/**
 * MOCK ONLY (small-motion round, user 12-23): the real app on the 폴드 울트라's cover screen, driven by touches and filmed
 * frame by frame (8 ms a frame): the source toggle, the ⋮ menu, ⏯ and the title at a song change, as today
 * ([MotionMock.mode] 0) and with the candidates (1). Frames: $MF_OUT/<take>_<mode>/f_NNNN.jpg with log.txt (frame, what,
 * the finger in px of the crop). MF_ONLY picks scenes (S toggle, M menu, H the ⋮ sheet, P ⏯, T title, U title when shown);
 * MF_PROBE=1 only takes stills and says where things are, 2 tries ⏭ and the toggle's taps and writes what happened.
 * Never to main.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi")
class MotionFilmTest : BehaviourRig() {
    private fun env(k: String, d: String) = System.getenv(k) ?: d
    private val covers = File(env("MF_COVERS", "/mnt/project-files/bottom-bar-edge/src/covers"))
    private val outDir = File(env("MF_OUT", "/tmp/mf/out"))
    private val only = env("MF_ONLY", "SMHPT")
    private val probe = env("MF_PROBE", "0") == "1"

    private fun song(n: Int, title: String, artist: String, album: String, ms: Long, cover: String) =
        Track(TrackId("spotify:mf$n"), title, artist, album, ms, artUrl = "https://example.invalid/$cover.png")
    private val songs = listOf(
        song(1, "Take Me to the Beach", "Imagine Dragons", "LOOM", 173_000, "loom"),
        song(2, "The Last of the Real Ones", "Fall Out Boy", "M A N I A", 230_000, "mania"),
        song(3, "The Phoenix", "Fall Out Boy", "Save Rock and Roll", 245_000, "stardust"),
        song(4, "Plazma", "米津玄師", "Plazma", 181_000, "plazma"),
    )
    private val pictures = listOf("loom", "mania", "stardust", "plazma", "bokura", "datte", "jojo", "mp3", "strobo", "tobu")
    override val track get() = songs[0]
    override val looksAsShipped = true
    override val firstOutput: OutputDevice get() = if (env("MF_TV", "0") == "1") super.firstOutput else OutputDevice.THIS_PHONE
    override val firstUpNext: List<Track> get() = songs.drop(1)
    override fun coverOf(url: String): ByteArray? = File(covers, url.substringAfterLast('/')).takeIf { it.isFile }?.readBytes()
    override fun imageOf(url: String): ByteArray =
        File(covers, pictures[(url.hashCode() and 0x7fffffff) % pictures.size] + ".png").takeIf { it.isFile }?.readBytes() ?: super.imageOf(url)

    private val dd get() = act.resources.displayMetrics.density
    private fun str(name: String) = app.getString(com.oneuibook.siren.next.R.string::class.java.getField(name).getInt(null))

    // ---- frames
    private fun step() {
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(8))
    }
    private var crop = LBox(0f, 0f, 391f, 960f)
    private var bmp: Bitmap? = null
    private var dir = outDir
    private var n = 0
    private val log = StringBuilder()
    private var finger: Pair<Float, Float>? = null
    private var note: () -> String = { "" }

    private fun grab(what: String) {
        val l = (crop.l * dd).toInt(); val t = (crop.t * dd).toInt()
        val cw = ((crop.w * dd).toInt() / 2) * 2; val ch = ((crop.h * dd).toInt() / 2) * 2
        val b = bmp?.takeIf { it.width == cw && it.height == ch } ?: Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888).also { bmp = it }
        b.eraseColor(0xFF000000.toInt())
        val c = Canvas(b)
        c.translate(-l.toFloat(), -t.toFloat())
        act.window.decorView.draw(c)
        File(dir, "f_%04d.jpg".format(n)).outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 93, it) }
        val f = finger
        log.append("$n $what ${if (f == null) "-1 -1" else "${(f.first * dd - l).toInt()} ${(f.second * dd - t).toInt()}"} ${note()}\n")
        n++
    }
    private fun shoot(what: String, frames: Int) = repeat(frames) { step(); grab(what) }

    private fun take(name: String, box: LBox, body: () -> Unit) {
        dir = File(outDir, name).apply { deleteRecursively(); mkdirs() }
        crop = LBox(maxOf(0f, box.l), maxOf(0f, box.t), minOf(w, box.r), minOf(h, box.b))
        n = 0; log.setLength(0); finger = null
        body()
        File(dir, "log.txt").writeText("crop ${crop.l} ${crop.t} ${crop.r} ${crop.b} density $dd\n$log")
    }

    private fun still(name: String) {
        val b = Bitmap.createBitmap((w * dd).toInt(), (h * dd).toInt(), Bitmap.Config.ARGB_8888)
        act.window.decorView.draw(Canvas(b))
        File(outDir.apply { mkdirs() }, "still_$name.jpg").outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 92, it) }
    }

    // ---- the finger (dp)
    private var downAt = 0L
    private fun touch(action: Int, x: Float, y: Float) {
        if (action == MotionEvent.ACTION_DOWN) downAt = SystemClock.uptimeMillis()
        val e = MotionEvent.obtain(downAt, SystemClock.uptimeMillis(), action, x * dd, y * dd, 0).also { it.source = InputDevice.SOURCE_TOUCHSCREEN }
        act.window.decorView.dispatchTouchEvent(e)
        e.recycle()
        finger = if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) null else x to y
    }
    /** A tap, filmed: down, [hold] frames, up. */
    private fun tapFilm(p: Pair<Float, Float>, what: String, hold: Int = 5) {
        touch(MotionEvent.ACTION_DOWN, p.first, p.second)
        shoot(what, hold)
        touch(MotionEvent.ACTION_UP, p.first, p.second)
    }
    /** A finger down at [p], moved by [dx] dp over [frames] frames, filmed; still down after. */
    private fun dragFilm(p: Pair<Float, Float>, dx: Float, frames: Int, what: String, press: Int = 3) {
        touch(MotionEvent.ACTION_DOWN, p.first, p.second)
        shoot(what, press)
        for (i in 1..frames) {
            // (a hand's way: slow, fast, slow)
            val u = i / frames.toFloat(); val k = u * u * (3f - 2f * u)
            touch(MotionEvent.ACTION_MOVE, p.first + dx * k, p.second)
            shoot(what, 1)
        }
    }
    /** As [dragFilm], down the screen; the hand speeds up to the end (a flick) when [frames] is small. */
    private fun dragY(p: Pair<Float, Float>, dy: Float, frames: Int, what: String, press: Int = 3) {
        touch(MotionEvent.ACTION_DOWN, p.first, p.second)
        shoot(what, press)
        for (i in 1..frames) {
            val u = i / frames.toFloat(); val k = if (frames < 12) u * u else u * u * (3f - 2f * u)
            touch(MotionEvent.ACTION_MOVE, p.first, p.second + dy * k)
            shoot(what, 1)
        }
    }
    private fun lift(what: String) { val f = finger ?: return; touch(MotionEvent.ACTION_UP, f.first, f.second) }
    private fun idle(ms: Long = 700) { settle(ms) }

    private fun say(line: String) { File(outDir.apply { mkdirs() }, "where.txt").appendText(line + "\n") }

    // ---- the song
    private fun playAt(ms: Long, playing: Boolean = true) = app.store.update {
        it.copy(playback = it.playback.copy(playing = playing, positionMs = ms, reportedAtMs = SystemClock.elapsedRealtime()))
    }
    private fun change(i: Int) {
        val to = songs[i]
        val rest = List(3) { songs[(i + 1 + it) % songs.size] }
        val art = app.art.ready.value[to.id]
        app.store.update {
            it.withTrack(to, art?.palette ?: it.palette, rest).copy(playback = Playback(playing = true, positionMs = 0,
                reportedAtMs = SystemClock.elapsedRealtime(), durationMs = to.durationMs))
        }
        app.art.follow(app.store.value)
        app.lyrics.follow(app.store.value)
    }
    private fun artReady() {
        songs.forEach { app.art.want(it) }
        val until = System.currentTimeMillis() + 20_000
        while (songs.any { app.art.ready.value[it.id]?.sheet == null } && System.currentTimeMillis() < until) { Thread.sleep(30); Frames.run(32) }
    }
    /** The first song again, at rest, the same place in it. */
    private fun home(i: Int = 0) {
        if (app.store.value.track?.id != songs[i].id) { change(i); idle(2600) }
        artReady()
        playAt(12_600)
        idle(600)
    }

    private fun mode(m: Int, icon: Int = 0, early: Int = 1) { MotionMock.mode = m; MotionMock.icon = icon; MotionMock.early = early; idle(300) }

    @Test fun film() {
        boot(391f, 960f)
        device("fold_ultra_cover", 960f, 391f)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(8))
        MotionMock.softMask = true
        outDir.mkdirs()
        File(outDir, "where.txt").delete()
        artReady()
        say("kind=${kind()} output=${app.store.value.output} modes=${app.browse.modes} ready=${songs.map { app.art.ready.value[it.id]?.sheet != null }}")
        if (probe) { probe(); return }
        if (env("MF_PROBE", "0") == "2") { probe2(); return }
        if ('S' in only) for (m in 0..1) toggle(m)
        if ('M' in only) for (m in 0..1) menu(m)
        if ('H' in only) for (m in 0..1) sheet(m)
        if ('P' in only) { play(0, 0, "0"); play(1, 0, "1"); play(1, 1, "2") }
        if ('T' in only) { title(0, 1, "0"); title(1, 1, "1") }
        // (the candidate's title turning only when the song is shown: not in the film, kept to look at)
        if ('U' in only) title(1, 0, "2")
        MotionMock.mode = 0
    }

    // ---- where things are
    private fun nodeBox(tag: String): LBox? = nodes().lastOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == tag }?.boundsInRoot
        ?.let { LBox(it.left / dd, it.top / dd, it.right / dd, it.bottom / dd) }

    private fun probe() {
        at(1f); home()
        still("player")
        val l = lay()
        say("cover=${l.cover} plateau=${l.plateau} more=${l.more} strip=${l.strip} preview=${l.preview}")
        say("pause=${textAt(str("a11y_pause"))} play=${textAt(str("a11y_play"))} next=${textAt(str("a11y_next"))} more=${textAt(str("a11y_more"))}")
        val more = l.more
        touch(MotionEvent.ACTION_DOWN, more.cx, more.cy); Frames.run(48); touch(MotionEvent.ACTION_UP, more.cx, more.cy); idle(800)
        still("menu")
        say("menu texts=${allTexts()}")
        back()
        // ⏯ and ⏭ as the rig answers them
        val p = textAt(str("a11y_pause"))
        if (p != null) {
            touch(MotionEvent.ACTION_DOWN, p.first, p.second); Frames.run(48); touch(MotionEvent.ACTION_UP, p.first, p.second)
            say("after ⏯ up: playing=${app.store.value.playback.playing}")
            Frames.run(160); say("160 ms later: playing=${app.store.value.playback.playing}")
            idle(500); still("paused")
            playAt(12_600); idle(300)
        }
        val nx = textAt(str("a11y_next"))
        if (nx != null) {
            touch(MotionEvent.ACTION_DOWN, nx.first, nx.second); Frames.run(48); touch(MotionEvent.ACTION_UP, nx.first, nx.second)
            say("after ⏭ up: track=${app.store.value.track?.id}")
            Frames.run(320); say("320 ms later: track=${app.store.value.track?.id}")
            idle(3500); say("3.8 s later: track=${app.store.value.track?.id}")
        }
        at(0f); app.browse.select(Tab.HOME); idle(900)
        still("home")
        val av = nodeBox(com.oneuibook.siren.next.browse.TAG_AVATAR)
        say("avatar=$av")
        if (av != null) {
            touch(MotionEvent.ACTION_DOWN, av.cx - 8f, av.cy); Frames.run(48); touch(MotionEvent.ACTION_UP, av.cx - 8f, av.cy); idle(900)
            still("popup")
            say("card=${nodeBox(com.oneuibook.siren.next.browse.TAG_ACCOUNT_CARD)} open=${app.browse.accountOpen} mode=${app.browse.modes.indexOf(app.browse.mode)}")
        }
    }

    private fun probe2() {
        at(1f); home()
        val nx = textAt(str("a11y_next"))!!
        say("before ⏭: open=${motion.open.value} lyrics=${motion.progress.lyrics} sheet=${motion.progress.sheet} noNeighbor=${app.upNext.noNeighbor(1, app.store.value)} " +
            "upNext=${app.store.value.upNext.map { it.title }} style=${com.oneuibook.siren.next.settings.Looks.artChangeButton} pos=${app.store.value.playback.positionAt(SystemClock.elapsedRealtime())}")
        touch(MotionEvent.ACTION_DOWN, nx.first, nx.second); Frames.run(40); touch(MotionEvent.ACTION_UP, nx.first, nx.second)
        Frames.run(64)
        say("trace=${com.oneuibook.siren.next.playback.SkipTrace.lines()}")
        idle(3600)
        // the toggle: a tap back onto the place that was chosen when the popup opened, and a tap during the glide
        at(0f); app.browse.select(Tab.HOME); idle(900)
        val b = app.browse
        b.accountSwipe.drop(); b.pickMode(b.modes[1]); idle(900)
        val av = nodeBox(com.oneuibook.siren.next.browse.TAG_AVATAR)!!
        touch(MotionEvent.ACTION_DOWN, av.cx - 8f, av.cy); Frames.run(48); touch(MotionEvent.ACTION_UP, av.cx - 8f, av.cy); idle(900)
        val card = nodeBox(com.oneuibook.siren.next.browse.TAG_ACCOUNT_CARD)!!
        val left = card.l - 12f; val width = card.w + 24f; val top = card.t - 10f - 94f
        fun spot(i: Float) = (left + 47f + i * (width - 94f) / (b.modes.size - 1)) to (top + 31f)
        fun tap(i: Int, waitMs: Long) { val p = spot(i.toFloat()); touch(MotionEvent.ACTION_DOWN, p.first, p.second); Frames.run(40); touch(MotionEvent.ACTION_UP, p.first, p.second); Frames.run(waitMs) }
        for (m in 0..1) {
            MotionMock.mode = m; idle(300)
            b.accountSwipe.drop(); b.pickMode(b.modes[1]); idle(900)
            say("toggle mode $m: opened at 1, now to=${b.accountSwipe.to}")
            tap(2, 900); say("  tap 2, rested: to=${b.accountSwipe.to}")
            tap(1, 900); say("  tap 1 (the first one again), rested: to=${b.accountSwipe.to}")
            tap(3, 900); say("  tap 3, rested: to=${b.accountSwipe.to}")
            tap(0, 900); say("  tap 0, rested: to=${b.accountSwipe.to}")
            tap(3, 60); tap(0, 900); say("  tap 3 then 0 after 100 ms: to=${b.accountSwipe.to}")
            tap(2, 60); tap(1, 900); say("  tap 2 then 1 after 100 ms: to=${b.accountSwipe.to}")
        }
        MotionMock.mode = 0
    }

    // ---- a menu out of its button (the output's)
    private fun menu(m: Int) {
        mode(m)
        at(1f); home()
        val l = lay()
        val dev = l.strip.r - 28f to l.strip.cy
        val out = l.cover.cx - 60f to l.cover.t + 70f
        val sh = textAt(str("a11y_shuffle")) ?: (32f to (textAt(str("a11y_pause"))?.second ?: 820f))
        say("shuffle at $sh")
        note = { "menus=${nodes().count { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == str("open_spotify_app") } == true }} sh=${app.store.value.shuffle}" }
        take("menu_$m", LBox(0f, 500f, w, h)) {
            shoot("rest", 15)
            tapFilm(dev, "open"); shoot("open", 70)
            tapFilm(out, "close"); shoot("close", 55)
            // a tap outside while it is still opening
            tapFilm(dev, "open2"); shoot("open2", 6)
            tapFilm(out, "close2"); shoot("close2", 60)
            // a button pressed right after the tap that closes it
            tapFilm(dev, "open3"); shoot("open3", 70)
            tapFilm(out, "close3", hold = 3); shoot("close3", 4)
            tapFilm(sh, "shuffle", hold = 4); shoot("shuffle", 80)
        }
        note = { "" }
        say("menu $m: shuffle after = ${app.store.value.shuffle}")
        if (app.store.value.shuffle) { app.play.toggleShuffle(); idle(300) }
        back(); idle(600)
    }

    // ---- ⋮: the song's sheet from below
    private fun sheet(m: Int) {
        mode(m)
        at(1f); home()
        val l = lay()
        val more = l.more.cx to l.more.cy
        val scrim = l.cover.cx to 150f
        fun head(): Pair<Float, Float>? = textAt(songs[0].title)?.takeIf { it.second < l.plateau.t - 40f }
        take("sheet_tap_$m", LBox(0f, 0f, w, h)) {
            shoot("rest", 15)
            tapFilm(more, "open"); shoot("open", 75)
            tapFilm(scrim, "close"); shoot("close", 65)
            // the scrim while it is still coming up
            tapFilm(more, "open2"); shoot("open2", 7)
            tapFilm(scrim, "close2"); shoot("close2", 65)
        }
        take("sheet_drag_$m", LBox(0f, 0f, w, h)) {
            tapFilm(more, "open"); shoot("open", 75)
            val hd = head()
            say("sheet head mode $m: $hd")
            if (hd != null) {
                // pulled down a little, slowly, and let go: it comes back
                dragY(hd, 70f, 34, "pull"); shoot("hold", 8); lift("up"); shoot("back", 60)
                // a short quick flick down
                dragY(hd, 64f, 7, "flick", press = 2); lift("up"); shoot("flicked", 80)
            }
        }
        back(); idle(600)
    }

    // ---- ⏯
    private fun play(m: Int, icon: Int, tag: String) {
        mode(m, icon)
        at(1f); home()
        val l = lay()
        val p = textAt(str("a11y_pause")) ?: return say("no ⏯")
        fun flip(to: Boolean) { if (app.store.value.playback.playing != to) playAt(app.store.value.playback.positionAt(SystemClock.elapsedRealtime()), to) }
        take("play_$tag", LBox(0f, 540f, w, 884f)) {
            shoot("rest", 15)
            tapFilm(p, "pause"); flip(false); shoot("pause", 65)
            tapFilm(p, "play"); flip(true); shoot("play", 65)
            // twice, the second while it still turns
            tapFilm(p, "pause2", hold = 4); flip(false); shoot("pause2", 8)
            tapFilm(p, "play2", hold = 4); flip(true); shoot("play2", 70)
        }
    }

    // ---- the title at a song change
    private fun title(m: Int, early: Int, tag: String) {
        mode(m, 0, early)
        at(1f); home()
        val l = lay()
        val nx = textAt(str("a11y_next")) ?: return say("no ⏭")
        note = { "t=${app.store.value.track?.id?.local}" }
        // (the app's own queue read empties the fake's list: the songs ahead are set again right before each press, so ⏭
        // slides the cover as on the phone)
        fun ahead(i: Int) = app.store.update { it.copy(upNext = List(3) { k -> songs[(i + 1 + k) % songs.size] }) }
        val answer = env("MF_ANSWER", "30").toInt()
        take("title_$tag", LBox(0f, 0f, w, h)) {
            // the song ends and the next one comes by itself
            shoot("rest", 15)
            change(1); shoot("auto", 205)
            // ⏭: the song answers a quarter of a second after the press
            ahead(1); shoot("rest", 10)
            tapFilm(nx, "next"); shoot("next", answer)
            if (app.store.value.track?.id != songs[2].id) change(2)
            shoot("next", 110)
            // ⏭ twice
            ahead(2); shoot("rest", 10)
            tapFilm(nx, "next2"); shoot("next2", 12)
            if (app.store.value.track?.id != songs[3].id) change(3)
            shoot("next2", 14)
            ahead(3)
            tapFilm(nx, "next3"); shoot("next3", 12)
            if (app.store.value.track?.id != songs[0].id) change(0)
            shoot("next3", 200)
        }
        say("title $tag: ${com.oneuibook.siren.next.playback.SkipTrace.lines().takeLast(3)}")
        note = { "" }
        idle(1500)
    }

    // ---- the source toggle
    private fun toggle(m: Int) {
        mode(m)
        at(0f); app.browse.select(Tab.HOME); idle(900)
        val b = app.browse
        fun pick(i: Int) { b.accountSwipe.drop(); b.pickMode(b.modes[i]); idle(900) }
        pick(1)
        val av = nodeBox(com.oneuibook.siren.next.browse.TAG_AVATAR) ?: return say("no avatar")
        touch(MotionEvent.ACTION_DOWN, av.cx - 8f, av.cy); Frames.run(48); touch(MotionEvent.ACTION_UP, av.cx - 8f, av.cy); idle(900)
        val card = nodeBox(com.oneuibook.siren.next.browse.TAG_ACCOUNT_CARD) ?: return say("no card")
        val left = card.l - 12f; val width = card.w + 24f
        val top = card.t - 10f - 94f
        val count = b.modes.size
        fun spot(i: Float) = (left + 47f + i * (width - 94f) / (count - 1)) to (top + 31f)
        val box = LBox(left - 14f, top - 14f, left + width + 14f, card.b + 96f)
        note = { "at=${b.accountSwipe.at} to=${b.accountSwipe.to}" }
        take("toggle_tap_$m", box) {
            shoot("rest", 15)
            tapFilm(spot(2f), "tap"); shoot("tap", 70)
            tapFilm(spot(0f), "far"); shoot("far", 75)
        }
        pick(0)
        take("toggle_twice_$m", box) {
            shoot("rest", 15)
            tapFilm(spot(3f), "tap", hold = 4); shoot("tap", 8)
            tapFilm(spot(2f), "tap2", hold = 4); shoot("tap2", 80)
        }
        pick(1)
        take("toggle_card_$m", box) {
            shoot("rest", 15)
            dragFilm(card.cx + 50f to card.cy, -120f, 50, "drag"); shoot("hold", 14)
            lift("up"); shoot("up", 60)
            // a flick, and one back
            dragFilm(card.cx + 30f to card.cy, -56f, 6, "flick", press = 2)
            lift("up"); shoot("flicked", 55)
            dragFilm(card.cx - 30f to card.cy, 56f, 6, "flick", press = 2)
            lift("up"); shoot("flicked", 60)
        }
        pick(1)
        take("toggle_drag_$m", box) {
            shoot("rest", 15)
            dragFilm(spot(1f), 2f * (width - 94f) / (count - 1) + 6f, 55, "drag"); shoot("hold", 12)
            lift("up"); shoot("up", 60)
        }
        // the popup opened again on Spotify: another place, then Spotify again
        back(); idle(600)
        pick(2)
        touch(MotionEvent.ACTION_DOWN, av.cx - 8f, av.cy); Frames.run(48); touch(MotionEvent.ACTION_UP, av.cx - 8f, av.cy); idle(900)
        take("toggle_back_$m", box) {
            shoot("rest", 15)
            tapFilm(spot(1f), "away"); shoot("away", 60)
            tapFilm(spot(2f), "back"); shoot("back", 75)
        }
        say("toggle $m: back to the first place: to=${b.accountSwipe.to} open=${b.accountOpen}")
        note = { "" }
        back(); idle(600)
    }
}

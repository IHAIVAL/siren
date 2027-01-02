package com.oneuibook.siren.next.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.widget.RemoteViews
import com.oneuibook.siren.next.MainActivity
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.Art
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.TrackId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 2.5.2 B-4: the home screen media widget (RemoteViews only): the cover, the title and artist, ⏮ ▶/⏸ ⏭, and a tap on
 * the rest opens the app. Since 12-13 it has the card widget's look ([CardLook.bar]) and draws the card too
 * ([NowPlayingCard], [follow]). It is drawn from a [WidgetSnapshot] kept in the app's preferences, never from the player
 * directly, so it can be drawn when the app's process is not running.
 */
class NowPlayingWidget : AppWidgetProvider() {
    // (resized, folded or turned: the launcher shows the look for the new size itself, [WidgetShape.KEYS])
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = stored(c, m, ids)

    companion object {
        const val ACTION_TOGGLE = "com.oneuibook.siren.next.widget.TOGGLE"
        const val ACTION_NEXT = "com.oneuibook.siren.next.widget.NEXT"
        const val ACTION_PREVIOUS = "com.oneuibook.siren.next.widget.PREVIOUS"
        /** The card's two end buttons: its lyrics / queue face, or back to the cover ([CardMode.pressed]). */
        const val ACTION_LYRICS = "com.oneuibook.siren.next.widget.LYRICS"
        const val ACTION_QUEUE = "com.oneuibook.siren.next.widget.QUEUE"
        /** A song of the card's queue face ([CardLook.EXTRA_ROW]: its place in 계속 재생). */
        const val ACTION_ROW = "com.oneuibook.siren.next.widget.ROW"
        /** How often the lyrics face looks for the next line while a song plays (as the lock screen's line). */
        const val LYRIC_TICK_MS = 300L
        /**
         * How long after the card's lyrics list was brought to a line the card is drawn again without that scroll
         * (long enough for the list to get there). The launcher is handed the card's last whole drawing with every
         * later small update ([CardLook.show]): with the scroll left in it, the list would be pulled back to that row
         * every second, out of the user's hand.
         */
        const val SETTLE_MS = 700L
        /** The cover kept for the widget, at most this many pixels a side (RemoteViews bitmaps are copied across processes). */
        const val COVER_PX = 256
        /** At most one redraw this often; the last state always gets drawn (B-4 throttle). */
        const val THROTTLE_MS = 400L

        fun prefs(c: Context) = c.getSharedPreferences(WidgetSnapshot.PREFS, Context.MODE_PRIVATE)
        fun coverFile(c: Context) = File(File(c.filesDir, "widget").apply { mkdirs() }, "cover.png")

        internal fun cover(c: Context, w: WidgetSnapshot): Bitmap? =
            if (!w.hasArt) null else runCatching { BitmapFactory.decodeFile(coverFile(c).path) }.getOrNull()

        /**
         * An explicit, immutable intent to the app's own, not exported, receiver. Sent in the foreground's queue (plan C,
         * 12-19, as Music Widget's README reports for One UI: a button pressed while the app's process is not running
         * otherwise waits behind the background broadcasts).
         */
        internal fun action(c: Context, what: String, code: Int): PendingIntent =
            PendingIntent.getBroadcast(c, code, button(c, what), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        /** A widget button's broadcast: [what] to [WidgetActions] only, in the foreground's queue. */
        internal fun button(c: Context, what: String): Intent =
            Intent(what).setClass(c, WidgetActions::class.java).setPackage(c.packageName).addFlags(Intent.FLAG_RECEIVER_FOREGROUND)

        private fun open(c: Context): PendingIntent =
            PendingIntent.getActivity(c, 4, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        internal fun ids(c: Context): IntArray = runCatching {
            AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c, NowPlayingWidget::class.java))
        }.getOrDefault(IntArray(0))

        /** Asks a running app to draw the widget again ([NowPlayingWidget.onUpdate]). */
        private val nudge = kotlinx.coroutines.flow.MutableStateFlow(0)
        internal fun nudge() { nudge.update { it + 1 } }
        /** How many times the widgets were asked to be drawn again (tests). */
        internal val nudges: Int get() = nudge.value

        /**
         * How much higher than its key a widget drawn with a cover-left key is, at the least, on the grids known, dp
         * (Android's two rows 130 for the key 110): the lyric line is set for that height ([CardLook.lineFit]).
         */
        const val BAND_DP = 20
        /** From this key height the cover-left look has the Korean line under the lyric line (plan 10.4 가: 110 the line alone). */
        const val TRANS_FROM_DP = 150

        /**
         * [d] at every size the widget has a look for ([WidgetShape.KEYS], plan 10.4 가): the one RemoteViews every widget
         * is given, whichever entry it was put down from; the launcher shows the look for the size it draws it at, and
         * again by itself when it is resized, folded or turned. Its pictures are one object for all the looks
         * ([CardLook.glyph]), so the drawing carries each once.
         *
         * Every update is this whole drawing (a size-keyed RemoteViews takes no small updates: the system merges a small
         * one into the top of the last drawing only, which here holds no views). So EVERYTHING a drawing says must be safe
         * to say again ([CardLook.show]); the one thing done, the card's lyrics brought to a line ([WidgetDrawing.scroll]), is
         * taken out by the next drawing ([SETTLE_MS]).
         */
        internal fun sized(c: Context, d: WidgetDrawing): RemoteViews {
            val look = WidgetLook.of(c, d.w)
            val pos = d.w.positionAt(android.os.SystemClock.elapsedRealtime())
            // (each key drawn for itself, also where two keys have the same look: a RemoteViews copied carries its
            // pictures again, as other objects; drawn anew it has the same objects, kept by CardLook)
            return RemoteViews(WidgetShape.KEYS.associate { k -> android.util.SizeF(k.widthDp.toFloat(), k.heightDp.toFloat()) to look(c, k, d, look, pos) })
        }

        /** [d] in [k]'s look, as the widget shows it at that size ([sized]). */
        internal fun look(c: Context, k: WidgetShape.Key, d: WidgetDrawing, look: WidgetLook = WidgetLook.of(c, d.w),
                          pos: Long = d.w.positionAt(android.os.SystemClock.elapsedRealtime())): RemoteViews = when (k.shape) {
            WidgetShape.BAR -> CardLook.bar(c, d.w, d.art, CardLook.Taps(open(c), null, action(c, ACTION_PREVIOUS, 3), action(c, ACTION_TOGGLE, 1),
                action(c, ACTION_NEXT, 2), null), pos, look)
            WidgetShape.SQUARE -> CardLook.square(c, d.w, d.art, smallTaps(c), pos, look)
            WidgetShape.MINI -> CardLook.mini(c, d.w, d.art, smallTaps(c), pos, look)
            WidgetShape.SIDE -> CardLook.side(c, d.w, d.art, CardLook.Taps(open(c), null, action(c, ACTION_PREVIOUS, 3), action(c, ACTION_TOGGLE, 1),
                action(c, ACTION_NEXT, 2), null, lyricsOpen = NowPlayingCard.open(c, WidgetOpen.ACTION_LYRICS, 11)), d.line,
                CardLook.lineFit(k.heightDp + BAND_DP, CardLyricSize.dp(c), d.trans && k.heightDp >= TRANS_FROM_DP), k.widthDp, pos, look = look)
            WidgetShape.CARD -> NowPlayingCard.views(c, d.w, d.art, d.body, d.scroll)
        }

        /** The looks two cells wide: the widget opens the app, ▶/⏸ and ⏭. */
        private fun smallTaps(c: Context) = CardLook.Taps(open(c), null, null, action(c, ACTION_TOGGLE, 1), action(c, ACTION_NEXT, 2), null)

        /**
         * [ids] drawn as the launcher asks, from the snapshot written last time (the process may have just started for
         * this: shown paused, the card's lyrics and list come with the player a moment later), then drawn again from the
         * player itself while the app runs. Where that draws them already ([followed]) it is only asked to, and once nothing
         * moves: this comes on the screen's thread, and a drawing with all its looks takes it 30 to 45 ms.
         */
        internal fun stored(c: Context, m: AppWidgetManager, ids: IntArray) {
            com.oneuibook.siren.next.ci.OffScreen.asked.incrementAndGet()
            if (followed?.get() === c.applicationContext) return com.oneuibook.siren.next.look.Moving.atRest { nudge() }
            val w = WidgetSnapshot.read(prefs(c)).copy(playing = false)
            com.oneuibook.siren.next.ci.OffScreen.widgets {
                runCatching { m.updateAppWidget(ids, sized(c, WidgetDrawing(w, cover(c, w), body = NowPlayingCard.body(c, CardMode.read(prefs(c)), w, null)))) }
            }
            nudge()
        }

        /**
         * Follows the player for as long as the app runs: each change of the song, its cover or ▶/⏸ is written to the
         * snapshot (and the cover file, off the main thread) and every widget drawn ([sized]), at most every
         * [THROTTLE_MS]; while a song plays, again as the played part moves on a pixel (1 to 5 s) and as the lyric line
         * changes. With no widget on the home screen nothing is drawn, and with the screen off neither ([waits]).
         */

        /**
         * Whether the widgets wait for the screen to come on (12-25, battery): it is off ([lit] false), so nobody sees them,
         * and the app is sure to hear it come on ([RESYNC] draws them then) because the song's notification holds its process
         * ([importance], as Android names it). Paused, or held by nothing, they are drawn at once also in the dark: the process may stand
         * still or be ended before the screen comes on, and an old song would be left standing as playing.
         */
        internal fun waits(lit: Boolean, playing: Boolean, importance: () -> Int): Boolean =
            !lit && playing && importance() <= android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE

        private fun importance(): Int = android.app.ActivityManager.RunningAppProcessInfo().also { android.app.ActivityManager.getMyMemoryState(it) }.importance

        /**
         * Where the widgets that follow the player are drawn, sent to the launcher and asked for: one after the other, in the
         * order asked, never on the screen's thread (docs/STUTTER_ROUND5_PLAN.md W1: a drawing with its ten looks took it 30 to 45 ms every
         * 2 to 3 s while a song played, a stutter wherever the finger was).
         */
        private val lane = Dispatchers.Default.limitedParallelism(1)

        /** [lyr]: the song's lyrics; [next], [from]: what the card's queue face shows (empty on the other faces: no redraw for them). */
        private class Frame(val snap: WidgetSnapshot, val cover: Bitmap?, val nudge: Int, val mode: CardMode,
                            val lyr: LyricsFor?, val next: List<Track>, val from: String)

        /**
         * The lyrics the card shows for [s]: [l] with its lines timed as the player's lyrics page times them
         * ([shownAs]; user 12-13 "위젯 가사 싱크 이상해": lyrics of another version of the song are moved to this
         * recording on the page, [com.oneuibook.siren.next.lyrics.LyricsBorrow]; the card had them as they were found,
         * two lines ahead).
         */
        internal fun cardLyrics(s: PlayerState, l: LyricsFor?, shownAs: (PlayerState, Lyrics) -> Lyrics): LyricsFor? =
            if (l is LyricsFor.Found) shownAs(s, l.lyrics).let { if (it === l.lyrics) l else LyricsFor.Found(it) } else l

        /**
         * [lyrics]: the songs' lyrics as the app has them; [timed]: a song's lyrics with the times the lyrics page
         * gives them; [shiftOf]: a song's own lyric offset (the widgets' lyrics follow the song as the
         * lyrics page does). [scope] runs on the main thread and what the widgets were drawn from is kept there; the drawings
         * are made and sent on [lane].
         */
        internal fun follow(c: Context, scope: CoroutineScope, state: StateFlow<PlayerState>, art: StateFlow<Map<TrackId, Art>>,
                   lyrics: StateFlow<Map<TrackId, LyricsFor>>, timed: TimedLyrics, shiftOf: (TrackId) -> Long) {
            val app = c.applicationContext
            resyncOn(app)
            scope.launch {
                var kept = WidgetSnapshot.read(prefs(app))
                // (the looks as the launcher's widget list shows them: once for each start of the app)
                withContext(lane) { NowPlayingCard.preview(app, kept, cover(app, kept)) }
                // what the widgets were drawn from last (the frame and its cover), the card's face then, the lyric line
                // the cards' lists were brought to last (a list is moved only for another line: in between it is the
                // user's to scroll), and the cover-left look's lyric line
                var drawn: Frame? = null
                var drawnCover: Bitmap? = null
                var face: CardLook.Shown? = null
                var lyricAt: Pair<String, Int>? = null
                var lineAt: CardLook.LineNow? = null
                var tick: kotlinx.coroutines.Job? = null
                var settle: kotlinx.coroutines.Job? = null
                fun lyricPos(s: PlayerState): Long = s.track?.let { s.playback.heardAt(android.os.SystemClock.elapsedRealtime()) - shiftOf(it.id) } ?: 0L
                // ([l]: the frame's lyrics, timed)
                fun cardBody(f: Frame, w: WidgetSnapshot, l: LyricsFor?) =
                    NowPlayingCard.body(app, f.mode, w, CardLive(l, lyricPos(state.value), f.next, f.from))
                fun trans(f: Frame) = (f.lyr as? LyricsFor.Found)?.lyrics?.hasTrans == true
                // the lyrics' lines as the player's preview has them, made again only for other lyrics
                var lineSrc: Lyrics? = null
                var lineShown: List<com.oneuibook.siren.next.lyrics.LyricsTimeline.Shown> = emptyList()
                fun lineNow(s: PlayerState, l: LyricsFor?): CardLook.LineNow? {
                    val ly = (l as? LyricsFor.Found)?.lyrics?.takeIf { it.synced } ?: return null
                    if (ly !== lineSrc) { lineSrc = ly; lineShown = com.oneuibook.siren.next.lyrics.LyricsTimeline.shown(ly, sing = false, preview = true) }
                    return CardLook.lineAt(lineShown, lyricPos(s))
                }
                val power = app.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
                val asked = java.util.concurrent.atomic.AtomicInteger()
                /** Set below: the widgets drawn again without the scroll, soon. */
                var settleSoon: () -> Unit = {}
                /**
                 * Every widget drawn again: [w] with its cover [cover], the lyric line [lineAt], the card's [body];
                 * [scroll]: the cards' lyrics brought to the line sung now (each card for its height; [lyricAt] then
                 * that line). True when a list was brought to a line (the widgets are drawn again without it soon).
                 * What is drawn is what stands as it is asked; one begun is sent and seen to its end, whoever asked for it
                 * (a clock ended meanwhile), as when it was made here in one go. One still waiting as a newer one is asked for is
                 * left out, the newer one has all of it; never one that brings a list to its line.
                 */
                suspend fun draw(w: WidgetSnapshot, cover: Bitmap?, body: CardLook.Body, trans: Boolean, scroll: Boolean): Boolean = withContext(NonCancellable) {
                    val lines = (body as? CardLook.Body.Lyrics)?.takeIf { scroll && it.lines.isNotEmpty() }
                    if (lines != null) lyricAt = w.key to lines.at
                    val line = lineAt
                    val mine = asked.incrementAndGet()
                    val scrolled = withContext(lane) {
                        if (lines == null && asked.get() != mine) return@withContext false
                        com.oneuibook.siren.next.ci.OffScreen.widgets {
                            val ids = WidgetShape.ids(app)
                            if (ids.isEmpty()) return@withContext null
                            val m = AppWidgetManager.getInstance(app)
                            val rows = ids.groupBy { id -> if (lines != null) CardLook.scrollTo(lines, NowPlayingCard.heightDp(app, id)) else -1 }
                            for ((row, some) in rows) runCatching { m.updateAppWidget(some.toIntArray(), sized(app, WidgetDrawing(w, cover, line, trans, body, row))) }
                            rows.keys.any { it >= 0 }
                        }
                    }
                    // (no widget there: no list was brought to the line)
                    if (scrolled == null && lines != null) lyricAt = null
                    if (scrolled == true) settleSoon()
                    scrolled == true
                }
                suspend fun again() {
                    val l = drawn?.let { timed.of(state.value, it.lyr) }
                    val f = drawn ?: return
                    draw(kept, drawnCover, cardBody(f, kept, l), trans(f), scroll = false)
                }
                settleSoon = {
                    settle?.cancel()
                    // (the screen off by then: the screen coming on draws them without it)
                    settle = scope.launch { delay(SETTLE_MS); if (!waits(power?.isInteractive != false, kept.playing, ::importance)) again() }
                }
                suspend fun none(): Boolean = withContext(lane) { WidgetShape.ids(app).isEmpty() }
                suspend fun widest(): Int = withContext(lane) { WidgetShape.widestPx(app, WidgetShape.ids(app)) }
                // the played part, moved on by itself while the song plays (a widget has no progress that runs alone)
                var playedTick: kotlinx.coroutines.Job? = null
                var playedAt = -1
                // the cover last written to the file, and the smaller copy of it the widget is given
                var written: Bitmap? = null
                var small: Bitmap? = null
                combine(state, art, nudge, lyrics) { s, a, n, l ->
                    val mode = CardMode.read(prefs(app))
                    Frame(WidgetSnapshot.of(s, kept) { com.oneuibook.siren.next.ytm.YtmFallback.isStandIn(it) }, s.track?.id?.let { a[it]?.cover }, n, mode,
                        s.track?.id?.let { l[it] },
                        if (mode == CardMode.QUEUE) s.upNext.take(CardLook.QUEUE_ROWS) else emptyList(),
                        if (mode == CardMode.QUEUE) s.context.name else "")
                }
                    .distinctUntilChanged { x, y -> x.snap == y.snap && x.cover === y.cover && x.nudge == y.nudge && x.mode == y.mode &&
                        x.lyr === y.lyr && x.next == y.next && x.from == y.from }
                    .conflate()
                    .collect { f ->
                        var w = f.snap
                        if (none()) {
                            // (no widget: only the words are kept, for a widget put on the home screen later)
                            tick?.cancel(); tick = null
                            playedTick?.cancel(); playedTick = null
                            settle?.cancel(); settle = null; drawn = null; drawnCover = null
                            face = null; lyricAt = null; lineAt = null
                            w.write(prefs(app)); kept = w; return@collect
                        }
                        if (waits(power?.isInteractive != false, w.playing, ::importance)) {
                            // (the screen is off: the words only; no cover made or written, nothing sent to the launcher, no
                            // clock kept; the screen coming on nudges, and all of it is brought up to date from here)
                            tick?.cancel(); tick = null
                            playedTick?.cancel(); playedTick = null
                            settle?.cancel(); settle = null
                            w.write(prefs(app)); kept = w; return@collect
                        }
                        val bmp = f.cover
                        var shown: Bitmap? = null
                        withContext(Dispatchers.IO) {
                            when {
                                bmp != null && w.hasSong && bmp === written -> { shown = small; w = WidgetSnapshot.withArt(w, w.key) }
                                bmp != null && w.hasSong -> {
                                    val s = runCatching { scaled(bmp) }.getOrNull()
                                    if (s != null && runCatching { writeCover(app, s) }.getOrDefault(false)) {
                                        written = bmp; small = s
                                        w = WidgetSnapshot.withArt(w, w.key); shown = s
                                    }
                                }
                                w.hasArt -> shown = cover(app, w)
                            }
                            w.write(prefs(app))
                        }
                        val ly = timed.of(state.value, f.lyr)
                        kept = w
                        drawn = f; drawnCover = shown
                        // (the cover-left look's line sung now, and the card: the same song, cover and ▶/⏸ with its own
                        // face, its lyrics brought to the line sung now when they come up and when the line or song is another)
                        lineAt = lineNow(state.value, ly)
                        val body = cardBody(f, w, ly)
                        val to = CardLook.shown(body)
                        val lines = body as? CardLook.Body.Lyrics
                        val at = lines?.takeIf { it.lines.isNotEmpty() }?.let { w.key to it.at }
                        val move = at != null && (at != lyricAt || face != to)
                        face = to
                        if (followed?.get() !== app) followed = java.lang.ref.WeakReference(app)
                        if (!draw(w, shown, body, trans(f), move)) { settle?.cancel(); settle = null }
                        // (the played part while the song plays: the widgets drawn again, screen on, as often as the widest
                        // would show a new pixel of it, 1 to 5 s: CardLook.playedTickMs)
                        playedAt = CardLook.playedPx(CardLook.played(w.positionAt(android.os.SystemClock.elapsedRealtime()), w.durationMs), widest())
                        if (!w.playing || w.durationMs <= 0) { playedTick?.cancel(); playedTick = null } else if (playedTick?.isActive != true) playedTick = scope.launch {
                            while (true) {
                                delay(CardLook.playedTickMs(kept.durationMs, widest()))
                                // (screen off: the clock ends too, the screen coming on starts it again)
                                if (power?.isInteractive == false) return@launch
                                val per = CardLook.played(kept.positionAt(android.os.SystemClock.elapsedRealtime()), kept.durationMs)
                                val px = CardLook.playedPx(per, widest())
                                if (px == playedAt) continue
                                playedAt = px
                                again()
                            }
                        }
                        // (the lyrics while the song plays: the cover-left look's line and the cards' lyrics face, drawn
                        // again as the next line comes)
                        val follows = w.playing && (lineAt != null || (lines != null && lines.synced))
                        if (!follows) { tick?.cancel(); tick = null } else if (tick?.isActive != true) tick = scope.launch {
                            while (true) {
                                delay(LYRIC_TICK_MS)
                                // (screen off: nothing drawn and the clock ends; the screen coming on draws the widgets
                                // again at the line sung then and starts it again)
                                if (power?.isInteractive == false) return@launch
                                val s = state.value
                                val t = s.track ?: continue
                                val l = timed.of(s, lyrics.value[t.id])
                                if (t.id.value != kept.key) continue
                                val fr = drawn ?: continue
                                val line = lineNow(s, l)
                                val b = cardBody(fr, kept, l)
                                val ls = (b as? CardLook.Body.Lyrics)?.takeIf { it.synced && it.lines.isNotEmpty() }
                                val moved = ls != null && (kept.key to ls.at) != lyricAt
                                if (line == lineAt && !moved) continue
                                lineAt = line
                                draw(kept, drawnCover, b, trans(fr), moved)
                            }
                        }
                        delay(THROTTLE_MS)
                    }
            }
        }

        /**
         * What draws every widget again from the player (plan C, 12-19): the screen coming on (the played part and the
         * lyric lines are not moved on while it is off) and power saving turned on or off (the system may have held the
         * app's steps back). A whole drawing puts the place in the song, the time left and the lyric line where they are now.
         */
        internal val RESYNC = arrayOf(Intent.ACTION_SCREEN_ON, android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)

        /** The app whose player the widgets have been drawn from ([follow]): it draws them whenever it is asked ([nudge]). */
        @Volatile private var followed: java.lang.ref.WeakReference<Context>? = null

        /** The app the resync receiver is registered with (one for each process; tests start an app for each test). */
        private var resync: java.lang.ref.WeakReference<Context>? = null

        private fun resyncOn(app: Context) {
            if (resync?.get() === app) return
            val r = object : BroadcastReceiver() {
                override fun onReceive(c: Context, i: Intent?) { if (i?.action in RESYNC) nudge() }
            }
            val f = android.content.IntentFilter().apply { RESYNC.forEach { addAction(it) } }
            // (system broadcasts: they reach a receiver that is not exported)
            runCatching { app.registerReceiver(r, f, Context.RECEIVER_NOT_EXPORTED) }.onSuccess { resync = java.lang.ref.WeakReference(app) }
        }

        private fun scaled(b: Bitmap): Bitmap {
            val s = maxOf(b.width, b.height)
            if (s <= COVER_PX) return b
            val k = COVER_PX.toFloat() / s
            return Bitmap.createScaledBitmap(b, maxOf(1, (b.width * k).toInt()), maxOf(1, (b.height * k).toInt()), true)
        }

        private fun writeCover(c: Context, b: Bitmap): Boolean {
            val f = coverFile(c)
            val tmp = File(f.parentFile, f.name + ".tmp")
            val ok = tmp.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            return ok && tmp.renameTo(f)
        }
    }
}

/**
 * A song's lyrics with the times the lyrics page gives them ([NowPlayingWidget.cardLyrics]), worked out once for what they
 * are made of and off the main thread (12-25, battery): the whole text goes to the core and back for it, about 10 ms, and the
 * widgets' lyric clock asked for it twice every 0.3 s on the main thread (docs/PLAYER_STUTTER_PLAN.md §10.3, a frame lost
 * on any screen). [startOf]: the start the user marked for a song; [shownAs]: the lyrics timed with it, on any thread.
 */
internal class TimedLyrics(private val startOf: (TrackId) -> Long, private val shownAs: (PlayerState, Lyrics, Long) -> Lyrics) {
    /** What of the player the times are made from. */
    private data class For(val id: TrackId?, val title: String?, val durationMs: Long?, val bpm: Float?, val start: Long)
    private class Made(val raw: Lyrics, val with: For, val shown: LyricsFor)
    private var made: Made? = null

    suspend fun of(s: PlayerState, l: LyricsFor?): LyricsFor? {
        if (l !is LyricsFor.Found) return l
        val start = s.track?.id?.let(startOf) ?: -1L
        val with = For(s.track?.id, s.track?.title, s.track?.durationMs, s.bpm, start)
        made?.let { if (it.raw === l.lyrics && it.with == with) return it.shown }
        val shown = withContext(Dispatchers.Default) { NowPlayingWidget.cardLyrics(s, l) { st, r -> shownAs(st, r, start) } } ?: l
        made = Made(l.lyrics, with, shown)
        return shown
    }
}

/**
 * Everything one drawing of the Siren widgets shows ([NowPlayingWidget.sized]), from one snapshot: the song [w] and its
 * cover [art], the cover-left look's lyric line [line] (null: none) and whether the lyrics have Korean lines ([trans]),
 * the card's face [body], and the row its lyrics list is brought to ([scroll]; −1: left where the user has it).
 */
internal class WidgetDrawing(val w: WidgetSnapshot, val art: Bitmap?, val line: CardLook.LineNow? = null, val trans: Boolean = false,
                             val body: CardLook.Body = CardLook.Body.Cover, val scroll: Int = -1)

/**
 * The widget's buttons (not exported: only the widget's own PendingIntents reach it). With nothing loaded yet (the
 * process was just started by the press), ▶ waits a few seconds for the last on-device queue to come back, then
 * plays it; with still nothing, the app opens nothing by itself and the press is let go.
 */
class WidgetActions : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent?) {
        val what = i?.action ?: return
        // (the user is here: the test app wakes for its widget's buttons)
        (c.applicationContext as? SirenApp)?.dormant?.wake("widget")
        // (the card's two end buttons turn the card itself, user 12-13 "위젯에서 가사랑 재생중이 나오는거야": nothing of
        // the player is needed, the face is kept and the card drawn again)
        if (what == NowPlayingWidget.ACTION_LYRICS || what == NowPlayingWidget.ACTION_QUEUE) {
            val p = NowPlayingWidget.prefs(c)
            CardMode.write(p, CardMode.pressed(CardMode.read(p), if (what == NowPlayingWidget.ACTION_LYRICS) CardMode.LYRICS else CardMode.QUEUE))
            NowPlayingWidget.nudge()
            return
        }
        val row = i?.getIntExtra(CardLook.EXTRA_ROW, -1) ?: -1
        if (what == NowPlayingWidget.ACTION_ROW && row < 0) return
        if (what != NowPlayingWidget.ACTION_TOGGLE && what != NowPlayingWidget.ACTION_NEXT && what != NowPlayingWidget.ACTION_PREVIOUS && what != NowPlayingWidget.ACTION_ROW) return
        val app = c.applicationContext as? SirenApp ?: return
        fun act(app: SirenApp, what: String) = act(app, what, row)
        if (app.store.value.track != null) { act(app, what); return }
        val pending = goAsync()
        val main = Handler(Looper.getMainLooper())
        val t0 = android.os.SystemClock.elapsedRealtime()
        fun check() {
            when {
                app.store.value.track != null -> { act(app, what); pending.finish() }
                android.os.SystemClock.elapsedRealtime() - t0 >= WAIT_MS -> pending.finish()
                else -> main.postDelayed({ check() }, STEP_MS)
            }
        }
        check()
    }

    private fun act(app: SirenApp, what: String, row: Int) {
        when (what) {
            NowPlayingWidget.ACTION_ROW -> app.playFromQueue(row)
            NowPlayingWidget.ACTION_TOGGLE -> app.play.toggle()
            NowPlayingWidget.ACTION_NEXT -> app.play.next()
            NowPlayingWidget.ACTION_PREVIOUS -> app.play.previous()
        }
    }

    companion object {
        /** How long a press with nothing loaded waits for the last queue (goAsync allows about ten seconds). */
        const val WAIT_MS = 3000L
        const val STEP_MS = 150L
    }
}

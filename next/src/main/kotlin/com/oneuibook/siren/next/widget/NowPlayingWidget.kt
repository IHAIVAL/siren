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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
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
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = stored(c, m, ids, WidgetShape.BAR)

    /** Resized: the bar or the card for its new size ([WidgetShape]). */
    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: android.os.Bundle?) =
        resized(c, m, id, WidgetShape.BAR)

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

        /** The widget's views for [w] ([art] null: the default picture), in the card's look ([CardLook.bar]). */
        fun views(c: Context, w: WidgetSnapshot, art: Bitmap?): RemoteViews =
            CardLook.bar(c, w, art, CardLook.Taps(open(c), null, action(c, ACTION_PREVIOUS, 3), action(c, ACTION_TOGGLE, 1), action(c, ACTION_NEXT, 2), null),
                w.positionAt(android.os.SystemClock.elapsedRealtime()), WidgetLook.of(c, w))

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
        internal fun nudge() { nudge.value = nudge.value + 1 }
        /** How many times the widgets were asked to be drawn again (tests). */
        internal val nudges: Int get() = nudge.value

        /** The app follows the player ([follow]): it draws every widget itself, each in the look for its size. */
        @Volatile private var following = false

        /**
         * [ids] (of a provider whose widgets are [unknown] when the launcher gives no size) drawn as the launcher asks:
         * each in the look for its size, from the snapshot written last time (the process may have just started for
         * this; the card shows it paused, its lyrics and list come with the player a moment later), then drawn again
         * from the player itself while the app runs.
         */
        internal fun stored(c: Context, m: AppWidgetManager, ids: IntArray, unknown: WidgetShape) {
            val w = WidgetSnapshot.read(prefs(c))
            val art = cover(c, w)
            val made = HashMap<WidgetShape, RemoteViews>()
            for (id in ids) runCatching {
                val shape = WidgetShape.of(c, id, unknown)
                m.updateAppWidget(id, made.getOrPut(shape) {
                    if (shape == WidgetShape.CARD) w.copy(playing = false).let { p ->
                        NowPlayingCard.views(c, p, art, NowPlayingCard.body(c, CardMode.read(prefs(c)), p, null))
                    } else plain(c, shape, w, art)
                })
            }
            nudge()
        }

        /**
         * [w] in [shape]'s look, for every look but the card's (which has its faces): the same drawing for every widget
         * of that look.
         */
        internal fun plain(c: Context, shape: WidgetShape, w: WidgetSnapshot, art: Bitmap?): RemoteViews = when (shape) {
            WidgetShape.BAR -> views(c, w, art)
            WidgetShape.SQUARE -> CardLook.square(c, w, art, smallTaps(c), w.positionAt(android.os.SystemClock.elapsedRealtime()), WidgetLook.of(c, w))
            WidgetShape.MINI -> CardLook.mini(c, w, art, smallTaps(c), w.positionAt(android.os.SystemClock.elapsedRealtime()), WidgetLook.of(c, w))
            // (the lyric line comes with the player: CardLook.side drawn by follow)
            WidgetShape.SIDE -> side(c, w, art, null, CardLook.lineFit(0, CardLyricSize.dp(c), false), 0)
            WidgetShape.CARD -> error("the card is drawn with its face")
        }

        /** The looks two cells wide: the widget opens the app, ▶/⏸ and ⏭. */
        private fun smallTaps(c: Context) = CardLook.Taps(open(c), null, null, action(c, ACTION_TOGGLE, 1), action(c, ACTION_NEXT, 2), null)

        /** The cover-left look ([CardLook.side]) [widthDp] wide: the bar's buttons, and the lyric line opens the app's lyrics page. */
        internal fun side(c: Context, w: WidgetSnapshot, art: Bitmap?, now: CardLook.LineNow?, fit: CardLook.LineFit, widthDp: Int): RemoteViews =
            CardLook.side(c, w, art, CardLook.Taps(open(c), null, action(c, ACTION_PREVIOUS, 3), action(c, ACTION_TOGGLE, 1), action(c, ACTION_NEXT, 2), null,
                lyricsOpen = NowPlayingCard.open(c, WidgetOpen.ACTION_LYRICS, 11)), now, fit, widthDp, w.positionAt(android.os.SystemClock.elapsedRealtime()),
                look = WidgetLook.of(c, w))

        /**
         * A widget resized (user 12-14 "4×1 4×4가 따로가 아니라 걍 사이즈 변경으로"): while the app follows the player it
         * is drawn again from the player at once, in its new look (a card's lyrics brought to the line sung now);
         * otherwise from the snapshot.
         */
        internal fun resized(c: Context, m: AppWidgetManager, id: Int, unknown: WidgetShape) {
            if (following) nudge() else stored(c, m, intArrayOf(id), unknown)
        }

        /**
         * Follows the player for as long as the app runs: each change of the song, its cover or ▶/⏸ is written to the
         * snapshot (and the cover file, off the main thread) and drawn, at most every [THROTTLE_MS], each widget in the
         * look for its size ([WidgetShape]). With no widget on the home screen nothing is written.
         */

        /** [lyr], [next], [from]: what the card's lyrics and queue faces show (null / empty on the other faces: no redraw for them). */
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
         * [lyrics]: the songs' lyrics as the app has them; [shownAs]: a song's lyrics with the times the lyrics page
         * gives them ([cardLyrics]); [shiftOf]: a song's own lyric offset (the card's lyrics face follows the song as
         * the lyrics page does). [scope] runs on the main thread ([CardLook.glyph]).
         */
        fun follow(c: Context, scope: CoroutineScope, state: StateFlow<PlayerState>, art: StateFlow<Map<TrackId, Art>>,
                   lyrics: StateFlow<Map<TrackId, LyricsFor>>, shownAs: (PlayerState, Lyrics) -> Lyrics, shiftOf: (TrackId) -> Long) {
            val app = c.applicationContext
            following = true
            resyncOn(app)
            scope.launch {
                var kept = WidgetSnapshot.read(prefs(app))
                // (the card as the launcher's widget list shows it: once for each start of the app)
                NowPlayingCard.preview(app, kept, withContext(Dispatchers.IO) { cover(app, kept) })
                // the card: the face it was drawn with last (lyrics that come up are brought to their line), the lyric
                // line its list was brought to last (the list is moved only for another line: in between it is the
                // user's to scroll), and the look for the next line
                var face: CardLook.Shown? = null
                var lyricAt: Pair<String, Int>? = null
                var tick: kotlinx.coroutines.Job? = null
                // what the cards were drawn from last, and the card drawn again from it without the list's scroll
                // ([SETTLE_MS]) after each drawing that had one
                var drawn: Frame? = null
                var drawnCover: Bitmap? = null
                var settle: kotlinx.coroutines.Job? = null
                fun lyricPos(s: PlayerState): Long = s.track?.let { s.playback.heardAt(android.os.SystemClock.elapsedRealtime()) - shiftOf(it.id) } ?: 0L
                fun cardBody(f: Frame, w: WidgetSnapshot) =
                    NowPlayingCard.body(app, f.mode, w, CardLive(cardLyrics(state.value, f.lyr, shownAs), lyricPos(state.value), f.next, f.from))
                fun settleSoon() {
                    settle?.cancel()
                    settle = scope.launch {
                        delay(SETTLE_MS)
                        val f = drawn ?: return@launch
                        val body = cardBody(f, kept)
                        for (id in WidgetShape.placed(app)[WidgetShape.CARD]) runCatching {
                            AppWidgetManager.getInstance(app).updateAppWidget(id, NowPlayingCard.views(app, kept, drawnCover, body))
                        }
                    }
                }
                // the played part, moved on by itself while the song plays (a widget has no progress that runs alone)
                var playedTick: kotlinx.coroutines.Job? = null
                var playedAt = -1
                val power = app.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
                // the cover last written to the file, and the smaller copy of it the widget is given
                var written: Bitmap? = null
                var small: Bitmap? = null
                // the widgets drawn as cards last time: one that has just become a card (resized) has its lyrics brought
                // to the line sung now, as a card whose lyrics come up
                var wereCards = emptySet<Int>()
                // the two-row widgets (plan A): whether there are any (their lyrics are followed only then), the lyric
                // line they show, and the lyrics' lines as the player's preview has them (made again only for other lyrics)
                var linesPlaced = false
                var lineAt: CardLook.LineNow? = null
                var lineSrc: Lyrics? = null
                var lineShown: List<com.oneuibook.siren.next.lyrics.LyricsTimeline.Shown> = emptyList()
                fun lineNow(s: PlayerState, l: LyricsFor?): CardLook.LineNow? {
                    val ly = (cardLyrics(s, l, shownAs) as? LyricsFor.Found)?.lyrics?.takeIf { it.synced } ?: return null
                    if (ly !== lineSrc) { lineSrc = ly; lineShown = com.oneuibook.siren.next.lyrics.LyricsTimeline.shown(ly, sing = false, preview = true) }
                    return CardLook.lineAt(lineShown, lyricPos(s))
                }
                fun lineFit(id: Int, l: LyricsFor?) = CardLook.lineFit(NowPlayingCard.heightDp(app, id), CardLyricSize.dp(app),
                    (l as? LyricsFor.Found)?.lyrics?.hasTrans == true)
                combine(state, art, nudge, lyrics) { s, a, n, l ->
                    val mode = CardMode.read(prefs(app))
                    Frame(WidgetSnapshot.of(s, kept) { com.oneuibook.siren.next.ytm.YtmFallback.isStandIn(it) }, s.track?.id?.let { a[it]?.cover }, n, mode,
                        if (mode == CardMode.LYRICS || linesPlaced) s.track?.id?.let { l[it] } else null,
                        if (mode == CardMode.QUEUE) s.upNext.take(CardLook.QUEUE_ROWS) else emptyList(),
                        if (mode == CardMode.QUEUE) s.context.name else "")
                }
                    .distinctUntilChanged { x, y -> x.snap == y.snap && x.cover === y.cover && x.nudge == y.nudge && x.mode == y.mode &&
                        x.lyr === y.lyr && x.next == y.next && x.from == y.from }
                    .conflate()
                    .collect { f ->
                        var w = f.snap
                        val placed = WidgetShape.placed(app)
                        val cards = placed[WidgetShape.CARD]
                        linesPlaced = placed[WidgetShape.SIDE].isNotEmpty()
                        if (placed.isEmpty()) {
                            // (no widget: only the words are kept, for a widget put on the home screen later)
                            tick?.cancel(); tick = null
                            playedTick?.cancel(); playedTick = null
                            settle?.cancel(); settle = null; drawn = null; drawnCover = null; wereCards = emptySet()
                            lineAt = null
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
                        kept = w
                        // (the looks without faces: one drawing each for all widgets of that look)
                        for (shape in WidgetShape.entries) if (shape != WidgetShape.CARD && shape != WidgetShape.SIDE) placed[shape].takeIf { it.isNotEmpty() }?.let { ids ->
                            runCatching { AppWidgetManager.getInstance(app).updateAppWidget(ids, plain(app, shape, w, shown)) }
                        }
                        // (the two-row widgets, plan A: each with the lyric line sung now, set for its height)
                        val lineLyr = f.lyr ?: state.value.track?.takeIf { it.id.value == w.key }?.id?.let { lyrics.value[it] }
                        lineAt = if (linesPlaced) lineNow(state.value, lineLyr) else null
                        for (id in placed[WidgetShape.SIDE]) runCatching {
                            AppWidgetManager.getInstance(app).updateAppWidget(id, side(app, w, shown, lineAt, lineFit(id, lineLyr), WidgetShape.widthDp(app, id)))
                        }
                        // (the card widget, user 12-13: the same song, cover and ▶/⏸, with its own look)
                        var follows = false
                        if (cards.isNotEmpty()) {
                            drawn = f; drawnCover = shown
                            val body = cardBody(f, w)
                            val to = CardLook.shown(body)
                            val lines = body as? CardLook.Body.Lyrics
                            val at = lines?.takeIf { it.lines.isNotEmpty() }?.let { w.key to it.at }
                            // (the list goes to the line sung now when the lyrics come up and when the line or song is another)
                            val move = at != null && (at != lyricAt || face != to)
                            follows = lines != null && lines.synced && w.playing
                            var scrolled = false
                            for (id in cards) runCatching {
                                val row = if (at != null && lines != null && (move || id !in wereCards)) CardLook.scrollTo(lines, NowPlayingCard.heightDp(app, id)) else -1
                                if (row >= 0) scrolled = true
                                AppWidgetManager.getInstance(app).updateAppWidget(id, NowPlayingCard.views(app, w, shown, body, row))
                            }
                            face = to; lyricAt = at
                            // (a drawing without a scroll takes the place of one with: a settle still waiting has nothing left to do)
                            if (scrolled) settleSoon() else { settle?.cancel(); settle = null }
                        } else { face = null; lyricAt = null; settle?.cancel(); settle = null; drawn = null; drawnCover = null }
                        wereCards = cards.toSet()
                        // (the played part while the song plays: only its length is sent, screen on, as often as the widest
                        // widget would show a new pixel of it, 1 to 5 s: CardLook.playedTickMs)
                        playedAt = CardLook.playedPx(CardLook.played(w.positionAt(android.os.SystemClock.elapsedRealtime()), w.durationMs), WidgetShape.widestPx(app, placed.all))
                        if (!w.playing || w.durationMs <= 0) { playedTick?.cancel(); playedTick = null } else if (playedTick?.isActive != true) playedTick = scope.launch {
                            while (true) {
                                delay(CardLook.playedTickMs(kept.durationMs, WidgetShape.widestPx(app, WidgetShape.placed(app).all)))
                                if (power?.isInteractive == false) continue
                                val now = WidgetShape.placed(app)
                                val wide = WidgetShape.widestPx(app, now.all)
                                val per = CardLook.played(kept.positionAt(android.os.SystemClock.elapsedRealtime()), kept.durationMs)
                                val px = CardLook.playedPx(per, wide)
                                if (px == playedAt) continue
                                playedAt = px
                                runCatching {
                                    // (each widget the step of the layout it was drawn with; one just resized is drawn whole by its nudge)
                                    val m = AppWidgetManager.getInstance(app)
                                    for (shape in WidgetShape.entries) now[shape].takeIf { it.isNotEmpty() }?.let { m.partiallyUpdateAppWidget(it, CardLook.playedStep(app, shape, per)) }
                                }
                            }
                        }
                        // (the lyrics while the song plays, on the cards' lyrics face and the two-row widgets: only the
                        // lines are sent again, as the next one comes)
                        if (lineAt != null && w.playing) follows = true
                        if (!follows) { tick?.cancel(); tick = null } else if (tick?.isActive != true) tick = scope.launch {
                            while (true) {
                                delay(LYRIC_TICK_MS)
                                // (screen off: no lines sent; the screen coming on draws the widgets again at the line sung then)
                                if (power?.isInteractive == false) continue
                                val s = state.value
                                val t = s.track ?: continue
                                if (t.id.value != kept.key) continue
                                val l = lyrics.value[t.id]
                                val now = WidgetShape.placed(app)
                                if (now[WidgetShape.SIDE].isNotEmpty()) {
                                    val line = lineNow(s, l)
                                    if (line != null && line != lineAt) {
                                        lineAt = line
                                        // (the whole look: the line's place comes or goes with the lyrics)
                                        val cover = cover(app, kept)
                                        for (id in now[WidgetShape.SIDE]) runCatching {
                                            AppWidgetManager.getInstance(app).updateAppWidget(id, side(app, kept, cover, line, lineFit(id, l), WidgetShape.widthDp(app, id)))
                                        }
                                    }
                                }
                                if (now[WidgetShape.CARD].isEmpty() || CardMode.read(prefs(app)) != CardMode.LYRICS) continue
                                val ly = (cardLyrics(s, l, shownAs) as? LyricsFor.Found)?.lyrics ?: continue
                                val lines = CardLines.of(ly, lyricPos(s))
                                if (!lines.synced || lines.lines.isEmpty() || (kept.key to lines.at) == lyricAt) continue
                                lyricAt = kept.key to lines.at
                                val step = CardLook.Body.Lyrics(lines.lines, lines.at, true, size = CardLyricSize.dp(app))
                                for (id in now[WidgetShape.CARD]) runCatching {
                                    AppWidgetManager.getInstance(app).partiallyUpdateAppWidget(id,
                                        CardLook.lyricStep(app, step, CardLook.scrollTo(step, NowPlayingCard.heightDp(app, id)), WidgetLook.of(app, kept).ink))
                                }
                                settleSoon()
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
 * The widget's buttons (not exported: only the widget's own PendingIntents reach it). With nothing loaded yet (the
 * process was just started by the press), ▶ waits a few seconds for the last on-device queue to come back, then
 * plays it; with still nothing, the app opens nothing by itself and the press is let go.
 */
class WidgetActions : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent?) {
        val what = i?.action ?: return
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

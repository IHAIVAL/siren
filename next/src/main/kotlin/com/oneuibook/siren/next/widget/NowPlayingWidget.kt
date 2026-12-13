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
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.Art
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
 * the rest opens the app. It is drawn from a [WidgetSnapshot] kept in the app's preferences, never from the player
 * directly, so it can be drawn when the app's process is not running.
 */
class NowPlayingWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) {
        // (the process may have just started for this: the snapshot written last time is what is shown)
        val w = WidgetSnapshot.read(prefs(c))
        val v = views(c, w, cover(c, w))
        for (id in ids) m.updateAppWidget(id, v)
        // (a widget just put on the home screen while the app runs: drawn again from the player itself)
        nudge()
    }

    companion object {
        const val ACTION_TOGGLE = "com.oneuibook.siren.next.widget.TOGGLE"
        const val ACTION_NEXT = "com.oneuibook.siren.next.widget.NEXT"
        const val ACTION_PREVIOUS = "com.oneuibook.siren.next.widget.PREVIOUS"
        /** The cover kept for the widget, at most this many pixels a side (RemoteViews bitmaps are copied across processes). */
        const val COVER_PX = 256
        /** At most one redraw this often; the last state always gets drawn (B-4 throttle). */
        const val THROTTLE_MS = 400L

        fun prefs(c: Context) = c.getSharedPreferences(WidgetSnapshot.PREFS, Context.MODE_PRIVATE)
        fun coverFile(c: Context) = File(File(c.filesDir, "widget").apply { mkdirs() }, "cover.png")

        internal fun cover(c: Context, w: WidgetSnapshot): Bitmap? =
            if (!w.hasArt) null else runCatching { BitmapFactory.decodeFile(coverFile(c).path) }.getOrNull()

        /** The widget's views for [w] ([art] null: the default picture). */
        fun views(c: Context, w: WidgetSnapshot, art: Bitmap?): RemoteViews {
            val v = RemoteViews(c.packageName, R.layout.widget_now_playing)
            if (w.hasSong) {
                v.setTextViewText(R.id.widget_title, w.title)
                v.setTextViewText(R.id.widget_artist, w.artist)
            } else {
                v.setTextViewText(R.id.widget_title, c.getString(R.string.widget_nothing_playing))
                v.setTextViewText(R.id.widget_artist, c.getString(R.string.widget_open_app))
            }
            if (art != null) v.setImageViewBitmap(R.id.widget_art, art) else v.setImageViewResource(R.id.widget_art, R.drawable.widget_art_default)
            v.setImageViewResource(R.id.widget_toggle, if (w.playing) R.drawable.widget_pause else R.drawable.widget_play)
            v.setContentDescription(R.id.widget_toggle, c.getString(if (w.playing) R.string.widget_pause else R.string.widget_play))
            v.setOnClickPendingIntent(R.id.widget_toggle, action(c, ACTION_TOGGLE, 1))
            v.setOnClickPendingIntent(R.id.widget_next, action(c, ACTION_NEXT, 2))
            v.setOnClickPendingIntent(R.id.widget_prev, action(c, ACTION_PREVIOUS, 3))
            v.setOnClickPendingIntent(R.id.widget_open, open(c))
            return v
        }

        /** An explicit, immutable intent to the app's own, not exported, receiver. */
        internal fun action(c: Context, what: String, code: Int): PendingIntent =
            PendingIntent.getBroadcast(c, code, Intent(what).setClass(c, WidgetActions::class.java).setPackage(c.packageName),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        private fun open(c: Context): PendingIntent =
            PendingIntent.getActivity(c, 4, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        private fun ids(c: Context): IntArray = runCatching {
            AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c, NowPlayingWidget::class.java))
        }.getOrDefault(IntArray(0))

        /**
         * Follows the player for as long as the app runs: each change of the song, its cover or ▶/⏸ is written to the
         * snapshot (and the cover file, off the main thread) and drawn, at most every [THROTTLE_MS]. With no widget
         * on the home screen nothing is written.
         */
        /** Asks a running app to draw the widget again ([NowPlayingWidget.onUpdate]). */
        private val nudge = kotlinx.coroutines.flow.MutableStateFlow(0)
        internal fun nudge() { nudge.value = nudge.value + 1 }

        private class Frame(val snap: WidgetSnapshot, val cover: Bitmap?, val nudge: Int)

        fun follow(c: Context, scope: CoroutineScope, state: StateFlow<PlayerState>, art: StateFlow<Map<TrackId, Art>>) {
            val app = c.applicationContext
            scope.launch {
                var kept = WidgetSnapshot.read(prefs(app))
                // (the card as the launcher's widget list shows it: once for each start of the app)
                withContext(Dispatchers.IO) { NowPlayingCard.preview(app, kept) }
                // the cover last written to the file, and the smaller copy of it the widget is given
                var written: Bitmap? = null
                var small: Bitmap? = null
                combine(state, art, nudge) { s, a, n -> Frame(WidgetSnapshot.of(s, kept), s.track?.id?.let { a[it]?.cover }, n) }
                    .distinctUntilChanged { x, y -> x.snap == y.snap && x.cover === y.cover && x.nudge == y.nudge }
                    .conflate()
                    .collect { f ->
                        var w = f.snap
                        val ids = ids(app)
                        val cards = NowPlayingCard.ids(app)
                        if (ids.isEmpty() && cards.isEmpty()) {
                            // (no widget: only the words are kept, for a widget put on the home screen later)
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
                        if (ids.isNotEmpty()) runCatching { AppWidgetManager.getInstance(app).updateAppWidget(ids, views(app, w, shown)) }
                        // (the card widget, user 12-13: the same song, cover and ▶/⏸, with its own look)
                        if (cards.isNotEmpty()) runCatching { AppWidgetManager.getInstance(app).updateAppWidget(cards, NowPlayingCard.views(app, w, shown)) }
                        delay(THROTTLE_MS)
                    }
            }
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
        if (what != NowPlayingWidget.ACTION_TOGGLE && what != NowPlayingWidget.ACTION_NEXT && what != NowPlayingWidget.ACTION_PREVIOUS) return
        val app = c.applicationContext as? SirenApp ?: return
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

    private fun act(app: SirenApp, what: String) {
        when (what) {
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

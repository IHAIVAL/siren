package com.oneuibook.prism

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.RemoteViews

/**
 * Home screen widget (PLAN M5, user 2026-12-01 F1 list #19): the playing song's cover, title and artist with previous,
 * play / pause and next. The buttons go the notification's way (PlaybackService's toggle / prev / next); a tap
 * elsewhere opens the app. Updated when the notification is (PlaybackService.post) and when the player's state changes
 * for Spotify played elsewhere; never on a timer.
 */
class NowPlayingWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) {
        lastShown = null
        push(c, m, ids)
    }

    companion object {
        /** What the widgets show now (null: draw them again). */
        private var lastShown: String? = null
        private const val ART_PX = 256

        /** The widgets' content for the playing song (or the empty state); public for tests. */
        @JvmStatic
        fun build(c: Context, t: Player.Track?, playing: Boolean, art: Bitmap?): RemoteViews {
            val v = RemoteViews(c.packageName, R.layout.widget_now_playing)
            val open = PendingIntent.getActivity(c, 20, Intent(c, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            v.setOnClickPendingIntent(R.id.widget_root, open)
            if (t == null) {
                v.setTextViewText(R.id.widget_title, c.getString(R.string.widget_empty))
                v.setTextViewText(R.id.widget_artist, c.getString(R.string.widget_empty_sub))
                v.setImageViewResource(R.id.widget_art, R.drawable.ic_stat_note)
                v.setImageViewResource(R.id.widget_play, R.drawable.ic_stat_play)
                v.setContentDescription(R.id.widget_play, c.getString(R.string.widget_play))
                // nothing to control: every part opens the app
                for (id in intArrayOf(R.id.widget_prev, R.id.widget_play, R.id.widget_next)) v.setOnClickPendingIntent(id, open)
                return v
            }
            v.setTextViewText(R.id.widget_title, t.name ?: "")
            v.setTextViewText(R.id.widget_artist, t.artist ?: "")
            if (art != null) v.setImageViewBitmap(R.id.widget_art, small(art)) else v.setImageViewResource(R.id.widget_art, R.drawable.ic_stat_note)
            v.setImageViewResource(R.id.widget_play, if (playing) R.drawable.ic_stat_pause else R.drawable.ic_stat_play)
            v.setContentDescription(R.id.widget_play, c.getString(if (playing) R.string.widget_pause else R.string.widget_play))
            v.setOnClickPendingIntent(R.id.widget_prev, action(c, "prev", 21))
            v.setOnClickPendingIntent(R.id.widget_play, action(c, "toggle", 22))
            v.setOnClickPendingIntent(R.id.widget_next, action(c, "next", 23))
            return v
        }

        private fun action(c: Context, a: String, code: Int): PendingIntent =
            PendingIntent.getForegroundService(c, code, Intent(c, LocalMusic.PlaybackService::class.java).setAction(a), PendingIntent.FLAG_IMMUTABLE)

        /** The cover at most [ART_PX] across (the widget's views travel through a binder with a size limit). */
        private fun small(b: Bitmap): Bitmap {
            val s = minOf(1f, ART_PX / maxOf(b.width, b.height).toFloat())
            return if (s >= 1f) b else Bitmap.createScaledBitmap(b, maxOf(1, (b.width * s).toInt()), maxOf(1, (b.height * s).toInt()), true)
        }

        /** Brings the widgets up to the player's state, if anything they show changed (and only if there are any). */
        @JvmStatic
        fun update(c: Context?) {
            if (c == null) return
            val t = Player.track
            val art = t?.let { Img.cached(it.art) }
            val shown = if (t == null) "-" else "${t.id}|${t.name}|${t.artist}|${Player.playing}|${System.identityHashCode(art)}"
            if (shown == lastShown) return
            lastShown = shown
            // the Quick Settings tile shows the same (F1): it asks for its state when it's on screen
            try { android.service.quicksettings.TileService.requestListeningState(c, ComponentName(c, PlayTile::class.java)) } catch (_: Exception) {}
            val m = AppWidgetManager.getInstance(c) ?: return
            val ids = try { m.getAppWidgetIds(ComponentName(c, NowPlayingWidget::class.java)) } catch (_: Exception) { return }
            if (ids.isEmpty()) return
            if (t != null && art == null && t.art != null) Img.load(t.art) { b -> if (b != null && Player.track === t) { lastShown = null; update(c) } }
            push(c, m, ids)
        }

        private fun push(c: Context, m: AppWidgetManager, ids: IntArray) {
            val t = Player.track
            try { m.updateAppWidget(ids, build(c, t, Player.playing, t?.let { Img.cached(it.art) })) } catch (_: Exception) {}
        }
    }
}

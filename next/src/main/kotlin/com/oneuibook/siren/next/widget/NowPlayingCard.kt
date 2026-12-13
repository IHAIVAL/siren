package com.oneuibook.siren.next.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.SystemClock
import android.widget.RemoteViews
import com.oneuibook.siren.next.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The card widget (user 12-13 "위젯 구현 시작하자", from the user's own picture): the bar widget's song, cover and
 * ▶/⏸ ([WidgetSnapshot], [NowPlayingWidget.follow] draws both), drawn as [CardLook] has it, with two more buttons:
 * the lyrics and 이어서 재생, which open the player there ([WidgetOpen]).
 */
class NowPlayingCard : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) {
        // (the process may have just started for this: the snapshot written last time is what is shown, paused)
        val w = WidgetSnapshot.read(NowPlayingWidget.prefs(c)).copy(playing = false)
        val v = views(c, w, NowPlayingWidget.cover(c, w))
        for (id in ids) m.updateAppWidget(id, v)
        // (while the app runs: drawn again from the player itself)
        NowPlayingWidget.nudge()
    }

    companion object {
        fun ids(c: Context): IntArray = runCatching {
            AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c, NowPlayingCard::class.java))
        }.getOrDefault(IntArray(0))

        /** The card for [w] now, with its buttons. With no song every part opens the app. */
        fun views(c: Context, w: WidgetSnapshot, art: Bitmap?): RemoteViews {
            val now = SystemClock.elapsedRealtime()
            val app = open(c, WidgetOpen.ACTION_PLAYER, 10)
            val taps = if (!w.hasSong) CardLook.Taps(app, app, app, app, app, app) else CardLook.Taps(app,
                open(c, WidgetOpen.ACTION_LYRICS, 11),
                NowPlayingWidget.action(c, NowPlayingWidget.ACTION_PREVIOUS, 3),
                NowPlayingWidget.action(c, NowPlayingWidget.ACTION_TOGGLE, 1),
                NowPlayingWidget.action(c, NowPlayingWidget.ACTION_NEXT, 2),
                open(c, WidgetOpen.ACTION_QUEUE, 12))
            return CardLook.views(c, w, art, w.positionAt(now), w.durationMs, now, taps)
        }

        /** An explicit, immutable intent to the app's own window, naming what to open there. */
        private fun open(c: Context, what: String, code: Int): PendingIntent =
            PendingIntent.getActivity(c, code, Intent(what).setClass(c, MainActivity::class.java).setPackage(c.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        /**
         * The card in the launcher's widget list (Android 15+: a picture of the real card with the last song, no
         * buttons that do anything; before that the list shows the bare layout). The system allows a few of these an
         * hour: asked once for each start of the app.
         */
        fun preview(c: Context, w: WidgetSnapshot) {
            if (Build.VERSION.SDK_INT < 35) return
            runCatching {
                val shown = w.copy(playing = false)
                val v = CardLook.views(c, shown, NowPlayingWidget.cover(c, shown), shown.positionMs, shown.durationMs, SystemClock.elapsedRealtime(), null)
                AppWidgetManager.getInstance(c).setWidgetPreview(ComponentName(c, NowPlayingCard::class.java),
                    android.appwidget.AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN, v)
            }
        }
    }
}

/**
 * What a widget's tap asks the app's window to open: the player, its lyrics page or 이어서 재생. [MainActivity] reads
 * the intent's action, the shell opens it and calls [taken].
 */
object WidgetOpen {
    const val ACTION_PLAYER = "com.oneuibook.siren.next.widget.OPEN_PLAYER"
    const val ACTION_LYRICS = "com.oneuibook.siren.next.widget.OPEN_LYRICS"
    const val ACTION_QUEUE = "com.oneuibook.siren.next.widget.OPEN_QUEUE"
    /** How long the shell waits for the last queue to come back when the tap started the app. */
    const val WAIT_MS = 3000L

    enum class Target { PLAYER, LYRICS, QUEUE }

    /** [action] read as a [Target], or null when it is none of the widget's. Pure, for tests. */
    fun target(action: String?): Target? = when (action) {
        ACTION_PLAYER -> Target.PLAYER
        ACTION_LYRICS -> Target.LYRICS
        ACTION_QUEUE -> Target.QUEUE
        else -> null
    }

    private val ask = MutableStateFlow<Target?>(null)
    val asked: StateFlow<Target?> = ask
    fun ask(t: Target) { ask.value = t }
    fun taken() { ask.value = null }
}

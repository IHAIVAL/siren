package com.oneuibook.siren.next.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.os.Build
import android.os.SystemClock
import android.widget.RemoteViews
import com.oneuibook.siren.next.MainActivity
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.state.Track
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The card widget (user 12-13 "위젯 구현 시작하자", from the user's own picture): the bar widget's song, cover and
 * ▶/⏸ ([WidgetSnapshot], [NowPlayingWidget.follow] draws both), drawn as [CardLook] has it, with two more buttons
 * that turn the card itself to its lyrics and its 계속 재생 list ([CardMode]; user 18:04 KST "위젯에서 가사랑 재생중이
 * 나오는거야"). The cover, the lyrics shown and the list's label open the app there ([WidgetOpen]).
 */
class NowPlayingCard : AppWidgetProvider() {
    // (since 12-14 THE Siren widget: the card, or the bar when it is made one row high, [WidgetShape])
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = NowPlayingWidget.stored(c, m, ids, WidgetShape.CARD)

    /** Resized: the card or the bar for its new size. */
    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: android.os.Bundle?) =
        NowPlayingWidget.resized(c, m, id, WidgetShape.CARD)

    companion object {
        /** The card entries of the widget list: 4 x 4 and (user 12-14 "사이즈별로 호출") 4 x 3, one widget. */
        internal val PROVIDERS = listOf(NowPlayingCard::class.java, NowPlayingCard43::class.java)

        fun ids(c: Context): IntArray = runCatching {
            val m = AppWidgetManager.getInstance(c)
            PROVIDERS.flatMap { m.getAppWidgetIds(ComponentName(c, it)).asList() }.toIntArray()
        }.getOrDefault(IntArray(0))

        /**
         * What the card shows above its buttons on [mode]'s face. [live] null: the player is not there yet (the
         * launcher asked for a draw as the process started), the lyrics are still looked for and the list is empty.
         * Pure but for the words it reads, for tests.
         */
        fun body(c: Context, mode: CardMode, w: WidgetSnapshot, live: CardLive?): CardLook.Body = when (mode) {
            CardMode.COVER -> CardLook.Body.Cover
            CardMode.LYRICS -> {
                val found = (live?.lyrics as? LyricsFor.Found)?.lyrics?.let { CardLines.of(it, live.lyricPosMs) }
                val size = CardLyricSize.dp(c)
                when {
                    !w.hasSong -> CardLook.Body.Lyrics(emptyList(), -1, false, note = c.getString(R.string.widget_nothing_playing))
                    found != null && found.lines.isNotEmpty() -> CardLook.Body.Lyrics(found.lines, found.at, found.synced, size = size)
                    found != null || live?.lyrics is LyricsFor.None -> CardLook.Body.Lyrics(emptyList(), -1, false, note = c.getString(R.string.lyrics_not_found))
                    else -> CardLook.Body.Lyrics(emptyList(), -1, false, note = c.getString(R.string.lyrics_looking))
                }
            }
            CardMode.QUEUE -> {
                val title = c.getString(R.string.continue_playing)
                CardLook.Body.Queue(if (live == null || live.from.isBlank()) title else title + " · " + live.from,
                    live?.upNext.orEmpty().map { CardLook.QueueRow(it.title, it.artist) }, c.getString(R.string.queue_empty))
            }
        }

        /**
         * A card's height, dp (0: the launcher does not say): how many lyric lines it has room for ([CardLook.ahead]).
         * The launcher gives the height it has upright as the largest and on its side as the smallest.
         */
        fun heightDp(c: Context, id: Int): Int = runCatching {
            val o = AppWidgetManager.getInstance(c).getAppWidgetOptions(id)
            val upright = c.resources.configuration.orientation != android.content.res.Configuration.ORIENTATION_LANDSCAPE
            o.getInt(if (upright) AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        }.getOrDefault(0)

        /**
         * The card for [w] now showing [body], with its buttons: the two at the ends turn the card, a song of the list
         * plays it, the cover (or the small song row) and the list's label open the app there. With no song the
         * transport opens the app. [scrollTo]: [CardLook.views].
         */
        fun views(c: Context, w: WidgetSnapshot, art: Bitmap?, body: CardLook.Body, scrollTo: Int = -1): RemoteViews {
            val now = SystemClock.elapsedRealtime()
            val app = open(c, WidgetOpen.ACTION_PLAYER, 10)
            val lyrics = NowPlayingWidget.action(c, NowPlayingWidget.ACTION_LYRICS, 6)
            val queue = NowPlayingWidget.action(c, NowPlayingWidget.ACTION_QUEUE, 7)
            val taps = if (!w.hasSong) CardLook.Taps(app, lyrics, app, app, app, queue) else CardLook.Taps(app, lyrics,
                NowPlayingWidget.action(c, NowPlayingWidget.ACTION_PREVIOUS, 3),
                NowPlayingWidget.action(c, NowPlayingWidget.ACTION_TOGGLE, 1),
                NowPlayingWidget.action(c, NowPlayingWidget.ACTION_NEXT, 2),
                queue, open(c, WidgetOpen.ACTION_LYRICS, 11), open(c, WidgetOpen.ACTION_QUEUE, 12), row(c))
            return CardLook.views(c, w, art, w.positionAt(now), w.durationMs, now, taps, body, scrollTo, WidgetLook.of(c, w))
        }

        /**
         * A song of the list: the list fills its place in ([CardLook.EXTRA_ROW]), so this one intent is mutable; it
         * names the app's own, not exported, receiver and nothing else can be put in its place.
         */
        private fun row(c: Context): PendingIntent =
            PendingIntent.getBroadcast(c, 5, NowPlayingWidget.button(c, NowPlayingWidget.ACTION_ROW),
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        /** An explicit, immutable intent to the app's own window, naming what to open there. */
        internal fun open(c: Context, what: String, code: Int): PendingIntent =
            PendingIntent.getActivity(c, code, Intent(what).setClass(c, MainActivity::class.java).setPackage(c.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        /**
         * The card in the launcher's widget list (Android 15+: a picture of the real card with the last song, no
         * buttons that do anything; before that the list shows the bare layout). The system allows a few of these an
         * hour: asked once for each start of the app. Main thread ([CardLook.glyph]); [art]: the cover read beforehand.
         */
        fun preview(c: Context, w: WidgetSnapshot, art: Bitmap?) {
            if (Build.VERSION.SDK_INT < 35) return
            val shown = w.copy(playing = false)
            // (each entry in the look it is put down as: the card, and since 12-19 the two-row and small looks too)
            for ((p, shape) in WidgetShape.PROVIDERS) runCatching {
                if (shape == WidgetShape.BAR) return@runCatching
                val v = if (shape == WidgetShape.CARD) CardLook.views(c, shown, art, shown.positionMs, shown.durationMs, SystemClock.elapsedRealtime(), null,
                    look = WidgetLook.of(c, shown))
                    else NowPlayingWidget.plain(c, shape, shown, art)
                AppWidgetManager.getInstance(c).setWidgetPreview(ComponentName(c, p), android.appwidget.AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN, v)
            }
        }
    }
}

/**
 * The same widget put down 4 x 3 cells (user 12-14 "같은 위젯인데 걍 사이즈별로 호출할 수 있게 하자": the launcher's app-icon
 * widget popup did not take the 4 x 4 one). Its own entry in the widget list only; drawn, resized and counted as
 * [NowPlayingCard] ([NowPlayingCard.PROVIDERS]).
 */
class NowPlayingCard43 : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = NowPlayingWidget.stored(c, m, ids, WidgetShape.CARD)

    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: android.os.Bundle?) =
        NowPlayingWidget.resized(c, m, id, WidgetShape.CARD)
}

/**
 * The same widget put down 4 x 2 cells (plan A, 12-19): the bar with the lyric line sung now under it
 * ([WidgetShape.LINE]). Its own entry in the widget list only; drawn and resized as every Siren widget ([WidgetShape]).
 */
class NowPlayingCard42 : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = NowPlayingWidget.stored(c, m, ids, WidgetShape.LINE)

    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: android.os.Bundle?) =
        NowPlayingWidget.resized(c, m, id, WidgetShape.LINE)
}

/**
 * The same widget put down 2 x 2 cells (plan B, 12-19): the cover filling it ([WidgetShape.SQUARE]); one row high the
 * cover and two buttons ([WidgetShape.MINI]). Its own entry in the widget list only.
 */
class NowPlayingCard22 : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = NowPlayingWidget.stored(c, m, ids, WidgetShape.SQUARE)

    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: android.os.Bundle?) =
        NowPlayingWidget.resized(c, m, id, WidgetShape.SQUARE)
}

/**
 * The size of the lyrics face's lines (user 12-13, a screenshot of the card on the 폴드 울트라's inner screen with
 * "가사크기 조절좀"): the line sung now, in sp, set in Settings > Lyrics beside the app's own sizes; the other lines keep
 * their part of it ([CardLook.LYRIC_NEXT] …). Kept with the card's face, so the launcher's own draw has it too.
 */
object CardLyricSize {
    private const val PREF = "card_lyric_sp"
    /** (it was a fixed 17, small on the card) */
    const val DEFAULT = 20
    const val MIN = 12
    const val MAX = 32

    fun read(p: SharedPreferences): Int = p.getInt(PREF, DEFAULT).coerceIn(MIN, MAX)

    /** Sets it and draws the cards again. */
    fun write(c: Context, sp: Int) {
        NowPlayingWidget.prefs(c).edit().putInt(PREF, sp.coerceIn(MIN, MAX)).apply()
        NowPlayingWidget.nudge()
    }

    /**
     * The size as the text takes it: dp (the launcher turns it to pixels on the screen the card is on, a foldable has
     * two), the phone's font size setting counted in here.
     */
    fun dp(c: Context): Int = Math.round(read(NowPlayingWidget.prefs(c)) * c.resources.configuration.fontScale)
}

/** The card's faces. The face is kept (one for all cards on the home screen) and outlives the process. */
enum class CardMode {
    COVER, LYRICS, QUEUE;

    companion object {
        private const val PREF = "card_mode"

        fun read(p: SharedPreferences): CardMode = p.getString(PREF, null).let { n -> entries.firstOrNull { it.name == n } } ?: COVER
        fun write(p: SharedPreferences, m: CardMode) { p.edit().putString(PREF, m.name).apply() }

        /** One of the two end buttons pressed on [now]'s face: its own face, or back to the cover when it shows already. */
        fun pressed(now: CardMode, button: CardMode): CardMode = if (now == button) COVER else button
    }
}

/**
 * What the card's lyrics and queue faces show beyond the song itself: its lyrics as the app has them and the place in
 * them (the lyrics' own time: the song's offset taken off), the songs that come next and where they play from.
 */
class CardLive(val lyrics: LyricsFor?, val lyricPosMs: Long, val upNext: List<Track>, val from: String)

/** A song's lyrics as the card shows them. Pure, for tests. */
class CardLines(val lines: List<CardLook.LyricLine>, val at: Int, val synced: Boolean) {
    companion object {
        /**
         * [ly]'s lines without credit lines and blank ones (as the player's preview drops them), and which of them is
         * sung at [posMs] (−1 before the first, and always for lyrics with no timing).
         */
        fun of(ly: Lyrics, posMs: Long): CardLines {
            val kept = ly.lines.indices.filter { !ly.lines[it].credit && ly.lines[it].text.isNotBlank() }
            val lines = kept.map { i -> ly.lines[i].let { CardLook.LyricLine(it.text.trim(), it.trans?.trim()?.takeIf { t -> t.isNotEmpty() }) } }
            if (!ly.synced) return CardLines(lines, -1, false)
            val sung = ly.lineAt(posMs)
            return CardLines(lines, kept.indexOfLast { it <= sung }, true)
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

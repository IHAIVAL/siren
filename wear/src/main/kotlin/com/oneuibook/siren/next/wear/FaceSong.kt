package com.oneuibook.siren.next.wear

import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.MonochromaticImage
import androidx.wear.watchface.complications.data.MonochromaticImageComplicationData
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import androidx.wear.watchface.complications.datasource.ComplicationDataTimeline
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.TimeInterval
import androidx.wear.watchface.complications.datasource.TimelineEntry
import com.oneuibook.siren.next.watch.WatchPlaying
import java.time.Instant

/**
 * The phone's song on the watch face, in a place the user gives it (a "complication"; docs/WATCH_PLAN.md 8): its name, with
 * the artist where there is room, or Siren's sign alone. A tap opens Siren. It never asks the phone: it shows what [NowBar]
 * was told, until that is too old, then Siren's name.
 */
class FaceSong : ComplicationDataSourceService() {
    override fun onComplicationRequest(request: ComplicationRequest, listener: ComplicationRequestListener) {
        val idle = data(this, request.complicationType, null)
        val (p, at) = kept(this) ?: return listener.onComplicationData(idle)
        val song = data(this, request.complicationType, p)
        if (idle == null || song == null) return listener.onComplicationData(null)
        listener.onComplicationDataTimeline(ComplicationDataTimeline(idle, listOf(TimelineEntry(TimeInterval(Instant.ofEpochMilli(at), Instant.ofEpochMilli(at + p.life)), song))))
    }

    override fun getPreviewData(type: ComplicationType): ComplicationData? = data(this, type, WatchPlaying("", getString(R.string.preview_title), getString(R.string.preview_artist), playing = true, session = true))

    companion object {
        private fun prefs(c: Context) = c.getSharedPreferences("face", Context.MODE_PRIVATE)

        /** What the phone plays now, for the watch face; it is drawn again if it has a place for it. */
        fun keep(c: Context, p: WatchPlaying?) {
            prefs(c).edit().apply { if (p == null) clear() else putString("song", String(p.bytes())).putLong("at", System.currentTimeMillis()) }.commit()
            runCatching { ComplicationDataSourceUpdateRequester.create(c, ComponentName(c, FaceSong::class.java)).requestUpdateAll() }
        }

        /** The song last told and when; null: none, or too long ago. */
        internal fun kept(c: Context, now: Long = System.currentTimeMillis()): Pair<WatchPlaying, Long>? {
            val p = prefs(c).getString("song", null)?.let { WatchPlaying.of(it.toByteArray()) } ?: return null
            val at = prefs(c).getLong("at", 0)
            return if (now in at until at + p.life) p to at else null
        }

        /** [p] for a place of this [type]; null [p]: nothing plays. Null: Siren has nothing for such a place. */
        internal fun data(c: Context, type: ComplicationType, p: WatchPlaying?): ComplicationData? {
            fun text(s: String) = PlainComplicationText.Builder(s).build()
            val name = c.getString(R.string.app_name)
            val title = p?.title ?: name
            val about = text(if (p == null) name else p.title + ", " + p.artist)
            val sign = MonochromaticImage.Builder(Icon.createWithResource(c, R.drawable.ic_siren)).build()
            val tap = NowBar.open(c)
            return when (type) {
                ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(text(title), about).setMonochromaticImage(sign).setTapAction(tap).build()
                ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(text(title), about).setMonochromaticImage(sign).setTapAction(tap)
                    .apply { if (p != null && p.artist.isNotEmpty()) setTitle(text(p.artist)) }.build()
                ComplicationType.MONOCHROMATIC_IMAGE -> MonochromaticImageComplicationData.Builder(sign, about).setTapAction(tap).build()
                else -> null
            }
        }
    }
}

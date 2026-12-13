package com.oneuibook.prism

import android.app.AlertDialog
import android.util.TypedValue
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Settings > Storage > liked songs made ready: the songs whose lyrics lack something (user 2026-12-02, "싱크가사
 * 못찾은놈, 정확한 번역 매치 못찾은 애들 모아서 알려줘"): no synced lyrics (or none at all), and no translation of their
 * own (none, or an engine's only). A song opens the lyrics picker for it.
 */
object PregenGaps {
    /** "Without synced lyrics N · without a translation M", worked out off the main thread, then [done] on it. */
    @JvmStatic
    fun summary(m: MainActivity, done: (String) -> Unit) {
        Spotify.IO.execute {
            val g = try { Pregen.gaps(m) } catch (_: Exception) { emptyList() }
            val s = g.count { (it.gap and Pregen.GAP_SYNC) != 0 }
            val t = g.count { (it.gap and (Pregen.GAP_TRANS or Pregen.GAP_ENGINE)) != 0 }
            val text = if (s == 0 && t == 0) m.getString(R.string.pregen_gaps_none) else m.getString(R.string.pregen_gaps_sub, s, t)
            Spotify.MAIN.post { done(text) }
        }
    }

    @JvmStatic
    fun show(m: MainActivity) {
        Spotify.IO.execute {
            val g = try { Pregen.gaps(m) } catch (_: Exception) { emptyList() }
            Spotify.MAIN.post { if (!m.isFinishing && !m.isDestroyed) dialog(m, g) }
        }
    }

    private fun dialog(m: MainActivity, gaps: List<Pregen.Gap>) {
        val pad = Ui.dp(20f)
        val root = LinearLayout(m).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, Ui.dp(4f), pad, Ui.dp(8f)) }
        lateinit var d: AlertDialog
        fun header(text: String) = root.addView(TextView(m).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            alpha = 0.75f
            setPadding(0, Ui.dp(14f), 0, Ui.dp(2f))
        })
        fun row(g: Pregen.Gap, what: String) = root.addView(TextView(m).apply {
            text = g.name + (if (g.artist.isEmpty()) "" else " — " + g.artist) + "\n" + what
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setPadding(0, Ui.dp(8f), 0, Ui.dp(8f))
            minHeight = Ui.dp(44f)
            gravity = Gravity.CENTER_VERTICAL
            val tv = TypedValue()
            if (m.theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)) setBackgroundResource(tv.resourceId)
            setOnClickListener { d.dismiss(); LyricsPick.show(m, g.track(), null) }
        })
        val noSync = gaps.filter { (it.gap and Pregen.GAP_SYNC) != 0 }
        val noTrans = gaps.filter { (it.gap and (Pregen.GAP_TRANS or Pregen.GAP_ENGINE)) != 0 }
        if (gaps.isEmpty()) root.addView(TextView(m).apply { setText(R.string.pregen_gaps_none); setPadding(0, Ui.dp(12f), 0, 0) })
        else root.addView(TextView(m).apply { setText(R.string.pregen_gaps_hint); alpha = 0.7f; setPadding(0, Ui.dp(4f), 0, 0) })
        if (noSync.isNotEmpty()) {
            header(m.getString(R.string.pregen_gaps_sync, noSync.size))
            for (g in noSync) row(g, m.getString(if ((g.gap and Pregen.GAP_LYRICS) != 0) R.string.pregen_gap_lyrics else R.string.pregen_gap_plain))
        }
        if (noTrans.isNotEmpty()) {
            header(m.getString(R.string.pregen_gaps_trans, noTrans.size))
            for (g in noTrans) row(g, m.getString(if ((g.gap and Pregen.GAP_ENGINE) != 0) R.string.pregen_gap_engine else R.string.pregen_gap_no_trans))
        }
        d = AlertDialog.Builder(m)
            .setTitle(R.string.pregen_gaps)
            .setView(ScrollView(m).apply { addView(root) })
            .setNegativeButton(R.string.cancel, null)
            .create()
        d.show()
    }
}

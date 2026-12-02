package com.oneuibook.prism

import android.app.AlertDialog
import android.content.Context
import android.net.Uri
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.Locale

/**
 * A song's lyrics written or edited by hand (from Prism 9.5 A1A6 "local lyrics & templates", upstream 0158c90): the
 * editor starts from the lyrics saved before, or from what is shown now; a .lrc / .txt file or one provider's lyrics
 * (NetEase, LRCLIB, QQ, Kugou, Namuwiki on synced timing) can be loaded as a template; the text is saved on the song as
 * a hand pick ([LyricsPin], provider [SRC_LOCAL]), so it wins over every online source, and "delete" sends the song
 * back to automatic.
 *
 * Text format: `[mm:ss.xx] line` for synced lyrics (any line with a time tag makes them synced; untimed lines are then
 * left out), plain lines otherwise; `original || translation` puts a translation under a line.
 */
object LyricsEdit {
    const val SRC_LOCAL = "local"

    private val TAG = Regex("""\[(\d+):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val OFFSET = Regex("""\[offset:\s*([+-]?\d+)]""", RegexOption.IGNORE_CASE)
    private val META = Regex("""^\[[a-zA-Z]+:[^\]]*]$""")

    /** Lyrics as editor text: timed lines with their tags, a translation after `||`. */
    @JvmStatic
    fun toText(r: Lyrics.Result?): String {
        if (r == null) return ""
        val sb = StringBuilder()
        for (l in r.lines) {
            if (l.text.isNullOrBlank() && l.trans.isNullOrBlank()) continue
            if (r.synced && l.time >= 0) sb.append('[').append(stamp(l.time)).append("] ")
            sb.append(l.text ?: "")
            val tr = l.trans
            if (!tr.isNullOrBlank()) sb.append(" || ").append(tr.trim())
            sb.append('\n')
        }
        return sb.toString().trimEnd()
    }

    private fun stamp(ms: Long): String {
        val t = maxOf(0L, ms)
        return String.format(Locale.US, "%02d:%02d.%02d", t / 60000, (t / 1000) % 60, (t % 1000) / 10)
    }

    /** Editor text as lyrics (null when nothing is left). */
    @JvmStatic
    fun parse(raw: String?): Lyrics.Result? {
        if (raw.isNullOrBlank()) return null
        val text = raw.replace("\r\n", "\n").replace('\r', '\n')
        val offset = OFFSET.find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val synced = text.lineSequence().any { TAG.find(it.trim())?.range?.first == 0 }
        val r = Lyrics.Result()
        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || META.matches(line) && TAG.find(line) == null) continue
            val cut = line.indexOf("||")
            var orig = if (cut >= 0) line.substring(0, cut).trim() else line
            val trans = if (cut >= 0) line.substring(cut + 2).trim().ifEmpty { null } else null
            if (synced) {
                val times = ArrayList<Long>()
                var m = TAG.find(orig)
                while (m != null && m.range.first == 0) {
                    times.add(maxOf(0L, ms(m) - offset))
                    orig = orig.substring(m.range.last + 1).trimStart()
                    m = TAG.find(orig)
                }
                if (times.isEmpty()) continue
                for (tm in times) r.lines.add(Lyrics.Line(tm, 0, orig, trans, null))
            } else {
                if (orig.isEmpty() && trans == null) continue
                r.lines.add(Lyrics.Line(-1, 0, orig, trans, null))
            }
        }
        if (r.lines.isEmpty()) return null
        if (synced) r.lines.sortBy { it.time }
        r.synced = synced
        return r
    }

    private fun ms(m: MatchResult): Long {
        val min = m.groupValues[1].toLong()
        val sec = m.groupValues[2].toLong()
        val f = m.groupValues[3]
        val frac = when (f.length) { 0 -> 0L; 1 -> f.toLong() * 100; 2 -> f.toLong() * 10; else -> f.substring(0, 3).toLong() }
        return min * 60000 + sec * 1000 + frac
    }

    /** True when the song's lyrics are ones saved here. */
    @JvmStatic
    fun has(c: Context?, t: Player.Track?): Boolean = LyricsPin.read(c, LyricsPin.keyOf(t))?.provider == SRC_LOCAL

    /** Saves [raw] as the song's lyrics (they win over every provider). False when there is nothing to save. */
    @JvmStatic
    fun save(c: Context, t: Player.Track, raw: String?): Boolean {
        val key = LyricsPin.keyOf(t) ?: return false
        val r = parse(raw) ?: return false
        r.source = c.getString(R.string.lyrics_local_label)
        r.pinned = true
        val done = Lyrics.finalizeEndTimes(r, t.duration)
        val cand = LyricsCandidate(SRC_LOCAL, "", t.name ?: "", t.artist ?: "", "", t.duration,
            if (done.synced) LyricsCandidate.SYNC_YES else LyricsCandidate.SYNC_NO)
        if (!LyricsPin.write(c, key, cand, done)) return false
        Lyrics.forget(c, t.id)
        return true
    }

    /** A file's text: UTF-8, else EUC-KR (old Korean .lrc files); null past 2 MB or unreadable. Worker thread. */
    @JvmStatic
    fun readFile(c: Context, uri: Uri): String? = try {
        c.contentResolver.openInputStream(uri)?.use { ins ->
            val bytes = ins.readBytes()
            if (bytes.size > 2 * 1024 * 1024) null
            else try {
                Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString().removePrefix("﻿")
            } catch (_: Exception) {
                String(bytes, Charset.forName("EUC-KR"))
            }
        }
    } catch (_: Exception) { null }

    /** Template sources: provider ids and names (Namuwiki's lines go on NetEase's timing when it has the song). */
    private val TEMPLATES = arrayOf(Lyrics.SRC_NETEASE, Lyrics.SRC_LRCLIB, Lyrics.SRC_QQ, Lyrics.SRC_KUGOU, Lyrics.SRC_NAMU)

    private fun providerName(id: String): String {
        val i = Lyrics.PROVIDER_IDS.indexOf(id)
        return if (i >= 0) Lyrics.PROVIDER_NAMES[i] else id
    }

    /** One provider's lyrics for [t] as a template. Worker thread. */
    @JvmStatic
    fun template(c: Context, t: Player.Track, id: String): Lyrics.Result? = try {
        if (id == Lyrics.SRC_NAMU) {
            val nm = Lyrics.probeNamu(t, null)
            val timing = Lyrics.probeProvider(c, t, Lyrics.SRC_NETEASE)
            Lyrics.resolveWithNamuPriority(nm, timing, Lyrics.wantNativeKorean(c))?.takeIf { it.source?.contains("Namuwiki") == true }
        } else Lyrics.probeProvider(c, t, id)
    } catch (_: Exception) { null }

    private fun check(c: Context, raw: String): String {
        val r = parse(raw) ?: return c.getString(R.string.lyrics_edit_empty)
        val n = r.lines.size
        val tr = r.lines.count { !it.trans.isNullOrBlank() }
        val base = c.getString(if (r.synced) R.string.lyrics_edit_check_synced else R.string.lyrics_edit_check_plain, n)
        return if (tr > 0) base + " · " + c.getString(R.string.lyrics_edit_check_trans, tr) else base
    }

    /** The editor for [t]; [shown] is what the lyrics pane shows now. [done] runs after a save or a delete. */
    @JvmStatic
    fun show(m: MainActivity, t: Player.Track, shown: Lyrics.Result?, done: Runnable?) {
        val saved = if (has(m, t)) LyricsPin.read(m, LyricsPin.keyOf(t))?.result else null
        val start = toText(saved ?: Lyrics.current(t.id) ?: shown)
        val pad = Ui.dp(20f)
        val root = LinearLayout(m).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, Ui.dp(4f), pad, 0) }
        val status = TextView(m).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            alpha = 0.7f
            setPadding(0, Ui.dp(4f), 0, Ui.dp(6f))
        }
        val edit = EditText(m).apply {
            setText(start)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            minLines = 8
            maxLines = 14
            gravity = Gravity.TOP or Gravity.START
            setHorizontallyScrolling(false)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            hint = m.getString(R.string.lyrics_edit_hint)
        }
        var alive = true
        fun setText(s: String) { edit.setText(s); status.text = check(m, s) }
        fun chip(label: String, onTap: () -> Unit) = TextView(m).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(Ui.ACCENT)
            setPadding(0, Ui.dp(8f), Ui.dp(18f), Ui.dp(8f))
            minHeight = Ui.dp(40f)
            gravity = Gravity.CENTER_VERTICAL
            setOnClickListener { onTap() }
        }
        val chips = LinearLayout(m).apply { orientation = LinearLayout.HORIZONTAL }
        chips.addView(chip(m.getString(R.string.lyrics_edit_template)) {
            val names = TEMPLATES.map { providerName(it) }.toTypedArray()
            AlertDialog.Builder(m).setTitle(R.string.lyrics_edit_template).setItems(names) { _, which ->
                val id = TEMPLATES[which]
                val name = names[which]
                status.text = m.getString(R.string.lyrics_edit_loading, name)
                Spotify.IO.execute {
                    val r = template(m, t, id)
                    Spotify.MAIN.post {
                        if (!alive) return@post
                        if (r == null || r.lines.isEmpty()) status.text = m.getString(R.string.lyrics_edit_none, name)
                        else { setText(toText(r)); status.text = m.getString(R.string.lyrics_edit_loaded, name, r.lines.size) }
                    }
                }
            }.setNegativeButton(R.string.cancel, null).show()
        })
        chips.addView(chip(m.getString(R.string.lyrics_edit_file)) {
            m.pickLyricsFile { uri ->
                Spotify.IO.execute {
                    val s = readFile(m, uri)
                    Spotify.MAIN.post {
                        if (!alive) return@post
                        if (s.isNullOrBlank()) status.setText(R.string.action_failed) else setText(s.trim())
                    }
                }
            }
        })
        if (shown != null && shown.lines.isNotEmpty()) chips.addView(chip(m.getString(R.string.lyrics_edit_current)) { setText(toText(Lyrics.current(t.id) ?: shown)) })
        root.addView(chips)
        root.addView(edit, LinearLayout.LayoutParams(-1, -2))
        root.addView(status)
        status.text = if (start.isEmpty()) m.getString(R.string.lyrics_edit_hint) else check(m, start)
        val b = AlertDialog.Builder(m)
            .setTitle(R.string.lyrics_edit)
            .setView(root)
            .setPositiveButton(R.string.lyrics_edit_save, null)
            .setNegativeButton(R.string.cancel, null)
        if (saved != null) b.setNeutralButton(R.string.lyrics_edit_delete) { _, _ ->
            Spotify.IO.execute {
                LyricsPick.backToAutomatic(m, t)
                Spotify.MAIN.post { Toast.makeText(m, R.string.lyrics_edit_deleted, Toast.LENGTH_SHORT).show(); done?.run() }
            }
        }
        val d = b.create()
        d.setOnDismissListener { alive = false }
        d.setOnShowListener {
            // (the dialog stays open when there is nothing to save, and says why)
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val raw = edit.text.toString()
                if (parse(raw) == null) { status.setText(R.string.lyrics_edit_empty); return@setOnClickListener }
                Spotify.IO.execute {
                    val ok = save(m, t, raw)
                    Spotify.MAIN.post {
                        Toast.makeText(m, if (ok) R.string.lyrics_edit_saved else R.string.action_failed, Toast.LENGTH_SHORT).show()
                        if (ok) { d.dismiss(); done?.run() }
                    }
                }
            }
        }
        d.show()
    }
}

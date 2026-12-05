package com.oneuibook.prism

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Settings > Debug > Self test (user 2026-12-02): one button runs every on-device check ([SelfTest]); the results
 * come in as they finish, each with its details on a tap; the report is shared as a zip, copied as text, or sent to
 * GitHub: through Siren's relay when the build has one (one tap, or by itself after each run), else with the person's
 * own token.
 */
internal class SelfTestPage(m: MainActivity) : Page(m, m.getString(R.string.selftest_title), true) {
    private var results: LinearLayout? = null
    private var runValue: TextView? = null
    private var reportGroup: LinearLayout? = null
    private var queued = false
    private val listener = Runnable {
        if (queued) return@Runnable
        queued = true
        postDelayed({ queued = false; if (isAttachedToWindow) refresh() }, 250)
    }

    init {
        back = true
        headerIcons = IntArray(0)
        setGrouped(true)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!SelfTest.listeners.contains(listener)) SelfTest.listeners.add(listener)
    }

    override fun onDetachedFromWindow() {
        SelfTest.listeners.remove(listener)
        super.onDetachedFromWindow()
    }

    override fun build() {
        val m = main
        val g = Widgets.Group(m, null)
        val r = g.row(Icons.PLAY, Ui.ACCENT, m.getString(R.string.selftest_run), runLine(), true) {
            if (SelfTest.running) return@row
            SelfTest.start(m)
        }
        runValue = r.tag as? TextView
        content.addView(g, Widgets.MW)
        content.addView(Widgets.caption(m, m.getString(R.string.selftest_note)))
        // the hidden browser Google is read through, shown while the run searches (a robot check can be answered there)
        val viewer = FrameLayout(m)
        val vg = Widgets.Group(m, null)
        val vr = vg.row(Icons.GLOBE, Ui.ACCENT, m.getString(R.string.selftest_show_browser), null, false, null)
        val tg = Widgets.Toggle(m, LyricsGoogle.viewer != null)
        tg.change = java.util.function.Consumer { on ->
            if (on) { viewer.visibility = View.VISIBLE; LyricsGoogle.viewer = viewer }
            else { LyricsGoogle.viewer = null; viewer.removeAllViews(); viewer.visibility = View.GONE }
        }
        (vr as LinearLayout).addView(tg)
        content.addView(vg, Widgets.MW)
        val vlp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(420f)).apply { setMargins(Ui.dp(18f), Ui.dp(8f), Ui.dp(18f), 0) }
        viewer.visibility = if (LyricsGoogle.viewer != null) View.VISIBLE else View.GONE
        if (LyricsGoogle.viewer != null) LyricsGoogle.viewer = viewer
        content.addView(viewer, vlp)

        val rep = LinearLayout(m).apply { orientation = LinearLayout.VERTICAL }
        reportGroup = rep
        content.addView(rep, Widgets.MW)
        val res = LinearLayout(m).apply { orientation = LinearLayout.VERTICAL }
        results = res
        content.addView(res, Widgets.MW)
        refresh()
    }

    private fun runLine(): String {
        val m = main
        if (SelfTest.running) {
            val n = SelfTest.items.count { it.status != "RUN" }
            return m.getString(R.string.selftest_running) + " · " + n + " · " + SelfTest.phase
        }
        return SelfTest.summaryLine(m)
    }

    private fun statusText(s: String): String = main.getString(when (s) {
        "PASS" -> R.string.selftest_pass
        "FAIL" -> R.string.selftest_fail
        "WARN" -> R.string.selftest_warn
        "SKIP" -> R.string.selftest_skip
        "INFO" -> R.string.selftest_info
        else -> R.string.selftest_running
    })

    private fun statusColor(s: String): Int = when (s) {
        "PASS" -> 0xFF34B565.toInt()
        "FAIL" -> 0xFFE5484D.toInt()
        "WARN" -> 0xFFF0A020.toInt()
        "RUN" -> Ui.ACCENT
        else -> Ui.text2()
    }

    private fun refresh() {
        val m = main
        runValue?.text = runLine()
        val rep = reportGroup ?: return
        rep.removeAllViews()
        if (!SelfTest.running && SelfTest.items.isNotEmpty()) {
            val g = Widgets.Group(m, m.getString(R.string.selftest_report))
            g.row(Icons.DOWNLOAD, Ui.ACCENT, m.getString(R.string.selftest_share), null, false) { share() }
            g.row(Icons.LIST, Ui.ACCENT, m.getString(R.string.selftest_copy), null, false) {
                val cm = m.getSystemService(ClipboardManager::class.java)
                cm?.setPrimaryClip(ClipData.newPlainText("Siren self test", SelfTest.markdown()))
                Toast.makeText(m, R.string.copied, Toast.LENGTH_SHORT).show()
            }
            val relay = SelfTest.hasRelay()
            val up = when (val u = SelfTest.upload) {
                null -> if (relay) m.getString(R.string.selftest_send_ready)
                    else if (SelfTest.hasToken(m)) m.getString(R.string.selftest_upload_ready) else m.getString(R.string.selftest_no_token)
                "uploading" -> m.getString(if (relay) R.string.selftest_sending else R.string.selftest_uploading)
                "ok" -> m.getString(if (relay) R.string.selftest_sent else R.string.selftest_uploaded) + when (SelfTest.relayNotice) {
                    "budget80" -> " · " + m.getString(R.string.selftest_notice_budget80)
                    "budget" -> " · " + m.getString(R.string.selftest_notice_budget)
                    "credit" -> " · " + m.getString(R.string.selftest_notice_credit)
                    else -> ""
                }
                else -> u
            }
            g.row(Icons.LINK, Ui.ACCENT, m.getString(if (relay) R.string.selftest_send else R.string.selftest_upload), up, true) {
                val url = SelfTest.uploadUrl
                if (SelfTest.upload == "ok" && url != null) {
                    try { m.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Exception) {}
                } else if (!SelfTest.canSend(m)) editToken() else SelfTest.uploadNow(m)
            }
            rep.addView(g, Widgets.MW)
        }
        // with the relay nobody needs a token: the token row only stays for one already set
        val relay = SelfTest.hasRelay()
        val tg = Widgets.Group(m, m.getString(R.string.selftest_github))
        if (!relay || SelfTest.hasToken(m)) {
            tg.row(Icons.KEY, Ui.ACCENT, m.getString(R.string.selftest_token), m.getString(if (SelfTest.hasToken(m)) R.string.selftest_token_set else R.string.not_set), true) { editToken() }
        }
        Settings.toggleRow(tg, Icons.CLOCK, m.getString(if (relay) R.string.selftest_send_auto else R.string.selftest_auto), SelfTest.PREF_AUTO, true, null)
        rep.addView(tg, Widgets.MW)
        rep.addView(Widgets.caption(m, m.getString(if (relay) R.string.selftest_relay_note else R.string.selftest_github_note, SelfTest.REPO, SelfTest.BRANCH)))

        val res = results ?: return
        res.removeAllViews()
        var section: String? = null
        var g: Widgets.Group? = null
        for (it in SelfTest.items) {
            if (it.section != section || g == null) {
                section = it.section
                g = Widgets.Group(m, sectionName(it.section))
                res.addView(g, Widgets.MW)
            }
            val value = statusText(it.status) + (if (it.summary.isNotEmpty()) " · " + it.summary else "")
            val row = g.row(0, 0, it.name, value, true) { _ -> showDetail(it) }
            (row.tag as? TextView)?.apply { setTextColor(statusColor(it.status)); maxLines = 4 }
        }
    }

    private fun sectionName(s: String): String = when (s) {
        "device" -> main.getString(R.string.selftest_sec_device)
        "player" -> main.getString(R.string.selftest_sec_player)
        "sound" -> main.getString(R.string.selftest_sec_sound)
        "transitions" -> main.getString(R.string.selftest_sec_transitions)
        "spotify" -> "Spotify"
        "apple" -> "Apple Music"
        "lyrics" -> main.getString(R.string.set_lyrics)
        "web" -> main.getString(R.string.selftest_sec_web)
        "video" -> main.getString(R.string.selftest_sec_video)
        "frames" -> main.getString(R.string.selftest_sec_frames)
        "playback" -> main.getString(R.string.set_playback)
        "battery" -> main.getString(R.string.selftest_sec_battery)
        else -> s
    }

    private fun showDetail(it: SelfTest.Item) {
        val m = main
        val text = statusText(it.status) + " · " + it.summary + (if (it.ms > 0) " (" + it.ms + " ms)" else "") + "\n\n" + it.detail.toString()
        val tv = TextView(m).apply {
            setText(text)
            setTextIsSelectable(true)
            typeface = Typeface.MONOSPACE
            textSize = 12f
            setPadding(Ui.dp(22f), Ui.dp(8f), Ui.dp(22f), Ui.dp(8f))
        }
        val sv = ScrollView(m).apply { addView(tv) }
        AlertDialog.Builder(m)
            .setTitle(it.name)
            .setView(sv)
            .setPositiveButton(R.string.selftest_copy) { _, _ ->
                m.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(it.name, it.name + "\n" + text))
                Toast.makeText(m, R.string.copied, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.selftest_close, null)
            .show()
    }

    private fun share() {
        val m = main
        Thread {
            val f = try { SelfTest.zip(m) } catch (e: Exception) { null }
            Spotify.MAIN.post {
                if (f == null) { Toast.makeText(m, R.string.selftest_no_report, Toast.LENGTH_SHORT).show(); return@post }
                val uri = ShareProvider.uriFor(m, f.name)
                val send = Intent(Intent.ACTION_SEND).setType("application/zip").putExtra(Intent.EXTRA_STREAM, uri)
                    .putExtra(Intent.EXTRA_TEXT, SelfTest.summaryLine(m)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                send.clipData = ClipData.newRawUri("report", uri)
                m.startActivity(Intent.createChooser(send, m.getString(R.string.selftest_share)))
            }
        }.start()
    }

    private fun editToken() {
        val m = main
        val e = EditText(m)
        e.setSingleLine(true)
        e.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        e.hint = "github_pat_…"
        val f = FrameLayout(m)
        f.setPadding(Ui.dp(22f), Ui.dp(8f), Ui.dp(22f), 0)
        f.addView(e)
        AlertDialog.Builder(m)
            .setTitle(R.string.selftest_token)
            .setMessage(m.getString(R.string.selftest_token_help, SelfTest.REPO))
            .setView(f)
            .setPositiveButton(R.string.save) { _, _ ->
                val v = e.text.toString().trim()
                if (v.isNotEmpty()) {
                    SelfTest.setToken(m, v)
                    if (!SelfTest.running && SelfTest.items.isNotEmpty()) SelfTest.uploadNow(m)
                }
                refresh()
            }
            .setNeutralButton(R.string.selftest_token_remove) { _, _ -> SelfTest.setToken(m, null); refresh() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}

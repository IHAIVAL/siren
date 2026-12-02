package com.oneuibook.prism

import android.app.AlertDialog
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.ViewGroup
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Settings > "Send feedback" (user 2026-12-02, "테스터가 직접 불만 업로드 할수 있게"): a box to write in, pictures from
 * the gallery, and one send button ([Feedback]). The page keeps what was written while the person goes off to take a
 * screenshot.
 */
internal class FeedbackPage(m: MainActivity) : Page(m, m.getString(R.string.feedback_title), true) {
    private var photoRow: LinearLayout? = null
    private var addValue: TextView? = null
    private var sendValue: TextView? = null
    private var box: EditText? = null
    private val listener = Runnable { if (isAttachedToWindow) refresh() }

    init {
        back = true
        headerIcons = IntArray(0)
        setGrouped(true)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!Feedback.listeners.contains(listener)) Feedback.listeners.add(listener)
        refresh()
    }

    override fun onDetachedFromWindow() {
        Feedback.listeners.remove(listener)
        super.onDetachedFromWindow()
    }

    override fun build() {
        val m = main
        val g = Widgets.Group(m, m.getString(R.string.feedback_what))
        val e = EditText(m).apply {
            setText(Feedback.draft)
            hint = m.getString(R.string.feedback_hint)
            setHintTextColor(Ui.text2())
            setTextColor(Ui.text())
            textSize = 16f
            background = null
            gravity = Gravity.TOP or Gravity.START
            minLines = 6
            maxLines = 14
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setPadding(Ui.dp(20f), Ui.dp(14f), Ui.dp(20f), Ui.dp(14f))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) { Feedback.draft = s?.toString() ?: ""; refreshSend() }
            })
        }
        box = e
        g.card.addView(e, Widgets.MW)
        content.addView(g, Widgets.MW)

        val pg = Widgets.Group(m, m.getString(R.string.feedback_photos))
        val add = pg.row(Icons.PLUS, Ui.ACCENT, m.getString(R.string.feedback_add_photos), null, true) { Feedback.pick(m) }
        addValue = add.tag as? TextView
        val hs = HorizontalScrollView(m).apply { isHorizontalScrollBarEnabled = false; clipToPadding = false; setPadding(Ui.dp(14f), 0, Ui.dp(14f), 0) }
        val row = LinearLayout(m).apply { orientation = LinearLayout.HORIZONTAL }
        hs.addView(row)
        photoRow = row
        pg.card.addView(hs, Widgets.MW)
        content.addView(pg, Widgets.MW)

        val sg = Widgets.Group(m, null)
        val send = sg.row(Icons.LINK, Ui.ACCENT, m.getString(R.string.feedback_send), null, true) { onSend() }
        sendValue = send.tag as? TextView
        content.addView(sg, Widgets.MW)
        content.addView(Widgets.caption(m, m.getString(R.string.feedback_note, SelfTest.REPO)))
        refresh()
    }

    private fun onSend() {
        val m = main
        val url = Feedback.url
        if (Feedback.state == "ok" && url != null && Feedback.draft.isBlank()) {
            try { m.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Exception) {}
            return
        }
        if (Feedback.draft.isBlank()) { box?.requestFocus(); sendValue?.text = m.getString(R.string.feedback_empty); return }
        Feedback.send(m, Feedback.draft)
    }

    private fun refreshSend() {
        val m = main
        sendValue?.text = when (val s = Feedback.state) {
            "sending" -> m.getString(R.string.feedback_sending)
            "preparing" -> m.getString(R.string.feedback_preparing)
            "ok" -> if (Feedback.draft.isBlank()) m.getString(R.string.feedback_sent) else m.getString(R.string.feedback_ready)
            null -> if (Feedback.draft.isBlank()) "" else m.getString(R.string.feedback_ready)
            else -> s
        }
    }

    private fun refresh() {
        val m = main
        if (Feedback.state == "ok" && Feedback.draft.isEmpty() && box?.text?.isNotEmpty() == true) box?.setText("")
        addValue?.text = Feedback.photos.size.toString() + " / " + Feedback.MAX_PHOTOS
        val row = photoRow ?: return
        row.removeAllViews()
        for (f in Feedback.photos) {
            val iv = ImageView(m).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = Ui.round(Ui.bg(), 14f)
                clipToOutline = true
                contentDescription = m.getString(R.string.feedback_remove)
                setOnClickListener {
                    AlertDialog.Builder(m).setMessage(R.string.feedback_remove)
                        .setPositiveButton(R.string.feedback_remove_yes) { _, _ -> Feedback.remove(f) }
                        .setNegativeButton(R.string.cancel, null).show()
                }
            }
            val lp = LinearLayout.LayoutParams(Ui.dp(84f), Ui.dp(120f)).apply { setMargins(Ui.dp(4f), Ui.dp(4f), Ui.dp(4f), Ui.dp(12f)) }
            row.addView(iv, lp)
            Spotify.IO.execute {
                val o = BitmapFactory.Options().apply { inSampleSize = 4 }
                val b = try { BitmapFactory.decodeFile(f.path, o) } catch (_: Throwable) { null }
                Spotify.MAIN.post { if (b != null) iv.setImageBitmap(b) }
            }
        }
        row.visibility = if (Feedback.photos.isEmpty()) android.view.View.GONE else android.view.View.VISIBLE
        refreshSend()
    }
}

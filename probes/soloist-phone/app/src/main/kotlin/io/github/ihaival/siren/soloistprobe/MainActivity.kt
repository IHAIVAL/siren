package io.github.ihaival.siren.soloistprobe

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlin.concurrent.thread

/** One screen: a card for each step with its button and what came of it, and the report to copy (docs/SOLOIST_PHONE_PLAN.md 10.4). */
class MainActivity : Activity() {
    private val probe by lazy { Probe.of(this) }
    private val dark get() = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    private val back get() = if (dark) 0xFF000000.toInt() else 0xFFF2F3F5.toInt()
    private val card get() = if (dark) 0xFF1B1C1F.toInt() else Color.WHITE
    private val ink get() = if (dark) 0xFFF1F2F4.toInt() else 0xFF17181B.toInt()
    private val soft get() = if (dark) 0xFFA0A5AD.toInt() else 0xFF5F656E.toInt()
    private val accent get() = if (dark) 0xFF9DB7DD.toInt() else 0xFF3A5A8C.toInt()
    private fun dp(v: Int) = (v * resources.displayMetrics.density + 0.5f).toInt()

    private class Card(val state: TextView, val result: TextView, val buttons: Map<String, TextView>)
    private val cards = mutableMapOf<Step, Card>()
    private lateinit var song: LinearLayout
    private lateinit var songCover: ImageView
    private lateinit var songText: TextView
    private val redraw = { draw() }

    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(20), dp(16), dp(24)) }
        list.addView(text("Soloist 시험", 26f, ink, bold = true))
        list.addView(text("Siren이 아닌 따로 된 시험 앱입니다. Spotify의 리눅스용 무손실 재생기가 이 휴대폰에서 도는지만 봅니다. 위에서부터 차례로 누르세요.", 14f, soft).pad(top = 6, bottom = 14))

        card(list, Step.SANDBOX, "우리가 만든 작은 리눅스 프로그램을 돌려 봅니다. 짧은 삐 소리가 두 번 나야 합니다.", "확인하기" to { probe.sandbox() })
        card(list, Step.FETCH, "Spotify의 서버에서 이 휴대폰으로 바로 받습니다. 약 13MB라 Wi-Fi를 권합니다.", "받기" to { probe.fetch() })
        card(list, Step.KEY, "Spotify 개발자 사이트에서 만든 본인의 Soloist 키입니다. 앱은 키를 갖고 있지 않고 Soloist에 한 번 넘기기만 합니다. " +
            "PC에서 쓰는 키와 같으면 PC의 Soloist가 끊길 수도 있습니다.", "키 넣기" to { askKey() })
        card(list, Step.DEVICE, "켠 뒤 이 휴대폰의 Spotify 앱에서 기기 목록을 열고 ${Device.NAME}를 고르세요.", "켜기" to { turnOn() }, "끄기" to { probe.device?.stop() })
        val play = card(list, Step.PLAY, "Spotify 앱의 기기 목록에서 ${Device.NAME} 옆 > 를 눌러 오디오 품질을 무손실로 바꾸면 다음 곡부터 적용됩니다.")
        songCover = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        songText = text("", 15f, ink)
        song = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(songCover, LinearLayout.LayoutParams(dp(56), dp(56)).apply { marginEnd = dp(12) })
            addView(songText, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            visibility = View.GONE
        }
        play.addView(song, 2, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) })
        card(list, Step.MEASURE, "재생하면서 시작을 누르고, 화면을 끈 채 20분 뒤에 끝을 누르세요.", "재기 시작" to { probe.device?.startMeasuring() }, "재기 끝" to { probe.device?.stopMeasuring() })

        val more = LinearLayout(this).apply { gravity = Gravity.CENTER }
        more.addView(quiet("모두 지우기") { askErase() })
        more.addView(quiet("들어 있는 것과 라이선스") { showLicences() })
        list.addView(more, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8) })

        val scroll = ScrollView(this).apply {
            tag = "scroll"
            isFillViewport = true
            clipToPadding = false
            addView(FrameLayout(context).apply { addView(list, FrameLayout.LayoutParams(minOf(resources.displayMetrics.widthPixels, dp(640)), WRAP_CONTENT, Gravity.CENTER_HORIZONTAL)) })
        }
        val copy = button("보고서 복사", full = true) { copyReport() }.apply { tag = "copy" }
        val bar = FrameLayout(this).apply {
            setPadding(dp(16), dp(10), dp(16), dp(12))
            addView(copy, FrameLayout.LayoutParams(minOf(resources.displayMetrics.widthPixels - dp(32), dp(608)), dp(52), Gravity.CENTER_HORIZONTAL))
        }
        val whole = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(back)
            addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(bar)
            setOnApplyWindowInsetsListener { v, i ->
                val s = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                v.setPadding(s.left, s.top, s.right, s.bottom)
                WindowInsets.CONSUMED
            }
        }
        window.isNavigationBarContrastEnforced = false
        setContentView(whole)
        window.insetsController?.setSystemBarsAppearance(if (dark) 0 else LIGHT, LIGHT)
    }

    override fun onStart() {
        super.onStart()
        probe.watch(redraw)
        draw()
    }
    override fun onStop() {
        probe.unwatch(redraw)
        super.onStop()
    }

    // --- pieces of the screen ---------------------------------------------------------------------------------------

    private fun text(s: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = s
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        setLineSpacing(0f, 1.15f)
    }
    private fun TextView.pad(top: Int = 0, bottom: Int = 0) = apply { setPadding(0, dp(top), 0, dp(bottom)) }

    private fun button(label: String, full: Boolean = false, press: () -> Unit) = text(label, 15f, if (dark) 0xFF10151D.toInt() else Color.WHITE, bold = true).apply {
        gravity = Gravity.CENTER
        minHeight = dp(44)
        setPadding(dp(20), 0, dp(20), 0)
        val shape = GradientDrawable().apply { cornerRadius = dp(if (full) 26 else 22).toFloat(); setColor(accent) }
        background = RippleDrawable(ColorStateList.valueOf(0x33000000), shape, null)
        accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(v: View, i: android.view.accessibility.AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(v, i)
                i.className = "android.widget.Button"
            }
        }
        setOnClickListener { press() }
    }
    private fun quiet(label: String, press: () -> Unit) = text(label, 14f, soft).apply {
        gravity = Gravity.CENTER
        minHeight = dp(48)
        setPadding(dp(14), 0, dp(14), 0)
        setOnClickListener { press() }
    }

    private fun card(list: LinearLayout, step: Step, about: String, vararg buttons: Pair<String, () -> Unit>): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
            background = GradientDrawable().apply { cornerRadius = dp(22).toFloat(); setColor(card) }
        }
        box.addView(text("${step.number}. ${step.title}", 17f, ink, bold = true))
        box.addView(text(about, 14f, soft).pad(top = 4))
        val made = buttons.associate { (label, press) -> label to button(label, press = press).apply { tag = label } }
        if (made.isNotEmpty()) {
            val row = LinearLayout(this)
            made.values.forEach { row.addView(it, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginEnd = dp(8) }) }
            box.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) })
        }
        val state = text("", 14f, accent, bold = true).pad(top = 10)
        val result = text("", 13f, ink).pad(top = 8).apply { setTextIsSelectable(true) }
        box.addView(state)
        box.addView(result)
        cards[step] = Card(state, result, made)
        list.addView(box, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(12) })
        return box
    }

    private fun draw() {
        val d = probe.device
        val free = probe.busy == null && d == null
        for ((step, c) in cards) {
            val now = when {
                probe.busy == step -> probe.doing
                step == Step.DEVICE && d != null -> d.stage
                step == Step.MEASURE && d?.measuring == true -> "재는 중"
                else -> ""
            }
            c.state.text = now
            c.state.visibility = if (now.isEmpty()) View.GONE else View.VISIBLE
            // (the details are for the report: they would push the next step off the screen)
            val lines = probe.report.lines(step).filterNot { l -> DETAILS.any(l::startsWith) }.joinToString("\n")
            if (c.result.text.toString() != lines) c.result.text = lines
            c.result.visibility = if (lines.isEmpty()) View.GONE else View.VISIBLE
        }
        fun can(step: Step, label: String, yes: Boolean) = cards.getValue(step).buttons.getValue(label).run { isEnabled = yes; alpha = if (yes) 1f else 0.35f }
        can(Step.SANDBOX, "확인하기", free)
        can(Step.FETCH, "받기", free)
        can(Step.KEY, "키 넣기", free && probe.hasSoloist)
        can(Step.DEVICE, "켜기", free && probe.hasSoloist && probe.hasKey)
        can(Step.DEVICE, "끄기", d != null)
        can(Step.MEASURE, "재기 시작", d != null && !d.measuring)
        can(Step.MEASURE, "재기 끝", d?.measuring == true)
        drawSong(d)
    }

    /** What plays now, with its name, artist and cover, and whose it is, as Spotify asks of anything that shows its songs. */
    private fun drawSong(d: Device?) {
        val p = d?.playing
        val title = p?.title.orEmpty()
        song.visibility = if (title.isEmpty()) View.GONE else View.VISIBLE
        if (p == null || title.isEmpty()) return
        songText.text = listOf(title, p.artist, listOf("Spotify", p.quality).filter { it.isNotEmpty() }.joinToString(" · ")).filter { it.isNotEmpty() }.joinToString("\n")
        if (songCover.tag != p.cover) {
            songCover.tag = p.cover
            songCover.setImageBitmap(null)
            val want = p.cover
            thread(name = "cover") {
                val b = cover(want) ?: return@thread
                runOnUiThread { if (songCover.tag == want) songCover.setImageBitmap(b) }
            }
        }
    }
    /** From Spotify's picture server only, into memory only. */
    private fun cover(url: String): Bitmap? = runCatching {
        val u = URL(url)
        if (u.protocol != "https" || !(u.host == "i.scdn.co" || u.host.endsWith(".scdn.co") || u.host.endsWith(".spotifycdn.com"))) return null
        val c = u.openConnection() as HttpsURLConnection
        c.instanceFollowRedirects = false
        c.connectTimeout = 10_000
        c.readTimeout = 10_000
        c.inputStream.use { s -> s.readNBytes(4 shl 20).let { BitmapFactory.decodeByteArray(it, 0, it.size) } }
    }.getOrNull()

    // --- what the buttons do ----------------------------------------------------------------------------------------

    private fun askKey() {
        val field = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            imeOptions = android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            isSaveEnabled = false
            hint = "키를 붙여 넣으세요"
            tag = "key"
        }
        val box = FrameLayout(this).apply { setPadding(dp(22), dp(8), dp(22), 0); addView(field) }
        val dialog = AlertDialog.Builder(this).setTitle("Soloist 키").setView(box)
            .setMessage("PC의 Soloist에서 쓰는 키와 같은 키를 넣으면 PC 쪽이 끊길 수 있습니다. 키 하나로 기기 둘이 되는지는 Spotify 문서에 없습니다.")
            .setNegativeButton("취소", null).setPositiveButton("넘기기", null).create()
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).apply { tag = "give" }.setOnClickListener {
                val t = field.text
                val from = (0 until t.length).firstOrNull { !t[it].isWhitespace() } ?: t.length
                val to = (t.length downTo from + 1).firstOrNull { !t[it - 1].isWhitespace() } ?: from
                if (to - from !in 1..4096 || (from until to).any { t[it] !in '!'..'~' }) {
                    Toast.makeText(this, "키가 아닌 글자가 들어 있습니다", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val key = ByteArray(to - from) { t[from + it].code.toByte() } // (never a String: this array is wiped, Probe.key)
                t.clear()
                dialog.dismiss()
                probe.key(key)
            }
        }
        dialog.setOnDismissListener { field.text.clear() }
        dialog.show()
    }

    private fun turnOn() {
        // to be found on the Wi-Fi, and to show that it is on
        val need = listOf(Manifest.permission.POST_NOTIFICATIONS, LOCAL_NETWORK).filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED && known(it) }
        if (need.isEmpty()) DeviceService.start(this) else requestPermissions(need.toTypedArray(), 1)
    }
    private fun known(p: String) = runCatching { packageManager.getPermissionInfo(p, 0) }.isSuccess
    override fun onRequestPermissionsResult(code: Int, names: Array<out String>, results: IntArray) {
        if (code != 1 || names.isEmpty()) return
        val refused = names.indices.any { names[it] == LOCAL_NETWORK && results[it] != PackageManager.PERMISSION_GRANTED }
        if (refused) Toast.makeText(this, "주변 기기 권한이 없으면 Spotify 앱이 찾지 못할 수 있습니다", Toast.LENGTH_LONG).show()
        if (probe.device == null) DeviceService.start(this)
    }

    private fun copyReport() {
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Soloist 시험", probe.reportText()))
        Toast.makeText(this, "복사했습니다", Toast.LENGTH_SHORT).show()
    }

    private fun askErase() {
        AlertDialog.Builder(this).setMessage("받은 Soloist, 넘긴 키, 페어링, 보고서를 모두 지웁니다.")
            .setNegativeButton("취소", null).setPositiveButton("지우기") { _, _ ->
                if (probe.device != null || probe.busy != null) Toast.makeText(this, "먼저 끄세요", Toast.LENGTH_SHORT).show()
                else thread { probe.eraseAll() }
            }.show()
    }

    private fun showLicences() {
        val names = assets.list("licences").orEmpty().sorted().toTypedArray()
        AlertDialog.Builder(this).setTitle("들어 있는 것과 라이선스").setItems(names) { _, i ->
            val t = assets.open("licences/${names[i]}").use { it.readBytes().decodeToString() }
            val v = ScrollView(this).apply { addView(text(t, 12f, ink).apply { setPadding(dp(22), dp(12), dp(22), dp(12)); setTextIsSelectable(true) }) }
            AlertDialog.Builder(this).setTitle(names[i]).setView(v).setPositiveButton("닫기", null).show()
        }.setPositiveButton("닫기", null).show()
    }

    private companion object {
        val DETAILS = listOf(" ", "slr:", "Soloist:", "소리 대역 호출")
        const val LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"
        const val LIGHT = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
    }
}

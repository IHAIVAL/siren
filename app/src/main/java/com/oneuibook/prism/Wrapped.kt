package com.oneuibook.prism

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import org.json.JSONObject
import java.util.Calendar

/**
 * Spotify Wrapped on Home (user 2026-12-02 "spotify wrapped 나왔던데 이 앱에선 못보나?", "랩드 카드 리캡자리에 넣고 디자인 좀 꽉
 * 채워서"). The Web API has no Wrapped, so during the season (December and the first week of January) the recap's place on
 * the Spotify home holds a full-bleed card; it opens Spotify's own Wrapped page inside the app, in a window that shares the
 * web player sign-in's cookies (no second sign-in), with "Open in the Spotify app" beside it, as Spotify shows Wrapped in its
 * app first. Outside the season the recap is back.
 */
object Wrapped {
    const val URL = "https://www.spotify.com/wrapped/"

    /** Today, for the season (tests set it). */
    @JvmField var today: () -> Calendar = { Calendar.getInstance() }

    /** December, and January up to the 7th (Wrapped stays up into the new year). */
    @JvmStatic fun inSeason(c: Calendar = today()): Boolean {
        val m = c.get(Calendar.MONTH)
        return m == Calendar.DECEMBER || (m == Calendar.JANUARY && c.get(Calendar.DAY_OF_MONTH) <= 7)
    }

    @JvmStatic fun inSeason(): Boolean = inSeason(today())

    /** The year being wrapped (last year's in January). */
    @JvmStatic fun year(c: Calendar = today()): Int =
        c.get(Calendar.YEAR) - if (c.get(Calendar.MONTH) == Calendar.JANUARY) 1 else 0

    // ------------------------------------------------------------------ the card

    /** The card's colours: deep and loud, the album accent woven in so it sits with the rest of the app. */
    private fun palette(): IntArray = intArrayOf(0xFF2B0A6B.toInt(), 0xFFE0115F.toInt(), 0xFFFF7A1A.toInt(), Ui.ACCENT)

    /** Home's Wrapped card, edge to edge: colour, the user's top artists, the year big. */
    @JvmStatic fun card(m: MainActivity): View {
        val wrap = FrameLayout(m)
        wrap.clipChildren = false
        wrap.setPadding(Ui.dp(16f), Ui.dp(4f), Ui.dp(16f), Ui.dp(18f))
        // (user 2026-12-03, "랩드 작게 만드는건 아직?": a compact card, not a hero block)
        val h = Ui.dp(96f)
        val card = object : FrameLayout(m) {
            private val p = Paint(Paint.ANTI_ALIAS_FLAG)
            private val r = RectF()
            init { setWillNotDraw(false) }
            override fun onDraw(c: Canvas) {
                val w = width.toFloat(); val hh = height.toFloat()
                if (w <= 0 || hh <= 0) return
                val col = palette()
                r.set(0f, 0f, w, hh)
                p.shader = LinearGradient(0f, hh, w, 0f, intArrayOf(col[0], col[1], col[2]), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
                c.drawRect(r, p)
                // two big soft blobs: one of the accent low on the left, one hot near the top right
                p.shader = RadialGradient(w * 0.12f, hh * 1.05f, hh * 1.1f, intArrayOf(Ui.alpha(col[3], 0.75f), 0), null, Shader.TileMode.CLAMP)
                c.drawRect(r, p)
                p.shader = RadialGradient(w * 0.78f, hh * 0.05f, hh * 0.9f, intArrayOf(0x88FFD54F.toInt(), 0), null, Shader.TileMode.CLAMP)
                c.drawRect(r, p)
            }
        }
        card.clipToOutline = true
        card.outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(v: View, o: android.graphics.Outline) { o.setRoundRect(0, 0, v.width, v.height, Ui.dpf(20f)) }
        }
        // the user's top artist as one straight rectangle filling the card's right side, top to bottom (user 2026-12-03:
        // no tilted pictures, a rectangle as big as the space, in One UI's plain shapes); its left edge melts into the
        // colour so the text keeps its side
        val art = FrameLayout(m)
        val views = ArrayList<Img.ArtView>()
        val a = Img.ArtView(m, 0f)
        a.placeholderIcon = Icons.ARTIST
        a.alpha = 0f
        art.addView(a, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        views.add(a)
        val melt = object : View(m) {
            private val mp = Paint()
            override fun onDraw(c: Canvas) {
                val w = width.toFloat()
                mp.shader = LinearGradient(0f, 0f, w * 0.45f, 0f, Ui.alpha(palette()[1], 0.95f), 0, Shader.TileMode.CLAMP)
                c.drawRect(0f, 0f, w, height.toFloat(), mp)
            }
        }
        art.addView(melt, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        art.tag = "wrapped_art"
        card.addView(art, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END))
        card.addOnLayoutChangeListener { _, l, _, r, _, _, _, _, _ ->
            val want = Math.round((r - l) * 0.5f)
            val lp = art.layoutParams
            if (lp.width != want) { lp.width = want; art.layoutParams = lp }
        }
        Spotify.getQuick("/me/top/artists?limit=20&time_range=medium_term", object : Spotify.Cb {
            override fun ok(o: JSONObject) {
                val items = o.optJSONArray("items") ?: return
                var k = 0
                for (i in 0 until items.length()) {
                    if (k >= views.size) break
                    val u = Spotify.image(items.optJSONObject(i), 640)
                    if (u.isNullOrEmpty()) continue
                    val v = views[k++]
                    v.setUrl(u)
                    v.animate().alpha(1f).setDuration(260).start()
                }
            }
        })
        val col = LinearLayout(m)
        col.orientation = LinearLayout.VERTICAL
        col.gravity = Gravity.CENTER_VERTICAL
        col.setPadding(Ui.dp(18f), Ui.dp(8f), Ui.dp(12f), Ui.dp(8f))
        val label = Ui.text(m, m.getString(R.string.wrapped_label), 12f, Ui.bold, Color.WHITE)
        label.letterSpacing = 0.04f
        col.addView(label)
        val yr = Ui.text(m, year().toString(), 30f, Ui.heavy, Color.WHITE)
        yr.letterSpacing = -0.04f
        yr.includeFontPadding = false
        yr.setShadowLayer(Ui.dpf(10f), 0f, Ui.dpf(2f), 0x55000000)
        val yl = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        yl.topMargin = 0
        col.addView(yr, yl)
        val sub = Ui.text(m, m.getString(R.string.wrapped_sub, year()), 12f, Ui.semibold, 0xF2FFFFFF.toInt())
        sub.setShadowLayer(Ui.dpf(6f), 0f, Ui.dpf(1f), 0x44000000)
        val sl = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        sl.topMargin = Ui.dp(1f)
        col.addView(sub, sl)
        card.addView(col, FrameLayout.LayoutParams((Ui.dp(240f)), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START))
        card.contentDescription = m.getString(R.string.wrapped_label) + " " + year()
        // (user 2026-12-03, "어차피 실행도 안됨": Spotify's web page only says to use the app; the tap goes to the app)
        card.setOnClickListener { openApp(m) }
        Ui.press(card, Ui.PRESS_ROW)
        card.elevation = Ui.dpf(4f)
        wrap.addView(card, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h))
        wrap.tag = "wrapped_card"
        return wrap
    }

    /**
     * User 2026-12-03 ("랩드 맨 위에 홈이랑 계정사이에 올리라니깐", asked before): Wrapped as a pill at the very top, in the
     * title's row between "Home" and the account buttons, in the card's colours; a tap opens Wrapped in the Spotify app.
     */
    @JvmStatic fun pill(m: MainActivity): View {
        val pill = object : LinearLayout(m) {
            private val p = Paint(Paint.ANTI_ALIAS_FLAG)
            private val r = RectF()
            init { setWillNotDraw(false) }
            override fun onDraw(c: Canvas) {
                val w = width.toFloat(); val hh = height.toFloat()
                if (w <= 0 || hh <= 0) return
                val col = palette()
                r.set(0f, 0f, w, hh)
                p.shader = LinearGradient(0f, hh, w, 0f, intArrayOf(col[0], col[1], col[2]), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
                c.drawRoundRect(r, hh / 2f, hh / 2f, p)
                super.onDraw(c)
            }
        }
        pill.orientation = LinearLayout.HORIZONTAL
        pill.gravity = Gravity.CENTER_VERTICAL
        pill.setPadding(Ui.dp(14f), 0, Ui.dp(14f), 0)
        val label = Ui.text(m, m.getString(R.string.wrapped_label), 13f, Ui.bold, Color.WHITE)
        pill.addView(label)
        val yr = Ui.text(m, year().toString(), 13f, Ui.heavy, Color.WHITE)
        val yl = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        yl.leftMargin = Ui.dp(5f)
        pill.addView(yr, yl)
        pill.contentDescription = m.getString(R.string.wrapped_label) + " " + year()
        pill.setOnClickListener { openApp(m) }
        Ui.press(pill, Ui.PRESS_BUTTON)
        pill.tag = "wrapped_card"
        return pill
    }

    // ------------------------------------------------------------------ the page

    private var dialog: Dialog? = null

    /** Only Spotify's own sites open inside; its app links go to the Spotify app. */
    @JvmStatic fun allowedInside(u: Uri?): Boolean = SpotifyOpen.allowedInSignIn(u)

    /** Spotify's Wrapped page, full screen, with the web player sign-in's cookies; "Open in the Spotify app" and "Close". */
    @SuppressLint("SetJavaScriptEnabled")
    @JvmStatic fun open(a: Activity) {
        if (dialog != null) return
        val w = try { WebView(a) } catch (e: Throwable) { openApp(a); return }
        val d = Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val st = w.settings
        st.allowFileAccess = false
        st.allowContentAccess = false
        @Suppress("DEPRECATION") run {
            st.allowFileAccessFromFileURLs = false
            st.allowUniversalAccessFromFileURLs = false
            st.saveFormData = false
        }
        st.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        st.javaScriptEnabled = true
        st.domStorageEnabled = true
        st.mediaPlaybackRequiresUserGesture = false
        CookieManager.getInstance().setAcceptCookie(true)
        w.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest?): Boolean {
                val u = req?.url ?: return true
                if (allowedInside(u)) return false
                // (the page's "open the app" links)
                if ("spotify".equals(u.scheme, true) || "intent".equals(u.scheme, true)) openApp(a)
                return true
            }
        }
        val frame = FrameLayout(a)
        frame.setBackgroundColor(Color.BLACK)
        frame.addView(w, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val row = LinearLayout(a)
        row.gravity = Gravity.END
        fun button(text: String, click: () -> Unit): View {
            val b = Ui.text(a, text, 15f, Ui.semibold, Color.WHITE)
            b.setPadding(Ui.dp(18f), Ui.dp(10f), Ui.dp(18f), Ui.dp(10f))
            b.background = Ui.round(Color.argb(210, 30, 30, 30), 14f)
            b.setOnClickListener { click() }
            return b
        }
        row.addView(button(a.getString(R.string.wrapped_open_app)) { openApp(a) })
        val gap = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        gap.leftMargin = Ui.dp(10f)
        row.addView(button(a.getString(R.string.apple_close)) { d.dismiss() }, gap)
        val lp = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.END)
        lp.setMargins(Ui.dp(16f), Ui.dp(16f), Ui.dp(16f), Ui.dp(28f))
        frame.addView(row, lp)
        d.setContentView(frame)
        d.setOnDismissListener {
            dialog = null
            try { CookieManager.getInstance().flush() } catch (_: Throwable) {}
            try { w.stopLoading(); w.destroy() } catch (_: Exception) {}
        }
        dialog = d
        d.show()
        w.loadUrl(URL)
    }

    /** Spotify's app (its Wrapped sits on its home in the season); the web page when the app is not there. */
    @JvmStatic fun openApp(c: Context) {
        // (Wrapped itself in the app where its link opens it; else the app's home, which carries Wrapped in the season)
        try {
            val w = Intent(Intent.ACTION_VIEW, Uri.parse("spotify:wrapped")).setPackage("com.spotify.music")
            if (w.resolveActivity(c.packageManager) != null) { w.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); c.startActivity(w); return }
        } catch (_: Exception) {}
        try {
            val i = c.packageManager.getLaunchIntentForPackage("com.spotify.music")
            if (i != null) { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); c.startActivity(i); return }
        } catch (_: Exception) {}
        try { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
    }
}

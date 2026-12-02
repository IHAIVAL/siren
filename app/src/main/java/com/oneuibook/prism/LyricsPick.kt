package com.oneuibook.prism

import android.app.AlertDialog
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * L1-H, and lyrics the user links by hand (user 2026-12-01: "일부 못찾아오는 노래들 내가 직접 후크할수 있게 해줘", and for
 * files on the phone too). One dialog from the player's "…" menu:
 *  - a search box (artist + title at first) and the providers' candidates (LRCLIB, NetEase, QQ, Kugou, Musixmatch, Genius);
 *  - "find in the browser": a Custom Tab (Samsung Internet when installed) with a search; on a Namuwiki or Genius page the
 *    tab's "link these lyrics" button sends the page address back, and Siren reads that page itself (a Custom Tab only
 *    gives the address, never the page);
 *  - a Namuwiki article name or a Namuwiki / Genius address typed or pasted;
 *  - lyrics text pasted (original, pronunciation and translation lines as Namuwiki writes them are recognised);
 *  - back to automatic, and "no lyrics for this song".
 * What is linked is kept as the song's picked lyrics ([LyricsPin]); a page's lines are put on the song's synced lyrics
 * when they match them, otherwise shown unsynced.
 */
object LyricsPick {
    const val SRC_PASTE = "paste"
    const val OK = 0
    const val UNSUPPORTED = 1
    const val NOTHING = 2
    private const val SAMSUNG_INTERNET = "com.sec.android.app.sbrowser"
    private const val CT = "android.support.customtabs."

    /** The song the browser was opened for (its button may come back after the next song started). */
    @Volatile private var pendingTrack: Player.Track? = null
    @Volatile private var pendingBase: Lyrics.Result? = null

    // ---- linking (worker thread) --------------------------------------------------------------------------------

    /**
     * Pasted lyrics. A line in another script followed by one Korean line is (original, translation); followed by two,
     * (original, pronunciation, translation), as Namuwiki writes them. Text that does not mostly follow that shape is
     * taken as plain lines.
     */
    @JvmStatic
    internal fun parsePasted(text: String?): Lyrics.NamuMatch {
        val lines = (text ?: "").replace("\r", "").split("\n")
            .map { it.replace(' ', ' ').replace(Regex("\\[[0-9]+]"), "").trim() }
            .filter { it.isNotEmpty() }
        val pairs = ArrayList<Array<String>>()
        val origs = ArrayList<String>()
        var covered = 0
        var i = 0
        while (i < lines.size) {
            val l = lines[i]
            if (Lyrics.hasHangul(l)) { i++; continue }
            var h = 0
            while (h < 3 && i + 1 + h < lines.size && Lyrics.hasHangul(lines[i + 1 + h])) h++
            when (h) {
                1 -> { pairs.add(arrayOf(l, lines[i + 1])); covered += 2 }
                2 -> { pairs.add(arrayOf(l, lines[i + 2], lines[i + 1])); covered += 3 }
            }
            origs.add(l)
            i += 1 + (if (h == 1 || h == 2) h else 0)
        }
        if (pairs.size >= 3 && covered * 10 >= lines.size * 7) return Lyrics.NamuMatch(pairs, origs)
        return Lyrics.NamuMatch(ArrayList(), ArrayList(lines))
    }

    /** The Namuwiki article an address points at, or null for another address. */
    @JvmStatic
    fun namuDocOf(url: String): String? {
        val u = try { java.net.URI(url.trim()) } catch (e: Exception) { return null }
        if (!"https".equals(u.scheme, true)) return null
        val host = (u.host ?: "").lowercase()
        if (host != "namu.wiki" && !host.endsWith(".namu.wiki")) return null
        val p = u.rawPath ?: return null
        if (!p.startsWith("/w/") || p.length <= 3) return null
        return try { java.net.URLDecoder.decode(p.substring(3).replace("+", "%2B"), "UTF-8") } catch (e: Exception) { null }
    }

    private fun isGenius(url: String): Boolean {
        val u = try { java.net.URI(url.trim()) } catch (e: Exception) { return false }
        val host = (u.host ?: "").lowercase()
        return "https".equals(u.scheme, true) && (host == "genius.com" || host.endsWith(".genius.com"))
    }

    /**
     * Links the lyrics on a Namuwiki or Genius page, or on a blog or other page that writes the song out line by line
     * with its translation ([LyricsWeb], user 2026-12-01: "나무위키 아닌 블로그, 웹에서도"); [UNSUPPORTED] for an address
     * that can't be read (not https, a search or video site).
     */
    @JvmStatic
    fun linkUrl(ctx: Context, t: Player.Track, url: String, base: Lyrics.Result?): Int {
        val wantKo = Lyrics.wantNativeKorean(ctx)
        val doc = namuDocOf(url)
        if (doc != null) {
            val nm = Lyrics.namuDocument(doc, null) ?: return NOTHING
            return if (link(ctx, t, base, nm, Lyrics.SRC_NAMU, doc, "Namuwiki")) OK else NOTHING
        }
        val video = LyricsYouTube.videoIdOf(url)
        if (video != null) {
            // a YouTube video: its own captions (a lyric video's burned-in lines are read by the background search only)
            val r = LyricsYouTube.timedForVideo(t, video, wantKo, StringBuilder()) ?: return NOTHING
            val c = LyricsCandidate(Lyrics.SRC_YOUTUBE, video, t.name ?: "", t.artist ?: "", "", r.srcDurationMs, LyricsCandidate.SYNC_YES)
            return if (save(ctx, t, c, r)) OK else NOTHING
        }
        if (isGenius(url)) {
            val clean = url.trim().substringBefore('#')
            val nm = LyricsGenius.pageMatch(clean, wantKo, base) ?: return NOTHING
            return if (link(ctx, t, base, nm, Lyrics.SRC_GENIUS, clean, "Genius")) OK else NOTHING
        }
        val page = LyricsWeb.pageUrl(url) ?: return UNSUPPORTED
        val nm = LyricsWeb.pageMatch(page) ?: return NOTHING
        return if (link(ctx, t, base, nm, Lyrics.SRC_WEB, page, "Web")) OK else NOTHING
    }

    /** An address, or a Namuwiki article name. */
    @JvmStatic
    fun linkAddress(ctx: Context, t: Player.Track, input: String, base: Lyrics.Result?): Int {
        val s = input.trim()
        if (s.isEmpty()) return NOTHING
        if (s.startsWith("http://", true) || s.startsWith("https://", true)) return linkUrl(ctx, t, s, base)
        val nm = Lyrics.namuDocument(s, null) ?: return NOTHING
        return if (link(ctx, t, base, nm, Lyrics.SRC_NAMU, s, "Namuwiki")) OK else NOTHING
    }

    @JvmStatic
    fun linkText(ctx: Context, t: Player.Track, text: String, base: Lyrics.Result?): Int {
        val nm = parsePasted(text)
        return if (link(ctx, t, base, nm, SRC_PASTE, "", ctx.getString(R.string.lyrics_src_pasted))) OK else NOTHING
    }

    /** A provider's candidate (Genius candidates are pages). */
    @JvmStatic
    fun linkCandidate(ctx: Context, t: Player.Track, c: LyricsCandidate, base: Lyrics.Result?): Int {
        if (c.provider == Lyrics.SRC_GENIUS) return linkUrl(ctx, t, c.id, base)
        val r = LyricsSearch.load(ctx, c, Lyrics.wantNativeKorean(ctx)) ?: return NOTHING
        r.loose = t.duration > 0 && c.durationMs > 0 && Math.abs(t.duration - c.durationMs) > 4500
        return if (save(ctx, t, c, r)) OK else NOTHING
    }

    /**
     * Puts [nm]'s lines on the song: on a copy of its synced lyrics ([base]) when they match them, otherwise as they are.
     */
    private fun link(ctx: Context, t: Player.Track, base: Lyrics.Result?, nm: Lyrics.NamuMatch, provider: String,
                     id: String, label: String): Boolean {
        if (!nm.hasLyrics()) return false
        val wantKo = Lyrics.wantNativeKorean(ctx)
        val b = base?.takeIf { it.synced && it.lines.isNotEmpty() }?.let { Lyrics.copyOf(it) }
        val prev = (b?.source ?: "").replace(Regex("^((Namuwiki|Genius|Web|yure\\.me|" + Regex.escape(ctx.getString(R.string.lyrics_src_pasted)) + ") · )+"), "")
        if (b != null && nm.pairs.size >= 3) {
            for (l in b.lines) { l.trans = null; l.pron = null }
            b.transEngine = null
        }
        var r = Lyrics.resolveWithNamuPriority(nm, b, wantKo)
        val onSynced = r != null && r === b && (r.source ?: "").startsWith("Namuwiki")
        if (!onSynced) r = Lyrics.resolveWithNamuPriority(nm, null, wantKo)
        if (r == null || r.lines.isEmpty()) return false
        r.source = if (onSynced && prev.isNotEmpty()) "$label · $prev" else label
        r.webPage = if (provider == Lyrics.SRC_WEB) id else null
        r.webName = if (provider == Lyrics.SRC_WEB) LyricsWeb.nameOf(id) else null
        r.loose = if (onSynced) r.loose else false
        val c = LyricsCandidate(provider, id, t.name ?: "", t.artist ?: "", "", if (onSynced) b!!.srcDurationMs else 0L,
            if (r.synced) LyricsCandidate.SYNC_YES else LyricsCandidate.SYNC_NO)
        return save(ctx, t, c, r)
    }

    private fun save(ctx: Context, t: Player.Track, c: LyricsCandidate, r: Lyrics.Result): Boolean {
        val key = LyricsPin.keyOf(t) ?: return false
        if (!LyricsPin.write(ctx, key, c, r)) return false
        Lyrics.forget(ctx, t.id)
        return true
    }

    @JvmStatic
    fun backToAutomatic(ctx: Context, t: Player.Track) {
        LyricsPin.remove(ctx, LyricsPin.keyOf(t))
        Lyrics.forget(ctx, t.id)
    }

    @JvmStatic
    fun noLyrics(ctx: Context, t: Player.Track) {
        val key = LyricsPin.keyOf(t) ?: return
        LyricsPin.writeNone(ctx, key)
        Lyrics.forget(ctx, t.id)
    }

    /** "Namuwiki · いばら(Ado)" for the diagnostic; null when the song's lyrics are not linked by hand. */
    @JvmStatic
    fun describe(ctx: Context, t: Player.Track): String? {
        val e = LyricsPin.read(ctx, LyricsPin.keyOf(t)) ?: return null
        val name = when (e.provider) {
            LyricsPin.NONE -> return ctx.getString(R.string.lyrics_hook_none)
            SRC_PASTE -> return ctx.getString(R.string.lyrics_src_pasted)
            else -> Lyrics.PROVIDER_IDS.indexOf(e.provider).let { if (it >= 0) Lyrics.PROVIDER_NAMES[it] else e.provider }
        }
        val what = if (e.provider == Lyrics.SRC_NAMU) e.id else if (e.provider == Lyrics.SRC_GENIUS) e.id.substringAfterLast('/')
            else if (e.provider == Lyrics.SRC_WEB || e.provider == "yure") (try { java.net.URI(e.id).host } catch (x: Exception) { null }) ?: e.id else e.title
        return if (what.isEmpty()) name else "$name · $what"
    }

    // ---- the dialog ---------------------------------------------------------------------------------------------

    private fun toast(ctx: Context, res: Int) = Toast.makeText(ctx, res, Toast.LENGTH_SHORT).show()

    private fun outcomeText(code: Int) = when (code) {
        OK -> R.string.lyrics_hook_done
        UNSUPPORTED -> R.string.lyrics_hook_unsupported
        else -> R.string.lyrics_hook_failed
    }

    private fun clock(ms: Long): String {
        val s = Math.abs(ms) / 1000
        return String.format(java.util.Locale.US, "%d:%02d", s / 60, s % 60)
    }

    @JvmStatic
    fun show(m: MainActivity, t: Player.Track, shown: Lyrics.Result?) {
        val base = Lyrics.copyOf(shown) ?: Lyrics.current(t.id)
        val pad = Ui.dp(20f)
        val root = LinearLayout(m).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, Ui.dp(8f), pad, 0) }
        val query = EditText(m).apply {
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setText((Lyrics.primaryArtist(t.artist) + " " + Lyrics.cleanTitle(t.name ?: "")).trim())
            hint = m.getString(R.string.lyrics_hook_hint)
        }
        root.addView(query)
        val list = LinearLayout(m).apply { orientation = LinearLayout.VERTICAL }
        val status = TextView(m).apply { setPadding(0, Ui.dp(8f), 0, Ui.dp(4f)); alpha = 0.7f }
        var alive = true
        lateinit var dialog: AlertDialog

        fun row(title: String, sub: String?, onTap: () -> Unit): TextView = TextView(m).apply {
            text = if (sub == null) title else "$title\n$sub"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setPadding(0, Ui.dp(10f), 0, Ui.dp(10f))
            minHeight = Ui.dp(44f)
            gravity = Gravity.CENTER_VERTICAL
            val tv = TypedValue()
            if (m.theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)) setBackgroundResource(tv.resourceId)
            setOnClickListener { onTap() }
        }

        fun finish(code: Int) {
            if (!alive) return
            if (code == OK) { toast(m, R.string.lyrics_hook_done); dialog.dismiss() } else status.setText(outcomeText(code))
        }

        fun runLink(job: () -> Int) {
            status.setText(R.string.lyrics_hook_loading)
            Spotify.IO.execute {
                val code = try { job() } catch (e: Exception) { NOTHING }
                Spotify.MAIN.post { finish(code) }
            }
        }

        fun search() {
            val q = query.text.toString().trim()
            list.removeAllViews()
            status.setText(R.string.lyrics_hook_searching)
            Spotify.IO.execute {
                val out = ArrayList<LyricsCandidate>()
                try { out.addAll(LyricsSearch.searchNow(m, t, q)) } catch (_: Exception) {}
                if (LyricsGenius.enabled(m)) try {
                    for (h in LyricsGenius.songHits(q.ifEmpty { Lyrics.primaryArtist(t.artist) + " " + Lyrics.cleanTitle(t.name ?: "") }))
                        out.add(LyricsCandidate(Lyrics.SRC_GENIUS, h.url, h.title, h.artists, "", 0L, LyricsCandidate.SYNC_NO))
                } catch (_: Exception) {}
                Spotify.MAIN.post {
                    if (!alive) return@post
                    status.text = if (out.isEmpty()) m.getString(R.string.lyrics_hook_not_found) else ""
                    for (c in out) {
                        val pi = Lyrics.PROVIDER_IDS.indexOf(c.provider)
                        val sb = StringBuilder(if (pi >= 0) Lyrics.PROVIDER_NAMES[pi] else c.provider)
                        if (c.durationMs > 0) {
                            sb.append(" · ").append(clock(c.durationMs))
                            if (t.duration > 0) {
                                val d = c.durationMs - t.duration
                                if (Math.abs(d) >= 1000) sb.append(" (").append(if (d > 0) "+" else "−").append(clock(d)).append(')')
                            }
                        }
                        when (c.synced) {
                            LyricsCandidate.SYNC_YES -> sb.append(" · ").append(m.getString(R.string.lyrics_hook_synced))
                            LyricsCandidate.SYNC_NO -> sb.append(" · ").append(m.getString(R.string.lyrics_hook_plain))
                        }
                        list.addView(row(c.title + " — " + c.artist, sb.toString()) { runLink { linkCandidate(m, t, c, base) } })
                    }
                }
            }
        }

        query.setOnEditorActionListener { _, id, _ -> if (id == EditorInfo.IME_ACTION_SEARCH) { search(); true } else false }
        root.addView(row(m.getString(R.string.lyrics_hook_search), null) { search() })
        root.addView(row(m.getString(R.string.lyrics_hook_browser), null) { openBrowser(m, t, base, query.text.toString()) })
        // (user 2026-12-02, "가사 직접 연결할때 유튜브는 앱으로 넘어가져서 손택이 안됨", "아니면 링크 붙여넣기를 넣어줘"): a link
        // copied anywhere (YouTube's Share > Copy link, a blog in another browser), filled in from the clipboard
        root.addView(row(m.getString(R.string.lyrics_hook_link_paste), null) {
            ask(m, R.string.lyrics_hook_link_paste, clipLink(m) ?: "", false) { s -> runLink { linkAddress(m, t, s, base) } }
        })
        root.addView(row(m.getString(R.string.lyrics_hook_address), null) {
            ask(m, R.string.lyrics_hook_address, guessDoc(t), false) { s -> runLink { linkAddress(m, t, s, base) } }
        })
        root.addView(row(m.getString(R.string.lyrics_hook_paste), null) {
            ask(m, R.string.lyrics_hook_paste, "", true) { s -> runLink { linkText(m, t, s, base) } }
        })
        if (LyricsPin.has(m, LyricsPin.keyOf(t))) root.addView(row(m.getString(R.string.lyrics_hook_auto), null) {
            backToAutomatic(m, t); toast(m, R.string.lyrics_hook_done); dialog.dismiss()
        })
        root.addView(row(m.getString(R.string.lyrics_hook_none), null) {
            noLyrics(m, t); toast(m, R.string.lyrics_hook_done); dialog.dismiss()
        })
        root.addView(status)
        root.addView(list)
        val scroll = ScrollView(m).apply { addView(root) }
        dialog = AlertDialog.Builder(m)
            .setTitle(R.string.lyrics_hook)
            .setView(scroll)
            .setNegativeButton(R.string.cancel, null)
            .create()
        dialog.setOnDismissListener { alive = false }
        dialog.show()
    }

    /** The first web address on the clipboard, or null. */
    private fun clipLink(c: Context): String? {
        val cm = c.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager ?: return null
        val clip = try { cm.primaryClip } catch (e: Exception) { null } ?: return null
        for (i in 0 until clip.itemCount) {
            val text = clip.getItemAt(i)?.coerceToText(c)?.toString() ?: continue
            Regex("https?://\\S+").find(text)?.let { return it.value }
        }
        return null
    }

    /** "いばら(Ado)": the remembered own-script title, else the title, with the artist in brackets as Namuwiki names songs. */
    private fun guessDoc(t: Player.Track): String {
        val alt = LyricsTitle.cached(t.id)?.takeIf { it.isNotEmpty() }
        val title = alt ?: Lyrics.cleanTitle(t.name ?: "")
        val a = Lyrics.primaryArtist(t.artist)
        return if (a.isEmpty()) title else "$title($a)"
    }

    private fun ask(m: MainActivity, title: Int, initial: String, multi: Boolean, then: (String) -> Unit) {
        val e = EditText(m).apply {
            setText(initial)
            if (multi) {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                minLines = 6
                maxLines = 12
                gravity = Gravity.TOP or Gravity.START
                hint = m.getString(R.string.lyrics_hook_paste_hint)
            } else {
                setSingleLine(true)
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            }
        }
        val f = LinearLayout(m).apply { setPadding(Ui.dp(20f), Ui.dp(8f), Ui.dp(20f), 0); addView(e, LinearLayout.LayoutParams(-1, -2)) }
        AlertDialog.Builder(m)
            .setTitle(title)
            .setView(f)
            .setPositiveButton(R.string.lyrics_hook_link) { _, _ -> then(e.text.toString()) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // ---- the browser ----------------------------------------------------------------------------------------------

    /**
     * A Custom Tab (Samsung Internet when it is installed, else the default browser) on a web search for the lyrics. Its
     * toolbar button and menu item send the page's address to [HookReceiver].
     */
    @JvmStatic
    fun openBrowser(m: MainActivity, t: Player.Track, base: Lyrics.Result?, query: String) {
        pendingTrack = t
        pendingBase = base
        val q = (query.trim().ifEmpty { Lyrics.primaryArtist(t.artist) + " " + Lyrics.cleanTitle(t.name ?: "") }) + " " +
            m.getString(R.string.lyrics_hook_search_word)
        val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Spotify.enc(q)))
        i.putExtras(Bundle().apply { putBinder(CT + "extra.SESSION", null) })
        val back = Intent(m, HookReceiver::class.java).putExtra("track", t.id)
        val pi = PendingIntent.getBroadcast(m, 7, back, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
        val label = m.getString(R.string.lyrics_hook_browser_button)
        val size = Ui.dp(24f)
        val icon = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        Icons.draw(Canvas(icon), Icons.LINK, size / 2f, size / 2f, size.toFloat(), Color.WHITE)
        i.putExtra(CT + "extra.ACTION_BUTTON_BUNDLE", Bundle().apply {
            putParcelable(CT + "customaction.ICON", icon)
            putString(CT + "customaction.DESCRIPTION", label)
            putParcelable(CT + "customaction.PENDING_INTENT", pi)
        })
        i.putExtra(CT + "extra.TINT_ACTION_BUTTON", true)
        i.putParcelableArrayListExtra(CT + "extra.MENU_ITEMS", arrayListOf(Bundle().apply {
            putString(CT + "customaction.MENU_ITEM_TITLE", label)
            putParcelable(CT + "customaction.PENDING_INTENT", pi)
        }))
        val samsung = Intent(i).setPackage(SAMSUNG_INTERNET)
        val target = if (samsung.resolveActivity(m.packageManager) != null) samsung else i
        try { m.startActivity(target) } catch (e: Exception) {
            try { m.startActivity(i) } catch (_: Exception) { toast(m, R.string.lyrics_hook_failed) }
        }
    }

    /** The Custom Tab's "link these lyrics" button: the page's address arrives as the intent's data. */
    class HookReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val url = intent.dataString
            val app = context.applicationContext
            val id = intent.getStringExtra("track")
            val t = pendingTrack?.takeIf { it.id == id } ?: Player.track?.takeIf { it.id == id }
            if (url == null || t == null) { toast(app, R.string.lyrics_hook_failed); return }
            val base = pendingBase
            val done = goAsync()
            Spotify.IO.execute {
                val code = try { linkUrl(app, t, url, base) } catch (e: Exception) { NOTHING }
                Spotify.MAIN.post {
                    toast(app, outcomeText(code))
                    done.finish()
                }
            }
        }
    }
}

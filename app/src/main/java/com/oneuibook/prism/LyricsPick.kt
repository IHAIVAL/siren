package com.oneuibook.prism

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.app.Dialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.view.KeyEvent
import android.view.ViewGroup
import android.view.Window
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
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
 *  - a search box (artist + title at first) and the providers' candidates (LRCLIB, NetEase, QQ, Kugou, Genius);
 *  - "find in the browser": Siren's own browser with a search; its "link these lyrics" button links the page on screen,
 *    which Siren reads itself;
 *  - a lyric video's burned-in Korean lines read now ([LyricsVideoOcr.readNow]);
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
    /** A YouTube video without captions: its burned-in lines are being read ([LyricsVideoOcr.readNow]). */
    const val READING = 3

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
            return if (link(ctx, t, base, nm, LyricsPin.Fill(Lyrics.SRC_NAMU, doc, "Namuwiki", null))) OK else NOTHING
        }
        val video = LyricsYouTube.videoIdOf(url)
        if (video != null) {
            // a YouTube video: its own captions
            val r = LyricsYouTube.timedForVideo(t, video, wantKo, StringBuilder())
            if (r == null) {
                // (user 2026-12-02, "유튜브 영상을 출처로 지정할 방법이 없다"): no captions: the Korean lines burned into the
                // picture are read and put on the song's synced lyrics; kept for the song, so this video stays its source
                val cur = base ?: Lyrics.current(t.id)
                if (cur == null || !cur.synced) return NOTHING
                val app = ctx.applicationContext
                LyricsVideoOcr.readNow(app, t, video) { code -> toast(app, videoOutcome(code)) }
                return READING
            }
            val c = LyricsCandidate(Lyrics.SRC_YOUTUBE, video, t.name ?: "", t.artist ?: "", "", r.srcDurationMs, LyricsCandidate.SYNC_YES)
            return if (saveSync(ctx, t, c, r)) OK else NOTHING
        }
        if (isGenius(url)) {
            val clean = url.trim().substringBefore('#')
            val nm = LyricsGenius.pageMatch(clean, wantKo, base) ?: return NOTHING
            return if (link(ctx, t, base, nm, LyricsPin.Fill(Lyrics.SRC_GENIUS, clean, "Genius", null))) OK else NOTHING
        }
        val page = LyricsWeb.pageUrl(url) ?: return UNSUPPORTED
        val nm = LyricsWeb.pageMatch(page) ?: return NOTHING
        return if (link(ctx, t, base, nm, LyricsPin.Fill(Lyrics.SRC_WEB, page, "Web", null))) OK else NOTHING
    }

    /** An address, or a Namuwiki article name. */
    @JvmStatic
    fun linkAddress(ctx: Context, t: Player.Track, input: String, base: Lyrics.Result?): Int {
        val s = input.trim()
        if (s.isEmpty()) return NOTHING
        if (s.startsWith("http://", true) || s.startsWith("https://", true)) return linkUrl(ctx, t, s, base)
        val nm = Lyrics.namuDocument(s, null) ?: return NOTHING
        return if (link(ctx, t, base, nm, LyricsPin.Fill(Lyrics.SRC_NAMU, s, "Namuwiki", null))) OK else NOTHING
    }

    @JvmStatic
    fun linkText(ctx: Context, t: Player.Track, text: String, base: Lyrics.Result?): Int {
        val nm = parsePasted(text)
        return if (link(ctx, t, base, nm, LyricsPin.Fill(SRC_PASTE, "", ctx.getString(R.string.lyrics_src_pasted), text))) OK else NOTHING
    }

    /** A provider's candidate (Genius candidates are pages). */
    @JvmStatic
    fun linkCandidate(ctx: Context, t: Player.Track, c: LyricsCandidate, base: Lyrics.Result?): Int {
        if (c.provider == Lyrics.SRC_GENIUS) return linkUrl(ctx, t, c.id, base)
        val r = LyricsSearch.load(ctx, c, Lyrics.wantNativeKorean(ctx)) ?: return NOTHING
        r.loose = t.duration > 0 && c.durationMs > 0 && Math.abs(t.duration - c.durationMs) > 4500
        if (r.loose && r.synced) r.srcBpm = TrackBpm.forVersion(c.artist, c.title, c.durationMs)
        return if (saveSync(ctx, t, c, r)) OK else NOTHING
    }

    /**
     * (user 2026-12-02, "둘 다 설정 가능하게") synced lyrics picked by hand: the page or text filled in on the song's
     * lyrics before stays, put on these when its lines match them.
     */
    private fun saveSync(ctx: Context, t: Player.Track, c: LyricsCandidate, r: Lyrics.Result): Boolean {
        val key = LyricsPin.keyOf(t) ?: return false
        val fill = if (r.synced) fillOf(LyricsPin.read(ctx, key)) else null
        val merged = fill?.let { f -> refetch(ctx, f, r)?.let { nm -> merge(ctx, nm, r, f.label) } }
        return save(ctx, t, c, merged ?: r, c, r, if (merged != null) fill else null)
    }

    /** The fill picked by hand, also from a pin made before the two were kept apart. */
    private fun fillOf(e: LyricsPin.Entry?): LyricsPin.Fill? {
        if (e == null || e.none) return null
        e.fill?.let { return it }
        return when (e.provider) {
            Lyrics.SRC_NAMU -> LyricsPin.Fill(e.provider, e.id, "Namuwiki", null)
            Lyrics.SRC_GENIUS -> LyricsPin.Fill(e.provider, e.id, "Genius", null)
            Lyrics.SRC_WEB -> LyricsPin.Fill(e.provider, e.id, "Web", null)
            else -> null
        }
    }

    /** The synced lyrics picked by hand (and their lyrics), also from a pin made before the two were kept apart. */
    private fun syncOf(e: LyricsPin.Entry?): Pair<LyricsCandidate, Lyrics.Result>? {
        if (e == null || e.none) return null
        val sc = e.sync; val sl = e.syncLyrics
        if (sc != null && sl != null) return sc to sl
        if (e.provider in setOf(Lyrics.SRC_LRCLIB, Lyrics.SRC_NETEASE, Lyrics.SRC_QQ, Lyrics.SRC_KUGOU, Lyrics.SRC_BUGS, Lyrics.SRC_YOUTUBE)) {
            val r = e.result ?: return null
            return LyricsCandidate(e.provider, e.id, e.title, e.artist, "", e.durationMs, LyricsCandidate.SYNC_YES) to r
        }
        return null
    }

    /** A fill's lines read again (pasted text from what was kept). Worker thread. */
    private fun refetch(ctx: Context, f: LyricsPin.Fill, base: Lyrics.Result?): Lyrics.NamuMatch? = try {
        when (f.provider) {
            Lyrics.SRC_NAMU -> Lyrics.namuDocument(f.id, null)
            Lyrics.SRC_GENIUS -> LyricsGenius.pageMatch(f.id, Lyrics.wantNativeKorean(ctx), base)
            Lyrics.SRC_WEB -> LyricsWeb.pageMatch(f.id)
            SRC_PASTE -> f.text?.let { parsePasted(it) }
            else -> null
        }?.takeIf { it.hasLyrics() }
    } catch (e: Exception) { null }

    /**
     * [nm]'s lines on a copy of the synced lyrics [base], or null when they don't match them (or [base] isn't synced).
     */
    private fun merge(ctx: Context, nm: Lyrics.NamuMatch, base: Lyrics.Result?, label: String): Lyrics.Result? {
        val b = base?.takeIf { it.synced && it.lines.isNotEmpty() }?.let { Lyrics.copyOf(it) } ?: return null
        val prev = (b.source ?: "").replace(Regex("^((Namuwiki|Genius|Web|yure\\.me|" + Regex.escape(ctx.getString(R.string.lyrics_src_pasted)) + ") · )+"), "")
        if (nm.pairs.size >= 3) {
            for (l in b.lines) { l.trans = null; l.pron = null }
            b.transEngine = null
        }
        val r = Lyrics.resolveWithNamuPriority(nm, b, Lyrics.wantNativeKorean(ctx))
        if (r == null || r !== b || !(r.source ?: "").startsWith("Namuwiki")) return null
        r.source = if (prev.isNotEmpty()) "$label · $prev" else label
        return r
    }

    /**
     * Puts [nm]'s lines on the song: on a copy of its synced lyrics when they match them, otherwise as they are. The
     * synced lyrics are the ones picked by hand when there are; else [base] (what the song shows); else, when that is
     * not synced or the lines don't match it (user 2026-12-02, "가끔 싱크용 가사를 못물어 오던데"), the providers' lyrics
     * looked up now.
     */
    private fun link(ctx: Context, t: Player.Track, base: Lyrics.Result?, nm: Lyrics.NamuMatch, fill: LyricsPin.Fill): Boolean {
        if (!nm.hasLyrics()) return false
        val wantKo = Lyrics.wantNativeKorean(ctx)
        val key = LyricsPin.keyOf(t) ?: return false
        val sync = syncOf(LyricsPin.read(ctx, key))
        var r: Lyrics.Result? = null
        var on: Lyrics.Result? = null
        if (sync != null) { r = merge(ctx, nm, sync.second, fill.label); on = sync.second }
        else {
            val shown = base?.takeIf { it.synced && !it.pinned }
            if (shown != null) { r = merge(ctx, nm, shown, fill.label); on = shown }
            if (r == null) {
                val looked = try { Lyrics.lookup(ctx, t, wantKo, null) } catch (e: Exception) { null }
                    ?: base?.takeIf { it.synced }   // (a pinned page's synced lines when nothing else has them)
                if (looked != null && looked.synced) { r = merge(ctx, nm, looked, fill.label); on = looked }
            }
        }
        val onSynced = r != null
        if (!onSynced && sync != null) return false   // (the synced lyrics picked by hand stay; these lines aren't theirs)
        if (r == null) r = Lyrics.resolveWithNamuPriority(nm, null, wantKo)
        if (r == null || r.lines.isEmpty()) return false
        if (!onSynced) r.source = fill.label
        r.webPage = if (fill.provider == Lyrics.SRC_WEB) fill.id else null
        r.webName = if (fill.provider == Lyrics.SRC_WEB) LyricsWeb.nameOf(fill.id) else null
        r.loose = if (onSynced) on!!.loose else false
        r.srcDurationMs = if (onSynced) on!!.srcDurationMs else 0L
        val c = LyricsCandidate(fill.provider, fill.id, t.name ?: "", t.artist ?: "", "", r.srcDurationMs,
            if (r.synced) LyricsCandidate.SYNC_YES else LyricsCandidate.SYNC_NO)
        return save(ctx, t, c, r, if (onSynced) sync?.first else null, if (onSynced) sync?.second else null, fill)
    }

    private fun save(ctx: Context, t: Player.Track, c: LyricsCandidate, r: Lyrics.Result, sync: LyricsCandidate?,
                     syncLyrics: Lyrics.Result?, fill: LyricsPin.Fill?): Boolean {
        val key = LyricsPin.keyOf(t) ?: return false
        if (!LyricsPin.write(ctx, key, c, r, sync, syncLyrics, fill)) return false
        Lyrics.forget(ctx, t.id)
        return true
    }

    /** "Synced lyrics: automatic": the page or text picked stays, on the providers' lyrics. Worker thread. */
    @JvmStatic
    fun syncToAutomatic(ctx: Context, t: Player.Track) {
        val key = LyricsPin.keyOf(t) ?: return
        val e = LyricsPin.read(ctx, key)
        val fill = fillOf(e)
        LyricsPin.remove(ctx, key)
        Lyrics.forget(ctx, t.id)
        if (fill == null) return
        val nm = refetch(ctx, fill, null) ?: return
        link(ctx, t, null, nm, fill)
    }

    /** "Translation and pronunciation: automatic": the synced lyrics picked stay, as they were loaded. */
    @JvmStatic
    fun fillToAutomatic(ctx: Context, t: Player.Track) {
        val key = LyricsPin.keyOf(t) ?: return
        val sync = syncOf(LyricsPin.read(ctx, key))
        if (sync == null) { LyricsPin.remove(ctx, key); Lyrics.forget(ctx, t.id); return }
        save(ctx, t, sync.first, sync.second, sync.first, sync.second, null)
    }

    /** What is picked by hand now: (synced lyrics, filled lines); null for automatic. Names for the dialog. */
    @JvmStatic
    fun picked(ctx: Context, t: Player.Track): Pair<String?, String?> {
        val e = LyricsPin.read(ctx, LyricsPin.keyOf(t)) ?: return null to null
        if (e.none) return null to null
        if (e.provider == LyricsEdit.SRC_LOCAL) return ctx.getString(R.string.lyrics_local_label) to null
        val s = syncOf(e)?.first?.let { c ->
            val pi = Lyrics.PROVIDER_IDS.indexOf(c.provider)
            (if (pi >= 0) Lyrics.PROVIDER_NAMES[pi] else c.provider) + if (c.title.isNotEmpty()) " · " + c.title else ""
        }
        val f = fillOf(e)?.let { x ->
            val pi = Lyrics.PROVIDER_IDS.indexOf(x.provider)
            val name = if (x.provider == SRC_PASTE) ctx.getString(R.string.lyrics_src_pasted) else if (pi >= 0) Lyrics.PROVIDER_NAMES[pi] else x.label
            val what = when (x.provider) {
                Lyrics.SRC_NAMU -> x.id
                Lyrics.SRC_WEB -> (try { java.net.URI(x.id).host } catch (_: Exception) { null }) ?: x.id
                Lyrics.SRC_GENIUS -> x.id.substringAfterLast('/')
                else -> ""
            }
            if (what.isEmpty()) name else "$name · $what"
        }
        return s to f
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
            LyricsEdit.SRC_LOCAL -> return ctx.getString(R.string.lyrics_local_label)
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
        READING -> R.string.lyrics_video_reading
        UNSUPPORTED -> R.string.lyrics_hook_unsupported
        else -> R.string.lyrics_hook_failed
    }

    /** What a lyric video reading came to ([LyricsVideoOcr.readNow]). */
    private fun videoOutcome(code: Int) = when (code) {
        LyricsVideoOcr.FOUND -> R.string.lyrics_video_done
        LyricsVideoOcr.NO_VIDEO -> R.string.lyrics_video_none
        LyricsVideoOcr.BLOCKED -> R.string.lyrics_video_blocked
        LyricsVideoOcr.NO_MODELS -> R.string.lyrics_video_models
        LyricsVideoOcr.SKIPPED -> R.string.lyrics_hook_failed
        else -> R.string.lyrics_video_nomatch
    }

    private fun clock(ms: Long): String {
        val s = Math.abs(ms) / 1000
        return String.format(java.util.Locale.US, "%d:%02d", s / 60, s % 60)
    }

    @JvmStatic
    fun show(m: MainActivity, t: Player.Track, shown: Lyrics.Result?) {
        // (the song's lyrics as kept, not as shown: borrowed timing is put on them for the screen)
        val base = Lyrics.current(t.id) ?: Lyrics.copyOf(shown)
        val (pickedSync, pickedFill) = picked(m, t)
        val pad = Ui.dp(20f)
        val root = LinearLayout(m).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, Ui.dp(8f), pad, 0) }
        val query = EditText(m).apply {
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setText((Lyrics.primaryArtist(t.artist) + " " + Lyrics.cleanTitle(t.name ?: "")).trim())
            hint = m.getString(R.string.lyrics_hook_hint)
        }
        // (user 2026-12-02, "둘 다 설정 가능하게") two parts: the synced lyrics (the providers' candidates), and the lines
        // filled in on them (pages, a lyric video, pasted text); picking one keeps the other
        fun header(text: String) = TextView(m).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            alpha = 0.75f
            setPadding(0, Ui.dp(14f), 0, Ui.dp(2f))
        }
        root.addView(header(m.getString(R.string.lyrics_pick_sync_now, pickedSync ?: m.getString(R.string.lyrics_pick_auto))))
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
        root.addView(status)
        root.addView(list)
        if (pickedSync != null) root.addView(row(m.getString(R.string.lyrics_pick_sync_auto), null) {
            runLink { syncToAutomatic(m, t); OK }
        })
        root.addView(header(m.getString(R.string.lyrics_pick_fill_now, pickedFill ?: m.getString(R.string.lyrics_pick_auto))))
        root.addView(row(m.getString(R.string.lyrics_hook_browser), null) { openBrowser(m, t, base, query.text.toString()) })
        // (user 2026-12-02, "가사 직접 연결할때 유튜브는 앱으로 넘어가져서 손택이 안됨", "아니면 링크 붙여넣기를 넣어줘"): a link
        // copied anywhere (YouTube's Share > Copy link, a blog in another browser), filled in from the clipboard
        root.addView(row(m.getString(R.string.lyrics_hook_link_paste), null) {
            ask(m, R.string.lyrics_hook_link_paste, clipLink(m) ?: "", false) { s -> runLink { linkAddress(m, t, s, base) } }
        })
        // (user 2026-12-02, "유튜브 영상으로 된 가사들 직접 읽는 기능을 호출할 스위치"): a lyric video's burned-in Korean
        // lines read now, from a YouTube link on the clipboard or from the same search the background reading does
        root.addView(row(m.getString(R.string.lyrics_hook_video), m.getString(R.string.lyrics_hook_video_sub)) {
            val cur = base ?: Lyrics.current(t.id)
            if (cur == null || !cur.synced) { status.setText(R.string.lyrics_video_no_sync); return@row }
            val video = clipLink(m)?.let { LyricsYouTube.videoIdOf(it) }
            status.setText(R.string.lyrics_video_reading)
            // (user 2026-12-02, "영상읽기 진도 정도는 알려줬으면 좋겠네"): the percentage while the sheet is open
            var reading = true
            fun tick() {
                if (!alive || !reading) return
                val p = LyricsVideoOcr.progress(t.id)
                if (p >= 0) status.text = m.getString(R.string.lyrics_video_progress, p)
                status.postDelayed({ tick() }, 1000)
            }
            status.postDelayed({ tick() }, 1000)
            LyricsVideoOcr.readNow(m, t, video) { code ->
                reading = false
                val msg = videoOutcome(code)
                if (alive) status.setText(msg) else toast(m, msg)
            }
        })
        root.addView(row(m.getString(R.string.lyrics_hook_address), null) {
            ask(m, R.string.lyrics_hook_address, guessDoc(t), false) { s -> runLink { linkAddress(m, t, s, base) } }
        })
        root.addView(row(m.getString(R.string.lyrics_hook_paste), null) {
            ask(m, R.string.lyrics_hook_paste, "", true) { s -> runLink { linkText(m, t, s, base) } }
        })
        if (pickedFill != null) root.addView(row(m.getString(R.string.lyrics_pick_fill_auto), null) {
            fillToAutomatic(m, t); toast(m, R.string.lyrics_hook_done); dialog.dismiss()
        })
        root.addView(header(m.getString(R.string.lyrics_pick_both)))
        // (Prism 9.5 A1A6: the song's lyrics written or edited by hand, from a file or a provider's lyrics as a template)
        root.addView(row(m.getString(R.string.lyrics_edit), m.getString(R.string.lyrics_edit_sub)) {
            dialog.dismiss()
            LyricsEdit.show(m, t, shown, null)
        })
        if (LyricsPin.has(m, LyricsPin.keyOf(t))) root.addView(row(m.getString(R.string.lyrics_hook_auto), null) {
            backToAutomatic(m, t); toast(m, R.string.lyrics_hook_done); dialog.dismiss()
        })
        root.addView(row(m.getString(R.string.lyrics_hook_none), null) {
            noLyrics(m, t); toast(m, R.string.lyrics_hook_done); dialog.dismiss()
        })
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
     * The search in Siren's own browser (user 2026-12-02, "삼브 호출 하지 말고 그걸로 링크 따자고 그러면 유튜브앱으로 넘어가질일도
     * 없잖아"; was a Custom Tab in Samsung Internet): full screen, its "link these lyrics" button links the page on screen
     * ([linkUrl]). Pages stay in it: only https loads, an app link's https fallback opens here, and other schemes (the
     * YouTube app, the store, intents) are never handed to another app. No bridge to the page, no file access.
     */
    @SuppressLint("SetJavaScriptEnabled")
    @JvmStatic
    fun openBrowser(m: MainActivity, t: Player.Track, base: Lyrics.Result?, query: String) {
        val q = (query.trim().ifEmpty { Lyrics.primaryArtist(t.artist) + " " + Lyrics.cleanTitle(t.name ?: "") }) + " " +
            m.getString(R.string.lyrics_hook_search_word)
        val w = try { WebView(m) } catch (e: Throwable) { toast(m, R.string.lyrics_hook_failed); return }
        val d = Dialog(m, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val s = w.settings
        s.allowFileAccess = false
        s.allowContentAccess = false
        @Suppress("DEPRECATION") run {
            s.allowFileAccessFromFileURLs = false
            s.allowUniversalAccessFromFileURLs = false
            s.saveFormData = false
        }
        s.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.setSupportMultipleWindows(false)   // (a page's new window opens here)

        val bar = LinearLayout(m).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.rgb(24, 24, 24))
            setPadding(Ui.dp(8f), Ui.dp(6f), Ui.dp(8f), Ui.dp(6f))
        }
        val close = Ui.text(m, m.getString(R.string.apple_close), 15f, Ui.semibold, Color.WHITE)
        close.setPadding(Ui.dp(12f), Ui.dp(10f), Ui.dp(12f), Ui.dp(10f))
        close.setOnClickListener { d.dismiss() }
        val address = Ui.text(m, "", 14f, Ui.medium, Color.argb(190, 255, 255, 255)).apply {
            setSingleLine(true)
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        bar.addView(close)
        bar.addView(address, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val link = Ui.text(m, m.getString(R.string.lyrics_hook_browser_button), 15f, Ui.semibold, Color.WHITE).apply {
            gravity = Gravity.CENTER
            setPadding(Ui.dp(16f), Ui.dp(12f), Ui.dp(16f), Ui.dp(12f))
            background = Ui.round(Ui.ACCENT, 14f)
        }
        val status = Ui.text(m, "", 13f, Ui.medium, Color.argb(200, 255, 255, 255)).apply { gravity = Gravity.CENTER }
        val bottom = LinearLayout(m).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(24, 24, 24))
            setPadding(Ui.dp(16f), Ui.dp(8f), Ui.dp(16f), Ui.dp(20f))
            addView(status, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(link, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        val root = LinearLayout(m).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(w, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(bottom, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        fun shown(url: String?) {
            address.text = try { Uri.parse(url ?: "").host ?: "" } catch (_: Exception) { "" }
            status.text = ""
        }
        w.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest?): Boolean {
                val u = req?.url ?: return true
                val target = inAppTarget(u.toString()) ?: return true
                if (target != u.toString()) view.loadUrl(target)
                return target != u.toString()
            }
            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) { shown(url) }
            override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) { shown(url) }
        }
        var linking = false
        link.setOnClickListener {
            val url = w.url
            if (linking || url == null) return@setOnClickListener
            linking = true
            status.setText(R.string.lyrics_hook_loading)
            val app = m.applicationContext
            Spotify.IO.execute {
                val code = try { linkUrl(app, t, url, base) } catch (e: Exception) { NOTHING }
                Spotify.MAIN.post {
                    linking = false
                    if (code == OK || code == READING) { toast(app, outcomeText(code)); try { d.dismiss() } catch (_: Exception) {} }
                    else status.setText(outcomeText(code))
                }
            }
        }
        d.setOnKeyListener { _, key, e ->
            if (key == KeyEvent.KEYCODE_BACK && e.action == KeyEvent.ACTION_UP && w.canGoBack()) { w.goBack(); true }
            else key == KeyEvent.KEYCODE_BACK && w.canGoBack()
        }
        d.setContentView(root)
        d.setOnDismissListener { try { w.stopLoading(); w.destroy() } catch (_: Exception) {} }
        d.show()
        w.loadUrl("https://www.google.com/search?q=" + Spotify.enc(q))
    }

    /**
     * Where the in-app browser goes for a link to [url]: the address itself for https, the https fallback of an app link
     * ("intent://…;S.browser_fallback_url=…"), and null (stay on the page) for anything else. Pure, for tests.
     */
    @JvmStatic
    fun inAppTarget(url: String): String? {
        val lower = url.lowercase()
        if (lower.startsWith("https://")) return url
        if (lower.startsWith("intent:")) {
            val fb = Regex("S\\.browser_fallback_url=([^;]+)").find(url)?.groupValues?.get(1) ?: return null
            val dec = try { java.net.URLDecoder.decode(fb, "UTF-8") } catch (_: Exception) { return null }
            return if (dec.lowercase().startsWith("https://")) dec else null
        }
        return null
    }
}

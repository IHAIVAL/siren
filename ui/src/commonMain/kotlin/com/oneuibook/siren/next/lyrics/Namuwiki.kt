package com.oneuibook.siren.next.lyrics

import java.net.URLEncoder
import java.util.Locale

/**
 * Namuwiki song articles (ported from the old app): the article named after the song (or one a web search finds), its
 * lyrics foldout or "가사" section, as (original, Korean, pronunciation) lines or plain lines for a Korean song. The app's
 * own name as User-Agent; a bot check stops the lookup at once (never bypassed).
 */
class Namuwiki(private val http: LyricsHttp, private val web: WebSearch?) {

    /**
     * What an article gave: translated lines, or plain lines (a Korean song). [options]: each lyrics foldout's translated
     * lines when the song's part has several (TV ver. / Full ver., 3.0.1 N5); [pairs] is the longest of them.
     */
    /** [url]: the article's address (3.0.1: the source sheet names namu.wiki when the web's turn took it). */
    data class Match(val pairs: List<PageLine>, val plain: List<String>, val options: List<List<PageLine>> = listOf(pairs), val url: String? = null) {
        val hasLyrics: Boolean get() = pairs.size >= 3 || plain.size >= 4
    }

    /**
     * The song's article: by its own-script title first when it is known ([LyricsQuery.alt]), then by the title; a Latin
     * title nobody has looked up yet is looked up ([resolveAlt], old LyricsTitle) and asked by that; then the article a
     * web search finds.
     *
     * [accept]: the lyrics there are this song's by their text (3.0.1 N1, back shot: the page writes 音田 雅則 as
     * "오토다 마사노리", so looking for the name as Spotify spells it threw the right article away). With it the article
     * need not name the artist, and an article whose lyrics are not accepted is passed over for the next one. Without it
     * the artist's name must be on the page (spaces and marks left out). [flaky]\[0] is set when an answer was missing
     * (no answer, a server error, a bot check, a search that did not answer): nothing found may not mean none there.
     */
    fun find(q: LyricsQuery, log: StringBuilder? = null, resolveAlt: (() -> String?)? = null, accept: ((Match) -> Boolean)? = null,
             flaky: BooleanArray? = null, searched: (() -> List<String>?)? = null): Match? {
        val artist = q.primary
        val bot = BooleanArray(1)
        val shaky = flaky ?: BooleanArray(1)
        q.alt?.let { a -> byName(q.copy(title = a, alt = null), log, bot, accept, shaky)?.let { return it }; if (bot[0]) return null }
        byName(q, log, bot, accept, shaky)?.let { return it }
        if (bot[0]) return null
        if (q.alt == null && resolveAlt != null && LyricsTitle.isLatinOnly(q.clean)) resolveAlt()?.let { a ->
            byName(q.copy(title = a, alt = null), log, bot, accept, shaky)?.let { return it }
            if (bot[0]) return null
        }
        // (user 12-01, "구글에 서치를 해서 나무위키를 후크 하면"): the article a web search finds
        // (3.0.1 N4: with [accept], also an article named otherwise (the album's, the singer's, an anime's "…/음악") read at
        // the part named after the song)
        // (3.0.1 P2: [searched], the namu.wiki links the song's own web search found; its own "site:" search only without them)
        val shared = searched?.invoke()?.let { pickDocs(it, artist, q.clean, others = accept != null) }.orEmpty()
        val docs = shared.ifEmpty { web?.let { namuDocs(it, artist, q.clean, log, shaky, others = accept != null) }.orEmpty() }
        for (doc in docs) {
            val named = docFits(doc, q.clean)
            val m = document(doc, if (accept != null) null else artist, log, shaky, title = if (named) null else q.clean) ?: continue
            if (accept != null && !accept(m)) { log?.append("$doc: lyrics did not fit\n"); continue }
            return m
        }
        return null
    }

    /** The articles named after the song ("title(artist)" and the like); [bot]\[0] set when Namuwiki asked for a bot check. */
    private fun byName(q: LyricsQuery, log: StringBuilder?, bot: BooleanArray, accept: ((Match) -> Boolean)?, flaky: BooleanArray): Match? {
        val artist = q.primary
        val title = q.title.trim()
        for (doc in candidates(artist, title, q.clean).take(4)) {
            val html = get(doc, 5500, log, flaky) ?: continue
            if (isChallenge(html)) { log?.append("$doc: bot check\n"); bot[0] = true; flaky[0] = true; return null }
            if (!isSongArticle(html, artist, title, q.clean, checkArtist = accept == null)) { log?.append("$doc: not this song's article\n"); continue }
            val m = parse(html, q.clean.ifEmpty { title }).copy(url = articleUrl(doc))
            log?.append("$doc: ${m.pairs.size} translated lines, ${m.plain.size} plain lines\n")
            if (!m.hasLyrics) continue
            if (accept != null && !accept(m)) { log?.append("$doc: lyrics did not fit\n"); continue }
            return m
        }
        return null
    }

    /** One article by its name; with [artist] the article must name the artist (one a web search found). */
    fun document(doc: String, artist: String?, log: StringBuilder? = null, flaky: BooleanArray? = null, title: String? = null): Match? {
        val html = get(doc.trim(), 7000, log, flaky) ?: return null
        if (isChallenge(html)) flaky?.set(0, true)
        return fromHtml(html, doc, artist, log, title)
    }

    /**
     * [doc]'s lyrics read from its page as it is at hand: fetched ([document]), or the page the user has open in Siren's
     * own browser (b106, user 12-13 "나무위키 가사 있는데 못불러옴": the browser showed batta "chase"'s article with its
     * lyrics, and "이 가사 연결" said it could not load them).
     */
    fun fromHtml(html: String, doc: String, artist: String? = null, log: StringBuilder? = null, title: String? = null): Match? {
        if (isChallenge(html)) { log?.append("$doc: bot check\n"); return null }
        if (!artist.isNullOrEmpty() && !namesArtist(html, artist)) { log?.append("$doc: does not name the artist\n"); return null }
        // ([title]: an article named otherwise is read only at a part named after the song, never its one foldout)
        if (title != null && !hasPartNamed(html, title)) { log?.append("$doc: no part named after the song\n"); return null }
        val m = parse(html, title ?: LyricsText.cleanTitle(doc.replace(Regex("\\s*\\([^)]*\\)\\s*$"), "").trim()))
        log?.append("$doc: ${html.length} chars, ${m.pairs.size} translated lines, ${m.plain.size} plain lines\n")
        return m.takeIf { it.hasLyrics }?.copy(url = articleUrl(doc))
    }

    /** [doc]'s page, or null (logged); [flaky]\[0] set when that was not a plain "no such article" (no answer, 403, 429, 5xx). */
    private fun get(doc: String, timeout: Int, log: StringBuilder? = null, flaky: BooleanArray? = null): String? {
        val a = runCatching { http.answer(articleUrl(doc), emptyMap(), timeout) }.getOrNull()
        val body = a?.body?.takeIf { it.isNotEmpty() }
        if (body == null) {
            log?.append("$doc: HTTP ${a?.code ?: "failed"}\n")
            if (a == null || a.code == 403 || a.code == 429 || a.code >= 500) flaky?.set(0, true)
        }
        return body
    }

    /**
     * Article names a web search finds for the song, named after it (search order), at most three; with [others] those
     * named otherwise after them (3.0.1 N4), the artist's own article left out.
     */
    private fun namuDocs(web: WebSearch, artist: String, title: String, log: StringBuilder?, flaky: BooleanArray, others: Boolean = false): List<String> {
        if (title.isBlank()) return emptyList()
        val links = web.webSearch("site:namu.wiki $title $artist", log) ?: run { log?.append("search: no answer\n"); flaky[0] = true; return emptyList() }
        return pickDocs(links.map { it.url }, artist, title, others)
    }

    /** Of search result links, the articles named after the song (and with [others] those named otherwise after them), at most three. */
    private fun pickDocs(links: List<String>, artist: String, title: String, others: Boolean): List<String> {
        if (title.isBlank()) return emptyList()
        val na = LyricsText.norm(artist)
        val docs = ArrayList<String>()
        val other = ArrayList<String>()
        for (l in links) {
            val doc = docOf(l) ?: continue
            val nd = LyricsText.norm(doc)
            if (nd.isEmpty() || nd == na || doc.contains(':') || doc in docs || doc in other) continue
            if (!docFits(doc, title)) { if (others) other += doc; continue }
            if (doc.contains('/') && LyricsText.norm(doc.substringBefore('/')) == na && !docNames(doc, title)) continue
            docs += doc
        }
        return (docs.sortedBy { if (docNames(it, title)) 0 else 1 } + other).take(3)
    }

    companion object {
        private val DETAILS_LYRICS = Regex("(?is)<summary\\b[^>]*>[^<]*가사[^<]*</summary>(.*?)</details>")
        private val DT_LYRICS = Regex("(?is)<dt\\b[^>]*>((?:(?!</dt>).)*?)</dt>\\s*<dd\\b[^>]*>(.*?)</dd>")
        private val RUBY = Regex("(?is)<(?:rt|rp)\\b[^>]*>.*?</(?:rt|rp)>")
        private val BREAK = Regex("(?i)<(?:br\\b[^>]*|/p\\s*|/div\\s*|/li\\s*|/td\\s*|/th\\s*|/tr\\s*|/dt\\s*|/dd\\s*|/h[1-6]\\s*)>")
        private val SCRIPT_STYLE = Regex("(?is)<(?:script|style|noscript)\\b[^>]*>.*?</(?:script|style|noscript)>")
        private val TR = Regex("(?is)<tr\\b[^>]*>(.*?)</tr>")
        private val TD = Regex("(?is)<td\\b[^>]*>(.*?)</td>")
        private val ROW_ORIG = Regex("(?i)background(?:-color)?\\s*:")
        private val TITLE = Regex("(?is)<title[^>]*>(.*?)</title>")
        private val HEADING = Regex("(?is)<h([1-6])\\b[^>]*>(.*?)</h\\1>")
        private val LATIN = Regex("[A-Za-z]")
        private val ROMAJI_WORD = Regex("(?:(?:([kgsztdbphfjmr])(?=\\1)|t(?=ch))?(?:ky|gy|sh|ch|ts|ny|hy|by|py|my|ry|j|f|[kgsztdnhbpmyrwv])?[aeiou]|n(?![aeiouy]))+")

        fun candidates(artist: String, title: String, clean: String): List<String> {
            val base = clean.ifEmpty { title }
            val out = LinkedHashSet<String>()
            if (base.isEmpty()) return emptyList()
            if (artist.isNotEmpty()) {
                val a = artist.trim()
                out += "$base($a)"
                val p = a.indexOf('('); val e = a.indexOf(')')
                if (p > 0 && e > p) {
                    a.substring(0, p).trim().takeIf { it.isNotEmpty() }?.let { out += "$base($it)" }
                    a.substring(p + 1, e).trim().takeIf { it.isNotEmpty() }?.let { out += "$base($it)" }
                }
            }
            out += base; out += "$base(노래)"; out += "$base(곡)"
            if (title.isNotEmpty() && title != base) out += title
            return out.toList()
        }

        /** "IVE (아이브)" → IVE (아이브), IVE, 아이브; a romaji name also in Hangul, both orders (user 12-02). */
        fun artistAliases(artist: String): List<String> {
            val a = artist.trim()
            if (a.isEmpty()) return emptyList()
            val out = LinkedHashSet<String>()
            out += a
            val p = a.indexOf('('); val e = a.indexOf(')')
            if (p > 0 && e > p) { out += a.substring(0, p).trim(); out += a.substring(p + 1, e).trim() }
            artistReading(a)?.let { h -> out += h; val w = h.split(" "); if (w.size == 2) out += w[1] + " " + w[0] }
            return out.filter { it.isNotEmpty() }
        }

        /** A romaji name the way Korean pages write it ("Hoshimachi Suisei" → "호시마치 스이세이"), or null. */
        fun artistReading(artist: String): String? {
            if (!isLatinOnly(artist)) return null
            val h = Romaji.romajiToHangul(artist) ?: return null
            return h.takeIf { (LyricsText.scripts(it) and 4.inv()) == 0 && LyricsText.norm(it).length >= 2 }
        }

        fun isLatinOnly(s: String?): Boolean {
            if (s.isNullOrBlank()) return false
            var letters = 0
            for (ch in s) {
                if (!ch.isLetter()) continue
                letters++
                if (Character.UnicodeScript.of(ch.code) != Character.UnicodeScript.LATIN) return false
            }
            return letters >= 2
        }

        /** [doc]'s address. */
        fun articleUrl(doc: String): String = "https://namu.wiki/w/" + URLEncoder.encode(doc.trim(), "UTF-8").replace("+", "%20")

        /** The article name in a namu.wiki link, or null. */
        fun docOf(url: String): String? {
            val i = url.indexOf("namu.wiki/w/")
            if (i < 0) return null
            val raw = url.substring(i + 12).substringBefore('?').substringBefore('#')
            return runCatching { java.net.URLDecoder.decode(raw.replace("+", "%2B"), "UTF-8") }.getOrNull()?.takeIf { it.isNotBlank() }
        }

        fun isChallenge(html: String): Boolean {
            val head = html.take(4000).lowercase(Locale.ROOT)
            if ("just a moment" in head || "cf-browser-verification" in head || "challenge-platform" in head || "attention required" in head) return true
            return !LyricsText.hasHangul(html)
        }

        fun parse(html: String, title: String?): Match {
            val options = pairOptions(html, title)
            return Match(options.maxByOrNull { it.size } ?: emptyList(), plainLines(html, title), options.ifEmpty { listOf(emptyList()) })
        }

        private fun cellLines(html: String): List<String> {
            var s = RUBY.replace(html, "")
            s = BREAK.replace(s, "\n")
            s = Html.decode(Html.TAG.replace(s, ""))
            return s.split('\n').map { it.replace(' ', ' ').replace(Regex("\\[[0-9]+\\]"), "").trim() }.filter { it.isNotEmpty() }
        }

        private fun junkShare(lines: List<String>) = if (lines.isEmpty()) 1f else lines.count { Pairs.isJunkLine(it) } / lines.size.toFloat()

        /** The foldout's lines, without the member colour legend ("ALL 카리나 지젤 윈터 닝닝") at the top. */
        fun blockLines(block: String): List<String> = cellLines(block).dropWhile { isMemberLegend(it) }

        fun isMemberLegend(line: String): Boolean {
            val t = line.trim()
            val tok = t.split(Regex("\\s+"))
            if (tok.size < 3) return false
            val all = tok[0].equals("ALL", true) || tok[0] == "전원" || tok[0] == "모두"
            if (tok.any { it.length > 6 }) return false
            val names = tok.count { LyricsText.hasHangul(it) || it.equals("ALL", true) }
            return all || names == tok.size && t.length <= 40 && !t.matches(Regex(".*[,.!?~].*"))
        }

        /**
         * A foreign song written as original + Korean translation (Japanese: + reading), strictly alternating; a Korean
         * song mixes English and Korean freely (9.5.30: it must not be read as translations).
         */
        fun isTranslationLayout(lines: List<String>): Boolean {
            var foreign = 0; var followed = 0; var hangul = 0; var orphan = 0
            fun ko(i: Int) = LyricsText.hasHangul(lines[i])
            // (3.0.1 N6, back shot: "[Intro]" marks, romaji under each Japanese line and English lines the page leaves
            // untranslated took a Japanese song's article for a Korean song's): in a Japanese or Chinese song's lyrics a
            // romaji line between an original and its Korean line is the original's sound, and an English line without a
            // Korean line after it is not counted
            val cjk = lines.count { !LyricsText.hasHangul(it) && Pairs.hasCjk(it) } >= 4
            fun romajiAt(i: Int) = cjk && i >= 1 && i + 1 < lines.size && Pairs.hasCjk(lines[i - 1]) && !ko(i - 1) && Pairs.isRomajiLine(lines[i]) && ko(i + 1)
            for (i in lines.indices) {
                val l = lines[i]
                if (Pairs.isMetaLine(l) || Pairs.isJunkLine(l) || !Pairs.hasLetters(l)) continue
                if (romajiAt(i)) continue
                if (!ko(i)) {
                    val next = if (i + 1 < lines.size && romajiAt(i + 1)) i + 2 else i + 1
                    val isFollowed = next < lines.size && ko(next)
                    if (cjk && !isFollowed && !Pairs.hasCjk(l)) continue
                    foreign++; if (isFollowed) followed++
                }
                else {
                    hangul++
                    val after = (i >= 1 && !ko(i - 1) && Pairs.hasLetters(lines[i - 1])) || (i >= 2 && ko(i - 1) && !ko(i - 2) && Pairs.hasLetters(lines[i - 2])) ||
                        (i >= 3 && ko(i - 1) && romajiAt(i - 2))
                    if (!after) orphan++
                }
            }
            return foreign >= 4 && hangul >= 4 && followed >= foreign * .75f && orphan <= hangul * .15f
        }

        /** A heading in [html] named after the song [title] (an album's or anime's article with the song's own part, N4). */
        fun hasPartNamed(html: String, title: String): Boolean {
            val nt = LyricsText.norm(LyricsText.cleanTitle(title))
            if (nt.isEmpty()) return false
            return HEADING.findAll(html).any { LyricsText.norm(LyricsText.cleanTitle(headingText(it.groupValues[2]))) == nt }
        }

        /** "3.1. Supernova[편집]" → "Supernova" */
        private fun headingText(h: String): String = Html.decode(Html.TAG.replace(h, " ")).replace(' ', ' ').trim()
            .replace(Regex("^[0-9]+(?:\\.[0-9]+)*\\.?\\s*"), "").replace(Regex("\\s*\\[?편집\\]?$"), "").trim()

        private fun isLyricsHeading(name: String): Boolean {
            val n = name.replace(" ", "")
            return n.startsWith("가사") || n.endsWith("가사") || n == "Lyrics"
        }

        /** [foldouts]: every lyrics foldout in the part (TV ver. / Full ver., 3.0.1 N5); [foldout] the first. */
        private class Region(val html: String, val foldout: String?, val lyricsHeading: Boolean, val foldouts: List<String> = listOfNotNull(foldout))

        private fun dtFoldouts(html: String): List<String> = DT_LYRICS.findAll(html).mapNotNull { m ->
            val t = Html.decode(Html.TAG.replace(m.groupValues[1], "")).replace(" ", "")
            m.groupValues[2].takeIf { "가사" in t && t.length <= 24 }
        }.toList()

        private fun foldouts(region: String): List<String> = DETAILS_LYRICS.findAll(region).map { it.groupValues[1] }.toList() + dtFoldouts(region)

        /**
         * Where the song's lyrics are, by the section headings (never the whole page): a "가사" section inside the
         * song's own section, a "가사" section, the section named after the song; with no such heading only an article
         * with exactly one lyrics foldout.
         */
        private fun region(body: String, title: String?): Region? {
            val hs = HEADING.findAll(body).toList()
            val names = hs.map { headingText(it.groupValues[2]) }
            val nt = if (title == null) "" else LyricsText.norm(LyricsText.cleanTitle(title))
            fun lv(i: Int) = hs[i].groupValues[1].toInt()
            var best = -1; var bestScore = 0
            for (i in hs.indices) {
                if (lv(i) <= 1) continue
                val name = names[i]
                var score = 0
                if (isLyricsHeading(name)) {
                    score = 3
                    for (j in i - 1 downTo 0) if (lv(j) < lv(i)) { if (nt.isNotEmpty() && LyricsText.norm(LyricsText.cleanTitle(names[j])) == nt) score = 5; break }
                } else if (nt.isNotEmpty() && LyricsText.norm(LyricsText.cleanTitle(name)) == nt) score = 2
                if (score > bestScore) { bestScore = score; best = i }
            }
            if (best >= 0) {
                val end = (best + 1 until hs.size).firstOrNull { lv(it) <= lv(best) }?.let { hs[it].range.first } ?: body.length
                val region = body.substring(hs[best].range.last + 1, end)
                val folds = foldouts(region)
                if (folds.isNotEmpty() || bestScore >= 3) return Region(region, folds.firstOrNull(), bestScore >= 3, folds)
            }
            val all = DETAILS_LYRICS.findAll(body).map { it.groupValues[1] }.toList() + dtFoldouts(body)
            return if (all.size == 1) Region(all[0], all[0], false) else null
        }

        /**
         * A lyrics table of one row per line (0.0.9 feedback, CHAINSAW BLOOD): the original line's cell coloured and in
         * bold, the rows after it in a plain cell its pronunciation and its translation. An English line the page leaves
         * untranslated has no rows after it, so the lines are told apart by the cell, not by their order or their
         * letters (the text-only reading took the article for a Korean song's, and a Korean note in an original's cell
         * for the line before's translation). Empty when the table is not of this kind.
         */
        fun rowPairs(block: String): List<PageLine> {
            val rows = TR.findAll(block).map { tr -> TD.findAll(tr.groupValues[1]).map { it.groupValues[0] }.toList() }.toList()
            if (rows.count { it.size == 1 } < 8) return emptyList()
            val out = ArrayList<PageLine>()
            var i = 0
            fun isOrig(cell: String) = ROW_ORIG.containsMatchIn(cell.substringBefore('>')) && "<strong" in cell
            var origs = 0
            while (i < rows.size) {
                val r = rows[i]
                if (r.size != 1 || !isOrig(r[0])) { i++; continue }
                origs++
                val a = cellLines(r[0]).joinToString(" ")
                i++
                val after = ArrayList<String>()
                while (i < rows.size && rows[i].size == 1 && !isOrig(rows[i][0])) { cellLines(rows[i][0]).joinToString(" ").takeIf { it.isNotEmpty() }?.let { after += it }; i++ }
                if (a.length < 2 || a.length > 180 || LyricsText.hasHangul(a) || !Pairs.hasLetters(a) || Pairs.isMetaLine(a) || Pairs.isJunkLine(a)) continue
                val ko = after.filter { LyricsText.hasHangul(it) && !Pairs.isMetaLine(it) && !Pairs.isJunkLine(it) && it.length <= 180 }.takeLast(2)
                if (ko.isEmpty()) continue
                out += PageLine(a, ko.last(), if (ko.size == 2) ko[0] else null)
            }
            return if (origs >= 4 && out.size >= 3) out else emptyList()
        }

        fun pairs(html: String, title: String?): List<PageLine> = pairOptions(html, title).maxByOrNull { it.size } ?: emptyList()

        /** One foldout's translated lines (a row table, else lines in a row), or empty. */
        private fun foldoutPairs(f: String): List<PageLine> {
            rowPairs(f).takeIf { it.isNotEmpty() }?.let { return it }
            val bl = blockLines(f)
            return if (junkShare(bl) <= .3f && isTranslationLayout(bl)) Pairs.fromSequential(bl) else emptyList()
        }

        /**
         * The translated lines of each lyrics foldout in the song's part (3.0.1 N5: TV ver. / Full ver., only the first
         * was read), else of the part itself; empty when there are none.
         */
        fun pairOptions(html: String, title: String?): List<List<PageLine>> {
            val reg = region(SCRIPT_STYLE.replace(html, ""), title) ?: return emptyList()
            if (reg.foldouts.isNotEmpty()) {
                val each = reg.foldouts.map { foldoutPairs(it) }.filter { it.isNotEmpty() }
                if (each.isNotEmpty() || !reg.lyricsHeading) return each
            } else rowPairs(reg.html).takeIf { it.isNotEmpty() }?.let { return listOf(it) }
            return listOfNotNull(regionPairs(reg).takeIf { it.isNotEmpty() })
        }

        private fun regionPairs(reg: Region): List<PageLine> {
            // (user 12-01, SPECIALZ) a "가사" section written straight in, without a foldout
            if (reg.lyricsHeading) {
                val bl = blockLines(reg.html)
                if (isTranslationLayout(bl)) Pairs.fromSequential(bl).takeIf { it.size >= 3 }?.let { return it }
            }
            // older articles: an original cell and a Korean cell side by side
            val out = ArrayList<PageLine>()
            for (tr in TR.findAll(reg.html)) {
                val cells = TD.findAll(tr.groupValues[1]).map { it.groupValues[1] }.toList()
                if (cells.size < 2) continue
                var orig: List<String>? = null; var ko: List<String>? = null
                for (c in cells) {
                    val lines = cellLines(c)
                    if (lines.isEmpty()) continue
                    val k = lines.count { LyricsText.hasHangul(it) } * 2 > lines.size
                    if (!k && orig == null && lines.any { Pairs.hasLetters(it) }) orig = lines
                    else if (k && !(lines.size == 1 && Pairs.isMetaLine(lines[0]))) ko = lines
                }
                val o = orig ?: continue; val k = ko ?: continue
                val n = minOf(o.size, k.size)
                if (n == 0 || kotlin.math.abs(o.size - k.size) > maxOf(2, n / 3)) continue
                for (i in 0 until n) if (!LyricsText.hasHangul(o[i]) && LyricsText.hasHangul(k[i]) && !Pairs.isMetaLine(k[i]) && !Pairs.isJunkLine(o[i]) && !Pairs.isJunkLine(k[i])) out += PageLine(o[i], k[i])
            }
            return if (out.size >= 2) out else emptyList()
        }

        fun plainLines(html: String, title: String?): List<String> {
            val reg = region(SCRIPT_STYLE.replace(html, ""), title) ?: return emptyList()
            val block = reg.foldout ?: (if (reg.lyricsHeading) reg.html else null) ?: return emptyList()
            if (rowPairs(block).isNotEmpty()) return emptyList()
            val lines = blockLines(block)
            if (junkShare(lines) > .3f || isTranslationLayout(lines)) return emptyList()
            return lines.filter { it.length <= 180 && !Pairs.isMetaLine(it) && !Pairs.isJunkLine(it) }
        }

        /**
         * Does the page name [artist] (or one of its [artistAliases])? Spaces and marks left out on both sides (3.0.1 N1:
         * Spotify's "音田 雅則" against a page's "音田雅則").
         */
        fun namesArtist(html: String, artist: String): Boolean {
            val aliases = artistAliases(artist).filter { it.length >= 2 }
            if (aliases.isEmpty()) return true
            val lower = html.lowercase(Locale.ROOT)
            if (aliases.any { lower.contains(it.lowercase(Locale.ROOT)) }) return true
            val n = aliases.map { LyricsText.norm(it) }.filter { it.length >= 2 }
            if (n.isEmpty()) return false
            val page = LyricsText.norm(Html.TAG.replace(SCRIPT_STYLE.replace(html, " "), " "))
            return n.any { page.contains(it) }
        }

        /**
         * Is this page the article about this song by this artist? [checkArtist] false: the artist is not looked for
         * (the lyrics are judged by their text instead, [find]'s accept).
         */
        fun isSongArticle(html: String, artist: String, origTitle: String, clean: String, checkArtist: Boolean = true): Boolean {
            var title = TITLE.find(html)?.let { Html.decode(Html.TAG.replace(it.groupValues[1], "")).trim() } ?: ""
            title = title.replace(Regex("\\s*-\\s*나무위키\\s*$"), "").trim()
            if (title.isEmpty()) return false
            var base = title; var paren: String? = null
            val p = title.lastIndexOf('(')
            if (p > 0 && title.endsWith(")")) { base = title.substring(0, p).trim(); paren = title.substring(p + 1, title.length - 1).trim() }
            val nb = LyricsText.norm(base); val nc = LyricsText.norm(clean); val no = LyricsText.norm(origTitle)
            val titleOk = nb.isNotEmpty() && (nb == nc || nb == no ||
                (nc.length >= 3 && (nc in nb || nb in nc) && minOf(nb.length, nc.length) * 10 >= maxOf(nb.length, nc.length) * 7))
            if (!titleOk) return false
            val aliases = artistAliases(artist)
            if (paren != null) {
                val np = LyricsText.norm(paren)
                val ok = np == "노래" || np == "곡" || np == "싱글" || np.startsWith("노래") || np.endsWith("노래") || np.endsWith("곡") ||
                    aliases.any { val n = LyricsText.norm(it); n.isNotEmpty() && (n in np || np in n) } || !checkArtist
                if (!ok) return false
            }
            if (checkArtist && !namesArtist(html, artist)) return false
            return "작사" in html || "작곡" in html || "수록" in html || "발매" in html
        }

        private fun docBase(doc: String): String = doc.trim().substringAfterLast('/').trim().replace(Regex("\\s*\\([^)]*\\)\\s*$"), "").trim()

        /** The article name names the song: the same, or one holding the other with at most 30 % more. */
        fun docNames(doc: String, title: String): Boolean {
            val nb = LyricsText.norm(docBase(doc)); val nt = LyricsText.norm(LyricsText.cleanTitle(title))
            if (nb.isEmpty() || nt.isEmpty()) return false
            if (nb == nt) return true
            return minOf(nb.length, nt.length) >= 3 && (nt in nb || nb in nt) && minOf(nb.length, nt.length) * 10 >= maxOf(nb.length, nt.length) * 7
        }

        /** Named after the song, or a romaji title and an article named in another script (user 12-02, 0.9.53 "Gift"). */
        fun docFits(doc: String, title: String): Boolean {
            if (docNames(doc, title)) return true
            val base = docBase(doc); val t = LyricsText.cleanTitle(title).lowercase(Locale.ROOT)
            if (base.isEmpty() || LATIN.containsMatchIn(base) || !isLatinOnly(t)) return false
            val words = t.split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
            return words.isNotEmpty() && words.all { ROMAJI_WORD.matches(it) }
        }
    }
}

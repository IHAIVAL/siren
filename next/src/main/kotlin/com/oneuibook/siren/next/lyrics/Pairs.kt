package com.oneuibook.siren.next.lyrics

/**
 * A page's lyrics as (original, Korean) lines, ported from the old app: [ko] the translation, [pron] how it sounds in
 * Hangul when the page gives both (the first of two Korean lines, user 12-01).
 */
data class PageLine(val orig: String, val ko: String?, val pron: String? = null)

/** Putting a page's lines on synced lyrics: by their text, whatever the line breaks (old namuRetime / applyNamuwikiPairs). */
object Pairs {
    /**
     * A line's letters for finding it in the other text: [LyricsText.norm], katakana read as hiragana (b87, user 12-12
     * 風神: a page may write Apple's "ジリジリ" as "じりじり"). One letter for one, so the places stay.
     */
    private fun norm(s: String) = LyricsText.norm(s).let { t ->
        if (t.none { it in 'ァ'..'ヶ' }) t else String(CharArray(t.length) { i -> t[i].let { c -> if (c in 'ァ'..'ヶ') c - 0x60 else c } })
    }

    /** Diagnostics only (a networked probe on CI): each step of [retime] described, or null (always null in the app). */
    @Volatile var trace: ((String) -> Unit)? = null

    /**
     * The last [retime]s in this run, one short text each, for the self test's lyrics row (b105, user 12-13 NEO JAPAN
     * "여기 누락": the list ended at ディストピア, NetEase's lines with a Naver blog's translations; the cloud reaches
     * neither, so one device report tells whether the synced source's own lines stop there or the page's lines were left
     * out): the synced lines' count and their last ones, the page's, which page lines were left out, and the result's end.
     */
    object Log {
        private const val KEEP = 4
        private val q = ArrayDeque<String>()
        @Synchronized fun add(s: String) { q.addLast(s); while (q.size > KEEP) q.removeFirst() }
        @Synchronized fun text(): String = q.joinToString("\n")
        @Synchronized fun clear() = q.clear()

        internal fun line(l: Line) = "${l.startMs}ms ${l.text.take(40)}"
        internal fun describe(r: Lyrics, pairs: List<PageLine>, found: Int, dropped: List<Int>, kept: Int, out: List<Line>): String = buildString {
            append("retime ").append(r.source.ifEmpty { "?" }).append(": synced ").append(r.lines.size).append(" lines, last ")
            append(r.lines.takeLast(3).joinToString(" | ") { line(it) }).append('\n')
            append("  page ").append(pairs.size).append(" lines, found ").append(found).append(", last ")
            append(pairs.takeLast(3).joinToString(" | ") { it.orig.take(40) }).append('\n')
            append("  page lines left out ").append(dropped.size)
            if (dropped.isNotEmpty()) append(": ").append(dropped.take(12).joinToString(" | ") { "#$it ${pairs[it].orig.take(30)}" })
            append("\n  synced lines kept without page text ").append(kept).append("; result ").append(out.size).append(" lines, last ")
            append(out.takeLast(3).joinToString(" | ") { line(it) })
        }
    }

    fun hasLetters(s: String) = s.count { it.isLetter() } >= 2

    /**
     * A footnote mark in a line ("속[6]", "[주 3]", "[*]", "(주1)"; b84, user 12-12 "주석도 텍스트로 가져오네"), and on any
     * web page a bare one ("판단*이라네", "※", "†", "¹"; b87, user 12-12 風神 "여기도 주석 딸려옴"). A star between two
     * Latin letters ("f*ck") is part of the word and stays.
     */
    private val FOOTNOTE = Regex("\\s*\\[(?:[0-9]{1,3}|주\\s*[0-9]{1,3}|\\*{1,3}|[a-z])\\]|\\s*\\(주\\s*[0-9]{1,3}\\)|[¹²³⁴⁵⁶⁷⁸⁹⁰]+")
    private val STARS = Regex("[*＊※†‡]+")
    private val MARKS = charArrayOf('[', '(', '*', '＊', '※', '†', '‡', '¹', '²', '³', '⁴', '⁵', '⁶', '⁷', '⁸', '⁹', '⁰')
    /** A footnote's own line at a page's foot ("[6] 夢の中: …", "* 판단: …", "※ 의역"). */
    val FOOTNOTE_LINE = Regex("^\\s*(?:\\[(?:[0-9]{1,3}|주\\s*[0-9]{1,3}|\\*{1,3})\\]|\\(주\\s*[0-9]{1,3}\\)|[*＊※†‡]{1,3}\\s)")

    /** [s] without its footnote marks. */
    fun noFootnotes(s: String): String {
        if (s.none { it in MARKS }) return s
        val u = FOOTNOTE.replace(s, "")
        fun latin(i: Int) = i in u.indices && (u[i] in 'A'..'Z' || u[i] in 'a'..'z')
        val t = STARS.replace(u) { m -> if (latin(m.range.first - 1) && latin(m.range.last + 1)) m.value else "" }
        return t.replace(Regex(" {2,}"), " ").trim()
    }

    /**
     * A heading in a lyrics article (작사, 번역, 출처 …), not a lyric; also a part's mark on a line of its own ("[Intro]",
     * "[Verse 1]", "[후렴]"; 3.0.1 N6, back shot's article).
     */
    fun isMetaLine(s: String): Boolean {
        val t = s.trim()
        if (PART.matches(t)) return true
        return listOf("작사", "작곡", "편곡", "가수", "발매", "수록", "번역", "출처", "원문", "해석", "편집", "분류:").any { t.startsWith(it) }
    }

    private val PART = Regex("^\\[[^\\[\\]]{1,24}\\]$")
    private val ROMAJI_WORD = Regex("(?:(?:([kgsztdbphfjmr])(?=\\1)|t(?=ch))?(?:ky|gy|sh|ch|ts|ny|hy|by|py|my|ry|j|f|[kgsztdnhbpmyrwv])?[aeiouāīūēō]|n(?![aeiouy]))+")

    /**
     * A Japanese line's sound in Latin letters ("kakusanaide oshiete"): Latin only, at least two words, nearly every word
     * romaji syllables (English words such as "your back shot" are not). 3.0.1 N6: such a line between an original and its
     * Korean line is its pronunciation, not the next original.
     */
    fun isRomajiLine(s: String): Boolean {
        val words = s.lowercase().split(Regex("[^a-zāīūēō']+")).map { it.replace("'", "") }.filter { it.isNotEmpty() }
        if (words.size < 2 || s.any { it.isLetter() && it !in 'a'..'z' && it !in 'A'..'Z' && it !in "āīūēōĀĪŪĒŌ" }) return false
        val ok = words.count { ROMAJI_WORD.matches(it) }
        return ok * 10 >= words.size * 9
    }

    /** Kana or kanji in [s] (a Japanese or Chinese line). */
    fun hasCjk(s: String) = s.any { it in 'ぁ'..'ヿ' || Romaji.isHan(it) }

    private val CHROME = listOf("조회수", "구독자", "재생목록", "추천 영상", "추천 문서", "광고", "최근 변경", "최근 토론", "문서로", "편집 요청", "분류:", "틀:", "각주",
        "댓글", "알고리즘", "관련 영상", "다음 동영상", "앨범 정보", "수록곡", "트랙리스트", "뮤직비디오", "ⓒ", "©", "▶", "|", "[편집]")

    /** A page's other text (links, menus, view counts …). */
    fun isJunkLine(s: String): Boolean {
        val t = s.trim(); val l = t.lowercase()
        if (t.length < 2) return true
        if (listOf("http", "www.", ".com", "youtube", "유튜브").any { it in l }) return true
        if (CHROME.any { it in t }) return true
        val digits = t.count { it.isDigit() }
        return digits >= 5 || (t.length > 3 && digits * 2 > t.length)
    }

    /**
     * Lines in a row as pairs: a non-Korean line and the one or two Korean lines after it (two: how it sounds, then what
     * it means).
     */
    fun fromSequential(lines: List<String>): List<PageLine> {
        val out = ArrayList<PageLine>()
        var i = 0
        while (i < lines.size) {
            val a = lines[i]
            if (a.length < 2 || a.length > 180 || LyricsText.hasHangul(a) || !hasLetters(a) || isMetaLine(a) || isJunkLine(a)) { i++; continue }
            var j = i + 1
            var ko: String? = null; var pron: String? = null
            // (3.0.1 N6) a Japanese line's romaji under it, then its Korean line: the romaji is how it sounds
            var romaji: String? = null
            if (hasCjk(a) && j + 1 < lines.size && isRomajiLine(lines[j]) && LyricsText.hasHangul(lines[j + 1])) { romaji = lines[j].trim(); j++ }
            while (j < lines.size && j <= i + 2) {
                val c = lines[j]
                if (c.length < 2 || c.length > 180 || !LyricsText.hasHangul(c) || isMetaLine(c) || isJunkLine(c)) break
                if (ko != null) pron = ko
                ko = c; j++
            }
            if (ko != null) { out += PageLine(a, ko, pron ?: romaji); i = j } else i++
        }
        return out
    }

    /**
     * The page's own lines, translations and pronunciations on the synced lyrics' times, whatever the line breaks (user
     * 12-01): both texts end to end without spaces and punctuation, each page line found in order, its time where it
     * starts (inside a synced line, by the characters before it). Lines not found go between their neighbours, as
     * [keepMissing] says. Synced lines the page has no text for stay. Null when too little of the page is found (another
     * version or page).
     */
    fun retime(r: Lyrics, pairs: List<PageLine>, wantKo: Boolean, keepMissing: Keep = Keep.ALL): Lyrics? {
        if (!r.synced || r.lines.isEmpty() || pairs.size < 3) return null
        val ns = r.lines.size
        val sb = StringBuilder()
        val start = IntArray(ns + 1)
        for (k in 0 until ns) { start[k] = sb.length; sb.append(norm(r.lines[k].text)) }
        start[ns] = sb.length
        val s = sb.toString()
        if (s.isEmpty()) return null
        val covered = BooleanArray(s.length)
        val np = pairs.size
        val norms = pairs.map { norm(it.orig) }
        val len = IntArray(np) { norms[it].length }
        val totalChars = len.sum()
        // (0.0.9 feedback, 花占い / CHAINSAW BLOOD: "싱크랑 줄바꿈이 다른건데") where each page line is in the synced text:
        // by one alignment of both texts end to end, so a line written a little differently or split elsewhere is still
        // found, and a line found too far ahead (a later chorus) no longer leaves the lines before it unfound
        val (at, endAt) = align(s, norms) ?: greedy(s, norms)
        var foundChars = 0; var foundLines = 0
        for (j in 0 until np) {
            trace?.invoke("page $j len=${len[j]} at=${at[j]} end=${endAt[j]}")
            if (at[j] < 0) continue
            for (c in at[j] until endAt[j]) covered[c] = true
            foundChars += len[j]; foundLines++
        }
        trace?.invoke("retime: synced chars=${s.length} lines=$ns, page lines=$np found=$foundLines chars $foundChars/$totalChars")
        // (a page with more than the synced lyrics, a full version over a short one: most of the synced text found is
        // enough, and the page's lines not found are left out, never sung)
        val syncedCovered = covered.count { it }
        val pageEnough = foundChars * 2 >= totalChars
        if (foundLines < 3 || !pageEnough && syncedCovered * 10 < s.length * 6) {
            // (b106: a page that did not fit is told too, how far it got)
            runCatching { Log.add("retime ${r.source.ifEmpty { "?" }}: synced ${r.lines.size} lines, page ${pairs.size} lines, found $foundLines" +
                " (page chars $foundChars/$totalChars, synced chars covered $syncedCovered/${s.length}) → not laid on") }
            return null
        }
        val keepAll = keepMissing == Keep.ALL && pageEnough
        // (0.0.15 frame report 4, 裸の勇者 on yure.me: 「力が伴う」 is not in the synced text and was dropped. A line not
        // found between found ones, at most [BETWEEN_RUN] in a row, is the song's own; the head and the foot not found
        // are the page's other text, left out)
        val between = BooleanArray(np)
        if (keepMissing == Keep.BETWEEN || keepMissing == Keep.BETWEEN_LYRIC) {
            var j0 = 0
            while (j0 < np) {
                if (at[j0] >= 0) { j0++; continue }
                var e = j0
                while (e < np && at[e] < 0) e++
                if (j0 > 0 && e < np && e - j0 <= BETWEEN_RUN) for (x in j0 until e)
                    between[x] = keepMissing == Keep.BETWEEN || (LyricsText.scripts(pairs[x].orig) and 2) != 0
                j0 = e
            }
        }
        val t = LongArray(np) { -1 }
        for (j in 0 until np) {
            if (at[j] < 0) continue
            var k = 0
            while (k + 1 < ns && start[k + 1] <= at[j]) k++
            // (2.0.0 b68 M2: inside the line's own span, not up to the next line's start: a line sung 4 s with 2 s of rest
            // after it lit its second half a beat late. The span: its end when the lyrics give one, else [SPAN_SHARE] of
            // the way to the next line, the shorter)
            val line = r.lines[k]
            val t0 = line.startMs
            val next = if (k + 1 < ns) r.lines[k + 1].startMs else t0 + 4000
            var t1 = t0 + Math.round((next - t0) * SPAN_SHARE)
            if (line.explicitEnd && line.endMs > t0) t1 = minOf(t1, line.endMs)
            val l = maxOf(1, start[k + 1] - start[k])
            t[j] = t0 + Math.round((at[j] - start[k]).toDouble() / l * maxOf(0L, t1 - t0))
        }
        var j = 0
        while (j < np) {
            if (t[j] >= 0) { j++; continue }
            val a = j - 1
            var b = j + 1
            while (b < np && t[b] < 0) b++
            val ta = if (a >= 0) t[a] else r.lines[0].startMs
            val tb = if (b < np) t[b] else ta + 4000L * (b - j)
            for (x in j until b) t[x] = ta + (tb - ta) * (x - a) / (b - a)
            j = b
        }
        val out = ArrayList<Line>()
        val dropped = ArrayList<Int>()
        for (q in 0 until np) {
            if (at[q] < 0 && !keepAll && !between[q]) { dropped += q; continue }
            val pr = pairs[q]
            // a page line that is exactly one synced line keeps its word timing and end
            val same = if (at[q] >= 0) (0 until ns).firstOrNull { start[it] == at[q] && start[it + 1] - start[it] == len[q] }?.let { r.lines[it] } else null
            out += if (same != null) Line(same.startMs, if (same.explicitEnd) same.endMs else 0, pr.orig, same.words, if (wantKo) pr.ko else null, pr.pron ?: same.pron)
            else Line(t[q], 0, pr.orig, null, if (wantKo) pr.ko else null, pr.pron)
        }
        // synced lines with no page text over them stay (with a translation from the page's lines when they match)
        val rest = (0 until ns).filter { k ->
            val l = start[k + 1] - start[k]
            val c = (start[k] until start[k + 1]).count { covered[it] }
            l >= 2 && c * 10 < l * 3
        }.map { r.lines[it] }
        if (rest.isNotEmpty()) out += if (wantKo) apply(r.copy(lines = rest), pairs).first.lines else rest
        out.sortBy { it.startMs }
        for (i in 1 until out.size) if (out[i].startMs <= out[i - 1].startMs) out[i] = out[i].copy(startMs = out[i - 1].startMs + 1)
        runCatching { Log.add(Log.describe(r, pairs, foundLines, dropped, rest.size, out)) }
        return r.copy(lines = out)
    }

    /**
     * A page's lines on synced lyrics, the one way every source does it (2.0.0 b68 M1, user 12-08 01:00 "앱뮤 … 싱크
     * 한박자씩 느린거 같은데"): word-synced lyrics (Apple's TTML, another source's word timing) keep their own lines,
     * words and times, and only the page's translations and pronunciations are laid on them ([overlay]); line-synced
     * lyrics take the page's lines ([retime]). Null as they return null.
     */
    fun lay(r: Lyrics, pairs: List<PageLine>, wantKo: Boolean, keepMissing: Keep = Keep.ALL): Lyrics? = ordered(pairs).let { p ->
        (if (r.wordSynced) overlay(r, p, wantKo) else retime(r, p, wantKo, keepMissing))?.let(::repeats)
    }

    /**
     * A sung line the page gave nothing for takes what the same line has elsewhere in the song (b84, user 12-12 "괴꽃 막줄은
     * 아직도 번역 안붙음": the last "すぎてく日々には鈍感な君へ" bare while the same words earlier had theirs). Only lines
     * with the very same text ([norm], at least 4 letters).
     */
    fun repeats(r: Lyrics): Lyrics {
        val known = HashMap<String, Line>()
        for (l in r.lines) if (!l.trans.isNullOrEmpty()) norm(l.text).takeIf { it.length >= 4 }?.let { known.putIfAbsent(it, l) }
        if (known.isEmpty()) return r
        var changed = false
        val lines = r.lines.map { l ->
            if (!l.trans.isNullOrEmpty() || l.credit) return@map l
            val k = known[norm(l.text)] ?: return@map l
            changed = true
            l.copy(trans = k.trans, pron = l.pron ?: k.pron)
        }
        return if (changed) r.copy(lines = lines) else r
    }

    /**
     * A page's two Korean lines the right way round (2.5.0 round TR2, user 12-09, You & 合図: the site writes what it
     * means first and how it sounds second, so Siren showed the sound as the translation and the other way round). The
     * pages are read "first how it sounds, then what it means" ([fromSequential], Namuwiki's rows); here each line whose
     * original has kana is read in Hangul ([Romaji.kanaToHangul], kanji left out) and set beside both: when most lines
     * that tell say the second is the sound, the two change places on the whole page. Pages with one Korean line, or
     * where the lines don't tell, stay as they are.
     */
    fun ordered(pairs0: List<PageLine>): List<PageLine> {
        val pairs = pairs0.map { p ->
            if (noFootnotes(p.orig) == p.orig && p.ko?.let { noFootnotes(it) == it } != false && p.pron?.let { noFootnotes(it) == it } != false) p
            else PageLine(noFootnotes(p.orig), p.ko?.let(::noFootnotes), p.pron?.let(::noFootnotes))
        }
        var keep = 0; var swap = 0
        for (p in pairs) {
            val a = p.pron ?: continue
            val b = p.ko ?: continue
            val sound = Romaji.kanaToHangul(p.orig.filterNot { Romaji.isHan(it) }) ?: continue
            val sa = soundsLike(sound, a); val sb = soundsLike(sound, b)
            if (sa - sb >= ORDER_MARGIN) keep++ else if (sb - sa >= ORDER_MARGIN) swap++
        }
        if (swap < 2 || swap <= keep) return pairs
        return pairs.map { if (it.pron != null && it.ko != null) it.copy(ko = it.pron, pron = it.ko) else it }
    }

    /** How far apart the two lines' likeness to the sound must be for a line to tell ([ordered]). */
    private const val ORDER_MARGIN = 0.2f

    /**
     * How [orig]'s kana sound in Hangul ([Romaji.kanaToHangul], kanji left out), or null when fewer than 2 syllables
     * tell (a line in kanji, a line in Latin letters).
     */
    internal fun kanaSound(orig: String): String? =
        Romaji.kanaToHangul(orig.filterNot { Romaji.isHan(it) })?.takeIf { s -> s.count { it in '가'..'힣' } >= 2 }

    /** The share of [sound]'s Hangul syllables found in [line] (each used once). */
    internal fun soundsLike(sound: String, line: String): Float {
        val want = sound.filter { it in '가'..'힣' }
        if (want.isEmpty()) return 0f
        val have = HashMap<Char, Int>()
        for (c in line) if (c in '가'..'힣') have[c] = (have[c] ?: 0) + 1
        var hit = 0
        for (c in want) { val n = have[c] ?: 0; if (n > 0) { hit++; have[c] = n - 1 } }
        return hit.toFloat() / want.length
    }

    /**
     * The page's translations and pronunciations on the synced lines, whatever the line breaks, the lines left as they
     * are (M1): each page line found in the synced text ([align], as [retime]) goes on the synced line it starts in;
     * several page lines in one synced line are joined. A page line over several synced lines (2.5.0 round TR1, 怪獣の花唄:
     * "思い出すのは" + "君の歌" one line on the page, "君の歌" shown with no translation) makes them one shown line when
     * it can ([MERGE_MAX] lines at most, [MERGE_GAP_MS] apart at most, [MERGE_CHARS] in all, no other page line starting
     * in them); otherwise each of them shows its translation. Synced lines no page line reaches keep their own. Null when
     * too little of the page is found (as [retime]).
     */
    fun overlay(r: Lyrics, pairs: List<PageLine>, wantKo: Boolean): Lyrics? {
        if (!r.synced || r.lines.isEmpty() || pairs.size < 3) return null
        val ns = r.lines.size
        val sb = StringBuilder()
        val start = IntArray(ns + 1)
        for (k in 0 until ns) { start[k] = sb.length; sb.append(norm(r.lines[k].text)) }
        start[ns] = sb.length
        val s = sb.toString()
        if (s.isEmpty()) return null
        val norms = pairs.map { norm(it.orig) }
        val (at, endAt) = align(s, norms) ?: greedy(s, norms)
        val covered = BooleanArray(s.length)
        var foundChars = 0; var foundLines = 0
        for (j in pairs.indices) {
            if (at[j] < 0) continue
            for (c in at[j] until endAt[j]) covered[c] = true
            foundChars += norms[j].length; foundLines++
        }
        val pageEnough = foundChars * 2 >= norms.sumOf { it.length }
        if (foundLines < 3 || !pageEnough && covered.count { it } * 10 < s.length * 6) return null
        val ko = arrayOfNulls<MutableList<String>>(ns)
        val pron = arrayOfNulls<MutableList<String?>>(ns)
        fun lineOf(c: Int): Int { var k = 0; while (k + 1 < ns && start[k + 1] <= c) k++; return k }
        val first = IntArray(pairs.size) { -1 }
        val last = IntArray(pairs.size) { -1 }
        val starts = BooleanArray(ns)
        // (b84, replica: "彼の目に宿る I はtrue" showed again on "true “That's the replica.”") a later synced line counts as
        // the page line's only when what is left of the page line's letters after the lines before fills half of it (the
        // alignment's end may reach far into a line for a few letters)
        fun reach(j: Int, k: Int, z: Int): Int {
            var rem = norms[j].length - (start[k + 1] - at[j])
            var e = k
            for (x in k + 1..z) {
                val len = start[x + 1] - start[x]
                if (len == 0) { e = x; continue }
                if (minOf(rem, len) * 2 < len) break
                e = x; rem -= len
            }
            return e
        }
        for (j in pairs.indices) {
            if (at[j] < 0) continue
            val k = lineOf(at[j])
            val z = maxOf(k, lineOf(maxOf(at[j], endAt[j] - 1)))
            first[j] = k; last[j] = if (z > k) reach(j, k, z) else z
            starts[k] = true
            pairs[j].ko?.takeIf { it.isNotEmpty() }?.let { (ko[k] ?: ArrayList<String>().also { l -> ko[k] = l }) += it }
            (pron[k] ?: ArrayList<String?>().also { l -> pron[k] = l }) += pairs[j].pron
        }
        // (TR1) the synced lines a page line runs over after its first: one shown line with the first, or its translation
        val mergeTo = IntArray(ns) { -1 }
        val borrowed = arrayOfNulls<PageLine>(ns)
        for (j in pairs.indices) {
            val k0 = first[j]; val k1 = last[j]
            if (k0 < 0 || k1 <= k0) continue
            val ok = k1 - k0 + 1 <= MERGE_MAX && start[k1 + 1] - start[k0] <= MERGE_CHARS &&
                (k0 + 1..k1).none { starts[it] || mergeTo[it] >= 0 } && mergeTo[k0] < 0 &&
                (k0 until k1).all { r.lines[it + 1].startMs - endOf(r.lines[it]) <= MERGE_GAP_MS }
            if (ok) for (k in k0 + 1..k1) mergeTo[k] = k0
            else for (k in k0 + 1..k1) if (!starts[k] && borrowed[k] == null) borrowed[k] = pairs[j]
        }
        // (b87, user 12-12 風神: "ジリジリ", "トクトク" bare between translated neighbours) page lines not found between two
        // found ones (written otherwise: "ドクドク", another kanji) go, in order, on the synced lines between them that
        // nothing reached, when there are as many of each ([BETWEEN_RUN] at most)
        var j0 = 0
        while (j0 < pairs.size) {
            if (at[j0] >= 0) { j0++; continue }
            var e = j0
            while (e < pairs.size && at[e] < 0) e++
            if (j0 > 0 && e < pairs.size) {
                val miss = (j0 until e).filter { !pairs[it].ko.isNullOrEmpty() || !pairs[it].pron.isNullOrEmpty() }
                val free = (last[j0 - 1] + 1 until first[e]).filter { k ->
                    !starts[k] && mergeTo[k] < 0 && borrowed[k] == null && !r.lines[k].credit && hasLetters(r.lines[k].text)
                }
                if (miss.size == free.size && miss.size in 1..BETWEEN_RUN) for (x in miss.indices) borrowed[free[x]] = pairs[miss[x]]
            }
            j0 = e
        }
        val lines = ArrayList<Line>(ns)
        for (k in 0 until ns) {
            if (mergeTo[k] >= 0) continue
            var l = r.lines[k]
            val tail = (k + 1 until ns).takeWhile { mergeTo[it] == k }
            if (tail.isNotEmpty()) l = joined(listOf(l) + tail.map { r.lines[it] })
            val tr = ko[k]?.joinToString(" ") ?: borrowed[k]?.ko?.takeIf { it.isNotEmpty() }
            val pr = (pron[k]?.takeIf { p -> p.all { !it.isNullOrEmpty() } }?.joinToString(" ")) ?: borrowed[k]?.pron?.takeIf { it.isNotEmpty() }
            lines += if (tr == null && pr == null) l
                else l.copy(trans = if (wantKo && tr != null) tr else l.trans, pron = pr ?: l.pron)
        }
        return r.copy(lines = lines)
    }

    /** At most this many synced lines become one shown line under one page line (TR1, my numbers). */
    const val MERGE_MAX = 3
    /** ... sung at most this far apart, ms ... */
    const val MERGE_GAP_MS = 1_500L
    /** ... and at most this many letters in all (without spaces and marks). */
    const val MERGE_CHARS = 40

    /** Where a synced line's singing ends: its own end, its last word's, or its start. */
    private fun endOf(l: Line): Long = if (l.explicitEnd) l.endMs else l.words?.lastOrNull()?.endMs ?: l.startMs

    /** Synced lines as one (TR1): the first's start, the texts and words in a row with a space between, the last's end. */
    private fun joined(ls: List<Line>): Line {
        val a = ls.first(); val z = ls.last()
        val words = if (ls.all { !it.words.isNullOrEmpty() }) ls.flatMapIndexed { i, l ->
            val w = l.words!!
            if (i == ls.size - 1) w else w.dropLast(1) + w.last().let { it.copy(text = it.text.trimEnd() + " ") }
        } else null
        val end = if (z.explicitEnd) z.endMs else 0L
        return a.copy(endMs = end, text = ls.joinToString(" ") { it.text.trim() }, words = words,
            trans = ls.mapNotNull { it.trans?.takeIf { t -> t.isNotBlank() } }.joinToString(" ").ifEmpty { null },
            pron = ls.mapNotNull { it.pron?.takeIf { t -> t.isNotBlank() } }.joinToString(" ").ifEmpty { null },
            explicitEnd = z.explicitEnd)
    }

    /** What [retime] does with a page's lines not found in the synced text. */
    enum class Keep {
        /** None of them (a page whose lines are each a synced line's, as Bugs' own). */
        NONE,
        /** All of them, between their neighbours (a page of the song's lyrics alone). */
        ALL,
        /** Only those between found lines (a pairs page such as yure.me: its head and foot are other text). */
        BETWEEN,
        /** As [BETWEEN], and only lines in kana or kanji (a blog: other text can sit between the lyrics too). */
        BETWEEN_LYRIC,
    }

    /** The share of the way to the next line a line without an end of its own is taken to be sung (M2, my default). */
    const val SPAN_SHARE = 0.85

    /** At most this many lines not found in a row are kept between found ones. */
    const val BETWEEN_RUN = 2

    /** Above this many cells (synced characters × page characters) the old search ([greedy]) is used. */
    private const val ALIGN_CELLS = 4_000_000

    /**
     * Each page line's place in the synced text [s] (start, end; -1 when not there): the longest common subsequence of
     * both texts, then a line is there when most of its characters are matched close together (60 %, its matched part
     * at most twice as long as the line). Null when the texts are too long for it.
     */
    internal fun align(s: String, norms: List<String>): Pair<IntArray, IntArray>? {
        val np = norms.size
        val p = norms.joinToString("")
        val n = s.length; val m = p.length
        if (n == 0 || m == 0 || n.toLong() * m > ALIGN_CELLS) return null
        // lengths row by row, the way back as one byte a cell (0 diagonal, 1 up, 2 left)
        val way = ByteArray((n + 1) * (m + 1))
        var prev = IntArray(m + 1); var cur = IntArray(m + 1)
        for (i in 1..n) {
            val ch = s[i - 1]
            cur[0] = 0
            for (j in 1..m) {
                val c = i * (m + 1) + j
                if (ch == p[j - 1]) { cur[j] = prev[j - 1] + 1; way[c] = 0 }
                else if (prev[j] >= cur[j - 1]) { cur[j] = prev[j]; way[c] = 1 }
                else { cur[j] = cur[j - 1]; way[c] = 2 }
            }
            val t = prev; prev = cur; cur = t
        }
        val to = IntArray(m) { -1 }
        var i = n; var j = m
        while (i > 0 && j > 0) {
            when (way[i * (m + 1) + j].toInt()) {
                0 -> { to[j - 1] = i - 1; i--; j-- }
                1 -> i--
                else -> j--
            }
        }
        val at = IntArray(np) { -1 }; val end = IntArray(np) { -1 }
        var o = 0; var last = 0
        for (k in 0 until np) {
            val l = norms[k].length
            if (l >= 2) {
                var first = -1; var lastHit = -1; var hits = 0; var firstK = 0; var lastK = 0
                for (x in 0 until l) { val y = to[o + x]; if (y >= 0) { if (first < 0) { first = y; firstK = x }; lastHit = y; lastK = x; hits++ } }
                if (hits * 10 >= l * 6 && lastHit - first + 1 <= l * 2) {
                    // the line's unmatched ends (a word written otherwise) taken as the synced characters beside it
                    at[k] = maxOf(last, first - firstK)
                    end[k] = minOf(n, maxOf(at[k] + 1, lastHit + 1 + (l - 1 - lastK)))
                    last = end[k]
                }
            }
            o += l
        }
        return at to end
    }

    /** The old search (old namuRetime): each page line by its text from where the one before ended. */
    private fun greedy(s: String, norms: List<String>): Pair<IntArray, IntArray> {
        val np = norms.size
        val at = IntArray(np) { -1 }; val endAt = IntArray(np) { -1 }
        var cursor = 0
        for (j in 0 until np) {
            val n = norms[j]
            if (n.length < 2) continue
            val window = minOf(s.length, cursor + n.length * 3 + 60)
            var p = s.indexOf(n, cursor)
            // far ahead (the synced lyrics repeat a part the page leaves out) only for a line long enough to be sure
            if (p > window && n.length < 6) p = -1
            if (p < 0) {
                // a small difference in writing: the start of the line, then its end
                val k = minOf(6, n.length)
                val q = s.indexOf(n.substring(0, k), cursor)
                p = if (q in 0..window) q else {
                    val e = s.indexOf(n.substring(n.length - k), cursor)
                    if (e >= 0 && e <= window + n.length) maxOf(cursor, e - (n.length - k)) else -1
                }
            }
            if (p < 0) continue
            at[j] = p
            endAt[j] = minOf(s.length, p + n.length)
            cursor = endAt[j]
        }
        return at to endAt
    }

    /** The page's translations put on the synced lines they match (a line may be two or three page lines in a row). */
    fun apply(r: Lyrics, pairs0: List<PageLine>): Pair<Lyrics, Int> {
        if (pairs0.isEmpty()) return r to 0
        val pairs = ordered(pairs0)
        val normPairs = pairs.map { norm(it.orig) }
        var matched = 0
        var cursor = 0
        val lines = r.lines.map { l ->
            if (l.text.isEmpty() || LyricsText.hasHangul(l.text)) return@map l
            val nl = norm(l.text)
            if (nl.length < 2) return@map l
            var bestIdx = -1; var bestSpan = 1; var bestScore = 0f
            for (i in pairs.indices) {
                val np = normPairs[i]
                if (np.length < 2) continue
                val joined = StringBuilder(np)
                var span = 1
                while (span <= 3 && i + span <= pairs.size) {
                    if (span > 1) joined.append(normPairs[i + span - 1])
                    if (span > 1 && joined.length > nl.length + 2) break
                    var sc = similarity(nl, if (span == 1) np else joined.toString())
                    // sequential lines a little first, so repeated choruses line up
                    if (i in cursor..cursor + 6) sc += 0.08f
                    if (sc > bestScore) { bestScore = sc; bestIdx = i; bestSpan = span }
                    span++
                }
            }
            if (bestIdx < 0 || bestScore < 0.65f) return@map l
            val part = pairs.subList(bestIdx, bestIdx + bestSpan)
            val tr = part.mapNotNull { it.ko?.takeIf { s -> s.isNotEmpty() } }.joinToString(" ")
            val allPron = part.all { !it.pron.isNullOrEmpty() }
            cursor = bestIdx + bestSpan
            matched++
            // the page's own pronunciation over the app's (user 12-01)
            l.copy(trans = tr.ifEmpty { l.trans }, pron = if (allPron) part.joinToString(" ") { it.pron!! } else l.pron)
        }
        return repeats(r.copy(lines = lines)) to matched
    }

    fun similarity(a: String, b: String): Float {
        if (a == b) return 1f
        val min = minOf(a.length, b.length); val max = maxOf(a.length, b.length)
        if (min >= 4 && (b in a || a in b)) return min.toFloat() / max
        if (a.length < 2 || b.length < 2) return 0f
        val bg = HashMap<String, Int>()
        for (i in 0 until a.length - 1) bg.merge(a.substring(i, i + 2), 1, Int::plus)
        var common = 0
        for (i in 0 until b.length - 1) {
            val k = b.substring(i, i + 2)
            val c = bg[k] ?: 0
            if (c > 0) { common++; bg[k] = c - 1 }
        }
        return 2f * common / ((a.length - 1) + (b.length - 1))
    }

    /** Lyrics from a page alone (no synced lyrics anywhere): its lines unsynced, with their Korean lines. */
    fun plain(pairs: List<PageLine>, source: String): Lyrics =
        Lyrics(pairs.map { Line(-1, 0, it.orig, null, it.ko, it.pron) }, synced = false, source = source)
}

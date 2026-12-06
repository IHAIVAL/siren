package com.oneuibook.siren.next.lyrics

/**
 * A page's lyrics as (original, Korean) lines, ported from the old app: [ko] the translation, [pron] how it sounds in
 * Hangul when the page gives both (the first of two Korean lines, user 12-01).
 */
data class PageLine(val orig: String, val ko: String?, val pron: String? = null)

/** Putting a page's lines on synced lyrics: by their text, whatever the line breaks (old namuRetime / applyNamuwikiPairs). */
object Pairs {
    private fun norm(s: String) = LyricsText.norm(s)

    /** Diagnostics only (a networked probe on CI): each step of [retime] described, or null (always null in the app). */
    @Volatile var trace: ((String) -> Unit)? = null

    fun hasLetters(s: String) = s.count { it.isLetter() } >= 2

    /** A heading in a lyrics article (작사, 번역, 출처 …), not a lyric. */
    fun isMetaLine(s: String): Boolean {
        val t = s.trim()
        return listOf("작사", "작곡", "편곡", "가수", "발매", "수록", "번역", "출처", "원문", "해석", "편집", "분류:").any { t.startsWith(it) }
    }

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
            while (j < lines.size && j <= i + 2) {
                val c = lines[j]
                if (c.length < 2 || c.length > 180 || !LyricsText.hasHangul(c) || isMetaLine(c) || isJunkLine(c)) break
                if (ko != null) pron = ko
                ko = c; j++
            }
            if (ko != null) { out += PageLine(a, ko, pron); i = j } else i++
        }
        return out
    }

    /**
     * The page's own lines, translations and pronunciations on the synced lyrics' times, whatever the line breaks (user
     * 12-01): both texts end to end without spaces and punctuation, each page line found in order, its time where it
     * starts (inside a synced line, by the characters before it). Lines not found go between their neighbours
     * ([keepMissing] false: left out, a blog's other text). Synced lines the page has no text for stay. Null when too
     * little of the page is found (another version or page).
     */
    fun retime(r: Lyrics, pairs: List<PageLine>, wantKo: Boolean, keepMissing: Boolean = true): Lyrics? {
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
        val at = IntArray(np) { -1 }; val len = IntArray(np)
        var cursor = 0; var foundChars = 0; var totalChars = 0; var foundLines = 0
        for (j in 0 until np) {
            val n = norm(pairs[j].orig)
            len[j] = n.length; totalChars += n.length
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
            trace?.invoke("page $j len=${n.length} cursor=$cursor window=$window at=$p")
            if (p < 0) continue
            at[j] = p
            val end = minOf(s.length, p + n.length)
            for (c in p until end) covered[c] = true
            cursor = end; foundChars += n.length; foundLines++
        }
        trace?.invoke("retime: synced chars=${s.length} lines=$ns, page lines=$np found=$foundLines chars $foundChars/$totalChars")
        if (foundLines < 3 || foundChars * 2 < totalChars) return null
        val t = LongArray(np) { -1 }
        for (j in 0 until np) {
            if (at[j] < 0) continue
            var k = 0
            while (k + 1 < ns && start[k + 1] <= at[j]) k++
            val t0 = r.lines[k].startMs
            val t1 = if (k + 1 < ns) r.lines[k + 1].startMs else t0 + 4000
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
        for (q in 0 until np) {
            if (!keepMissing && at[q] < 0) continue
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
        return r.copy(lines = out)
    }

    /** The page's translations put on the synced lines they match (a line may be two or three page lines in a row). */
    fun apply(r: Lyrics, pairs: List<PageLine>): Pair<Lyrics, Int> {
        if (pairs.isEmpty()) return r to 0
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
        return r.copy(lines = lines) to matched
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

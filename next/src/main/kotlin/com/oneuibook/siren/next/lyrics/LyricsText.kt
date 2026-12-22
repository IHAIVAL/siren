package com.oneuibook.siren.next.lyrics

import java.util.Locale

/**
 * Lyrics text: LRC / enhanced LRC / NetEase YRC parsing, line ends, credit lines, and telling whether a search hit is
 * this song (the old app's rules, each with the user's reason in the old code; kept as they were).
 */
object LyricsText {
    private val TAG = Regex("\\[(\\d+):(\\d+)(?:[.:](\\d+))?]")
    private val GAP = Regex("[ \\t]{2,}")
    /** A singer's mark before a word-timed line ("v1: <00:01.00>…"): not sung. */
    private val SINGER = Regex("\\s*(v\\d+|bg|[FMD])\\s*:\\s*")
    private val OFFSET_TAG = Regex("\\[offset:([+-]?\\d+)]", RegexOption.IGNORE_CASE)
    private val ELRC_WORD = Regex("<(\\d+):(\\d+)(?:[.:](\\d+))?>([^<]*)")
    private val YRC_LINE = Regex("^\\[(\\d+),(\\d+)](.*)$")
    private val YRC_WORD = Regex("\\((\\d+),(\\d+),\\d+\\)([^(]*)")

    /** Credit lines some providers time like lyrics ("作词 : なとり", "Composer: …"): never the sung line (user 12-02). */
    private val CREDIT = Regex("(?i)^\\s*(作词|作詞|作曲|编曲|編曲|词|詞|曲|制作人|製作人|监制|監製|混音|母带|和声|和聲|录音|錄音|" +
        "吉他|贝斯|貝斯|鼓|弦乐|弦樂|出品|发行|發行|OP|SP|lyrics?|lyricist|composer|composed by|written by|words by|music by|" +
        "arranger|arranged by|producer|produced by|mixed by|mastered by|mixing|mastering)\\s*[:：]")

    fun isCreditLine(text: String): Boolean = CREDIT.containsMatchIn(text) || text.contains("著作权") || text.contains("著作權")

    /** What a credit line's label says, in Korean (b42, user "가사 시작할때 곡? 작곡? 이런거 한글로 나오게"). */
    private val CREDIT_KO: Map<String, String> = buildMap {
        fun say(ko: String, vararg labels: String) { for (l in labels) this[l] = ko }
        say("작사", "作词", "作詞", "词", "詞", "lyrics", "lyric", "lyricist", "written by", "words by")
        say("작곡", "作曲", "曲", "composer", "composed by", "music by")
        say("편곡", "编曲", "編曲", "arranger", "arranged by")
        say("프로듀서", "制作人", "製作人", "producer", "produced by")
        say("총괄 프로듀서", "监制", "監製")
        say("믹싱", "混音", "mixed by", "mixing")
        say("마스터링", "母带", "mastered by", "mastering")
        say("코러스", "和声", "和聲")
        say("녹음", "录音", "錄音")
        say("기타", "吉他")
        say("베이스", "贝斯", "貝斯")
        say("드럼", "鼓")
        say("현악", "弦乐", "弦樂")
        say("제작", "出品")
        say("발매", "发行", "發行")
    }

    /**
     * A credit line with its label in Korean, the names as they are: "作词 : Vaundy" → "작사: Vaundy". A line whose label
     * is not known (OP, SP, the copyright notice) stays as it is.
     */
    fun creditInKorean(text: String): String {
        val m = CREDIT.find(text) ?: return text
        val ko = CREDIT_KO[m.groupValues[1].lowercase(Locale.ROOT)] ?: return text
        return ko + ": " + text.substring(m.range.last + 1).trim()
    }

    /**
     * Standard LRC ([offset:±ms] honoured), enhanced LRC word timing, else the plain text unsynced. The times a line
     * begins with are when it is sung (several: a repeated line). A time further in is a mark inside the line: the line
     * keeps all its words (3.8.1: "[00:10.00]one [00:12.00]two" lost "one" and showed "two" twice). Such a mark gives no
     * word timing: one stray mark must not make a line-synced file rank as a word-synced one.
     */
    fun parse(synced: String?, plain: String?): Lyrics? {
        val lines = ArrayList<Line>()
        if (!synced.isNullOrEmpty() && synced != "null") {
            val offset = OFFSET_TAG.find(synced)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
            for (raw in synced.split("\n")) {
                val tags = TAG.findAll(raw).toList()
                if (tags.isEmpty()) continue
                var from = tags.first().range.first
                val starts = tags.takeWhile { t -> raw.substring(from, t.range.first).isBlank().also { if (it) from = t.range.last + 1 } }
                val body = (if (starts.size == tags.size) raw.substring(from) else raw.substring(from).replace(TAG, "").replace(GAP, " ")).trim()
                val words = enhancedWords(body, offset, starts.map { tagMs(it.groupValues[1], it.groupValues[2], it.groupValues[3]) })
                val text = words?.joinToString("") { it.text }?.trim() ?: body
                for (m in starts) lines += Line(maxOf(0L, tagMs(m.groupValues[1], m.groupValues[2], m.groupValues[3]) - offset), 0, text, words)
            }
            lines.sortBy { it.startMs }
        }
        if (lines.isNotEmpty()) return Lyrics(lines, synced = true)
        if (!plain.isNullOrEmpty() && plain != "null") {
            val p = plain.split("\n").map { it.trim() }.filter { it.isNotEmpty() }.map { Line(-1, 0, it) }
            if (p.isNotEmpty()) return Lyrics(p, synced = false)
        }
        return null
    }

    private fun tagMs(min: String, sec: String, frac: String): Long {
        var ms = min.toLong() * 60000L + sec.toLong() * 1000L
        if (frac.isNotEmpty()) ms += when (frac.length) { 1 -> frac.toLong() * 100; 2 -> frac.toLong() * 10; else -> frac.substring(0, 3).toLong() }
        return ms
    }

    /** [lineTimes]: the line's own, from the file. What stands before the first word time is sung from the line's time on (3.8.1: it was lost). */
    private fun enhancedWords(body: String, offset: Long, lineTimes: List<Long>): List<Word>? {
        if ('<' !in body) return null
        val ms = ELRC_WORD.findAll(body).toList()
        if (ms.isEmpty()) return null
        val times = ms.map { tagMs(it.groupValues[1], it.groupValues[2], it.groupValues[3]) }.toMutableList()
        val texts = ms.map { it.groupValues[4] }.toMutableList()
        val lead = body.substring(0, ms.first().range.first)
        if (lead.isNotBlank() && !SINGER.matches(lead)) { times.add(0, lineTimes.filter { it <= times[0] }.maxOrNull() ?: times[0]); texts.add(0, lead) }
        val starts = times.map { maxOf(0L, it - offset) }
        return starts.indices.map { i ->
            val d = if (i + 1 < starts.size) maxOf(80L, starts[i + 1] - starts[i]) else 500L
            Word(starts[i], d, texts[i])
        }
    }

    /** NetEase's word-synced YRC: `[start,dur](ws,wd,0)word…`. */
    fun parseYrc(yrc: String?): Lyrics? {
        if (yrc.isNullOrEmpty()) return null
        val lines = ArrayList<Line>()
        for (raw in yrc.split("\n")) {
            val t = raw.trim()
            if (t.isEmpty() || t.startsWith("{")) continue
            val lm = YRC_LINE.matchEntire(t) ?: continue
            val start = lm.groupValues[1].toLong()
            val dur = lm.groupValues[2].toLong()
            val words = YRC_WORD.findAll(lm.groupValues[3]).mapNotNull { w ->
                w.groupValues[3].takeIf { it.isNotEmpty() }?.let { Word(w.groupValues[1].toLong(), maxOf(1L, w.groupValues[2].toLong()), it) }
            }.toList()
            val text = words.joinToString("") { it.text }.trim()
            if (text.isNotEmpty()) lines += Line(start, start + maxOf(1L, dur), text, words.ifEmpty { null })
        }
        lines.sortBy { it.startMs }
        return if (lines.isEmpty()) null else Lyrics(lines, synced = true)
    }

    /** How long a line takes to sing, from its text (old estimate): 2–6.8 s. */
    fun vocalMs(text: String): Long {
        val s = text.trim()
        if (s.isEmpty()) return 1800L
        var cjk = 0; var other = 0
        for (ch in s) {
            if (ch.isWhitespace()) continue
            if (ch in '가'..'힣' || ch in '぀'..'ヿ' || ch in '一'..'鿿') cjk++ else other++
        }
        return (1050L + cjk * 240L + other * 95L).coerceIn(2000L, 6800L)
    }

    /**
     * Line ends as shown (old fitEnds + finalizeEndTimes, user 12-02 "가사+간주를 합쳐놔서 진도가 엄청 길어지는"): a last
     * word far longer than the others is cut to 3× their median (≥ 1.2 s); a line's own end far past its estimate ends at
     * the estimate; blank / ♪ marker lines end the line before them; an estimated end stops at the estimate when a long
     * interlude follows. The rest of a gap shows the interlude dots.
     */
    fun fitEnds(r: Lyrics, trackMs: Long): Lyrics {
        if (!r.synced || r.lines.isEmpty()) return r
        val fitted = r.lines.map { l ->
            val est = vocalMs(l.text)
            val w = l.words
            if (!w.isNullOrEmpty()) {
                val last = w.last()
                val cap = if (w.size >= 2) {
                    val med = w.dropLast(1).map { it.durMs }.sorted()[(w.size - 1) / 2]
                    maxOf(1200L, med * 3).takeIf { last.durMs > maxOf(2500L, it) }
                } else est.takeIf { last.durMs > est + 3000L }
                if (cap == null) l else l.copy(words = w.dropLast(1) + last.copy(durMs = cap),
                    endMs = if (l.explicitEnd && l.endMs > last.startMs + cap) last.startMs + cap else l.endMs)
            } else if (l.explicitEnd && l.endMs - l.startMs > est + 3000L) l.copy(endMs = l.startMs + est) else l
        }
        return finalizeEnds(r.copy(lines = fitted), trackMs)
    }

    private fun finalizeEnds(r: Lyrics, trackMs: Long): Lyrics {
        val cleaned = ArrayList<Line>()
        for (cur in r.lines) {
            val txt = cur.text.trim()
            val blank = txt.isEmpty() || txt == "♪" || txt == "🎵" || txt == "..." || txt == "…"
            if (blank && cleaned.isNotEmpty()) {
                val prev = cleaned.last()
                if (!prev.explicitEnd && cur.startMs > prev.startMs + 300L) cleaned[cleaned.size - 1] = prev.copy(endMs = cur.startMs, explicitEnd = true)
                continue
            }
            cleaned += cur
        }
        val out = cleaned.mapIndexed { i, cur ->
            val next = cleaned.getOrNull(i + 1)?.startMs ?: -1L
            val w = cur.words
            if (!w.isNullOrEmpty() && w.last().endMs > cur.startMs) {
                val e = w.last().endMs
                return@mapIndexed cur.copy(endMs = if (next > cur.startMs) minOf(e, next) else e, explicitEnd = true)
            }
            if (cur.explicitEnd && cur.endMs > cur.startMs) return@mapIndexed if (next > cur.startMs && cur.endMs > next) cur.copy(endMs = next) else cur
            val est = vocalMs(cur.text)
            val end = if (next > cur.startMs) {
                if (next - cur.startMs > est + 2200L) cur.startMs + est else next
            } else {
                val tail = if (trackMs > cur.startMs) minOf(cur.startMs + maxOf(est, 4800L), trackMs) else cur.startMs + est
                maxOf(cur.startMs + 1800L, tail)
            }
            cur.copy(endMs = end)
        }
        return r.copy(lines = out)
    }

    // ---- Korean lines that come with the lyrics (never machine translation) ----

    fun hasHangul(s: String?): Boolean = s != null && s.any { it in '가'..'힣' }

    /** A song not in Korean (few Hangul letters): its translation is worth looking for. */
    fun needsKorean(r: Lyrics): Boolean {
        var letters = 0; var hangul = 0
        for (l in r.lines) for (ch in l.text) if (ch.isLetter()) { letters++; if (ch in '가'..'힣') hangul++ }
        return letters >= 12 && hangul / letters.toFloat() < 0.15f
    }

    /** Dual-language LRC: a line and its Korean line at the same time (≤ 150 ms) become one line with [Line.trans]. */
    fun mergeDualKorean(r: Lyrics): Lyrics {
        if (!r.synced || r.lines.size < 2) return r
        val out = ArrayList<Line>()
        var i = 0
        while (i < r.lines.size) {
            val a = r.lines[i]
            val b = r.lines.getOrNull(i + 1)
            if (b != null && kotlin.math.abs(b.startMs - a.startMs) <= 150L) {
                val aKo = hasHangul(a.text); val bKo = hasHangul(b.text)
                if (!aKo && bKo) { out += a.copy(trans = b.text); i += 2; continue }
                if (aKo && !bKo) { out += b.copy(trans = a.text); i += 2; continue }
            }
            out += a; i++
        }
        return r.copy(lines = out)
    }

    /** A provider's separate translation track put under the nearest line (≤ 600 ms). */
    fun mergeTranslation(target: Lyrics, trans: Lyrics): Lyrics = target.copy(lines = target.lines.map { l ->
        val best = trans.lines.minByOrNull { kotlin.math.abs(it.startMs - l.startMs) }
        if (best != null && kotlin.math.abs(best.startMs - l.startMs) < 600L && best.text.isNotEmpty() && best.text != l.text) l.copy(trans = best.text) else l
    })

    /**
     * A foreign song's synced lyrics with Korean lines in the originals' places (user 12-02, "Cry Baby"): taken only when
     * no provider has others.
     */
    fun mixedKorean(r: Lyrics): Boolean {
        if (r.lines.isEmpty()) return false
        var cjk = 0; var latin = 0; var korean = 0
        for (l in r.lines) {
            val m = scripts(l.text)
            when {
                m and 2 != 0 -> cjk++
                m and 9 != 0 -> latin++
                m and 4 != 0 && l.trans.isNullOrEmpty() -> korean++
            }
        }
        val n = r.lines.size
        return (cjk * 2 >= n || (cjk + latin) * 10 >= n * 8) && korean >= 2 && korean * 10 >= n
    }

    // ---- is this hit the song? ----

    fun primaryArtist(a: String): String = a.substringBefore(',').substringBefore('&').trim()

    fun norm(s: String?): String = s.orEmpty().lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]"), "")

    fun cleanTitle(s: String): String {
        var r = s.replace(Regex("(?i)\\s*[(\\[](feat\\.?|ft\\.?|with|prod\\.?|ver\\.?|version|remaster|live|ost|from\\s)[^)\\]]*[)\\]]"), "")
        r = r.replace(Regex("(?i)\\s+-\\s+.*(remaster|version|edit|live|mix|mono|stereo|ver\\.|tour|concert|session|acoustic|unplugged|ライブ).*$"), "")
        return r.trim().ifEmpty { s }
    }

    /** A live / remix / acoustic / cover … hit for a track that is not one. */
    fun versionMismatch(target: String, cand: String): Boolean {
        val t = target.lowercase(Locale.ROOT); val c = cand.lowercase(Locale.ROOT)
        return listOf("live", "remix", "acoustic", "instrumental", "karaoke", "sped up", "slowed", "nightcore", "cover", "piano ver")
            .any { it in c && it !in t }
    }

    fun sameTitle(clean: String, cand: String): Boolean {
        val a = norm(clean); val b = norm(cleanTitle(cand))
        return a.isNotEmpty() && b.isNotEmpty() && (a in b || b in a)
    }

    fun sameArtist(artist: String, cand: String): Boolean {
        val a = norm(artist); val b = norm(cand)
        return a.isNotEmpty() && b.isNotEmpty() && (a in b || b in a)
    }

    /** Writing systems in [s]: 1 Latin, 2 Han or kana, 4 Hangul, 8 other letters. */
    fun scripts(s: String): Int {
        var m = 0
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i); i += Character.charCount(cp)
            if (!Character.isLetter(cp)) continue
            m = m or when (Character.UnicodeScript.of(cp)) {
                Character.UnicodeScript.LATIN -> 1
                Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA -> 2
                Character.UnicodeScript.HANGUL -> 4
                else -> 8
            }
        }
        return m
    }

    private fun sameScript(a: String, b: String) = scripts(a) and scripts(b) != 0

    /**
     * Not this song (user 12-01: a live track got a Chinese song's lyrics; a file got another song by the same artist):
     * same title and artist → this song; same title, artist unknown or in another script → this song; same title,
     * another artist in the same script → only the exact title with close lengths (a cover); same artist, title in another
     * script → only with close lengths; otherwise not. No lyrics beat another song's.
     */
    fun unrelated(artist: String, clean: String, candTitle: String, candArtists: String, lengthsClose: Boolean): Boolean {
        val artistOk = candArtists.split(Regex("[,&/、]| feat\\.? | ft\\.? ")).any { sameArtist(artist, it.trim()) }
        if (sameTitle(clean, candTitle)) {
            if (artistOk || norm(candArtists).isEmpty() || !sameScript(artist, candArtists)) return false
            return !(lengthsClose && norm(clean) == norm(cleanTitle(candTitle)))
        }
        if (!artistOk) return true
        return !(lengthsClose && !sameScript(clean, cleanTitle(candTitle)))
    }
}

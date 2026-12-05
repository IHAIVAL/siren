package com.oneuibook.prism

import android.content.Context

/**
 * L1 (user 2026-12-01, "가사 발음 추가"): a Hangul pronunciation line under Japanese lyric lines.
 *
 * Kanji have several readings that only a dictionary knows, so a line is given a pronunciation only when one can be
 * worked out without guessing: from the provider's own romaji line (NetEase `romalrc`), or from the line itself when it
 * is written in kana only. Other lines get none. Nothing leaves the phone for this except that one NetEase request.
 */
object LyricsPron {
    const val PREF = "lyr_pron"

    /** Worked out in a Korean app (the line is Hangul), whether shown or not, so switching it on needs no new lookup. */
    @JvmStatic
    fun wanted(ctx: Context?): Boolean {
        val c = ctx ?: Img.appContext ?: return false
        return Lyrics.isKoreanApp(c)
    }

    /** Shown under the lyric lines: a Korean app, and the setting on (default). */
    @JvmStatic
    fun shown(ctx: Context?): Boolean {
        val c = ctx ?: Img.appContext ?: return false
        return wanted(c) && MainActivity.prefs(c).getBoolean(PREF, true)
    }

    private fun isKana(ch: Char) = ch in 'ぁ'..'ゖ' || ch in 'ァ'..'ヺ' || ch == 'ー' || ch == 'ゝ' || ch == 'ゞ'
    private fun isHan(ch: Char) = ch in '一'..'鿿' || ch in '㐀'..'䶿' || ch == '々'

    @JvmStatic
    fun hasKana(s: String?): Boolean = s != null && s.any { isKana(it) && it != 'ー' }

    /** Lyrics sung (at least partly) in Japanese: a few lines with kana. */
    @JvmStatic
    fun isJapanese(r: Lyrics.Result?): Boolean {
        if (r == null) return false
        var n = 0
        for (l in r.lines) if (hasKana(l.text)) n++
        return n >= 2 || (n >= 1 && r.lines.size <= 3)
    }

    // ---------------------------------------------------------------- kana → Hangul

    private val BASE: Map<Char, String> = run {
        val m = HashMap<Char, String>()
        fun row(kana: String, hangul: List<String>) { for ((i, ch) in kana.withIndex()) if (ch != '・') m[ch] = hangul[i] }
        // hiragana, a–o order per row
        row("あいうえお", listOf("아", "이", "우", "에", "오"))
        row("かきくけこ", listOf("카", "키", "쿠", "케", "코"))
        row("がぎぐげご", listOf("가", "기", "구", "게", "고"))
        row("さしすせそ", listOf("사", "시", "스", "세", "소"))
        row("ざじずぜぞ", listOf("자", "지", "즈", "제", "조"))
        row("たちつてと", listOf("타", "치", "츠", "테", "토"))
        row("だぢづでど", listOf("다", "지", "즈", "데", "도"))
        row("なにぬねの", listOf("나", "니", "누", "네", "노"))
        row("はひふへほ", listOf("하", "히", "후", "헤", "호"))
        row("ばびぶべぼ", listOf("바", "비", "부", "베", "보"))
        row("ぱぴぷぺぽ", listOf("파", "피", "푸", "페", "포"))
        row("まみむめも", listOf("마", "미", "무", "메", "모"))
        row("や・ゆ・よ", listOf("야", "", "유", "", "요"))
        row("らりるれろ", listOf("라", "리", "루", "레", "로"))
        row("わゐ・ゑを", listOf("와", "이", "", "에", "오"))
        row("ぁぃぅぇぉ", listOf("아", "이", "우", "에", "오"))
        m['ゔ'] = "부"
        m['ゎ'] = "와"
        // katakana: the same sounds
        for ((k, v) in m.toMap()) if (k in 'ぁ'..'ゖ') m[k + 0x60] = v
        m['ヴ'] = "부"
        m['ヷ'] = "바"; m['ヸ'] = "비"; m['ヹ'] = "베"; m['ヺ'] = "보"
        m
    }

    /** Small ゃゅょ (and katakana ャュョ, ァィゥェォ) after a sound in the i row (or any for the vowels). */
    private val SMALL_Y = mapOf('ゃ' to 'a', 'ゅ' to 'u', 'ょ' to 'o', 'ャ' to 'a', 'ュ' to 'u', 'ョ' to 'o')
    private val SMALL_V = mapOf('ぁ' to 'a', 'ぃ' to 'i', 'ぅ' to 'u', 'ぇ' to 'e', 'ぉ' to 'o',
        'ァ' to 'a', 'ィ' to 'i', 'ゥ' to 'u', 'ェ' to 'e', 'ォ' to 'o')

    private const val H0 = 0xAC00

    private fun parts(s: String): IntArray? {
        if (s.length != 1) return null
        val c = s[0].code - H0
        if (c < 0 || c > 11171) return null
        return intArrayOf(c / 588, (c % 588) / 28, c % 28)
    }

    private fun join(l: Int, v: Int, t: Int) = (H0 + l * 588 + v * 28 + t).toChar().toString()

    // vowel index in the Hangul table
    private const val V_A = 0; private const val V_I = 20; private const val V_U = 13; private const val V_E = 5; private const val V_O = 8
    private const val V_YA = 2; private const val V_YU = 17; private const val V_YO = 12
    private const val V_WA = 9; private const val V_WI = 16; private const val V_WE = 15; private const val V_WO = 14

    private fun vowelOf(ch: Char) = when (ch) { 'a' -> V_A; 'i' -> V_I; 'u' -> V_U; 'e' -> V_E; else -> V_O }

    /** A syllable with its vowel changed (ㄱ+ㅣ → ㄱ+ㅑ for きゃ); the same initial. */
    private fun withVowel(syl: String, v: Int): String {
        val p = parts(syl) ?: return syl
        return join(p[0], v, 0)
    }

    /** Adds a final consonant (ㄴ for ん, ㅅ for っ) to the last syllable of [out]; false when there is none to add to. */
    private fun addFinal(out: StringBuilder, t: Int): Boolean {
        if (out.isEmpty()) return false
        val p = parts(out.substring(out.length - 1)) ?: return false
        if (p[2] != 0) return false
        out.setLength(out.length - 1)
        out.append(join(p[0], p[1], t))
        return true
    }

    private const val T_N = 4   // ㄴ
    private const val T_S = 19  // ㅅ

    /**
     * Kana to Hangul, the way Korean listeners usually write Japanese lyrics (か 카, が 가, つ 츠, ん ㄴ받침, っ ㅅ받침).
     * Null when the text has kanji (their reading is unknown) or no kana at all. Other characters are kept.
     */
    @JvmStatic
    fun kanaToHangul(text: String?): String? {
        if (text == null || !hasKana(text) || text.any { isHan(it) }) return null
        val out = StringBuilder()
        var lastWasKana = false
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            when {
                ch == 'ん' || ch == 'ン' -> { if (!addFinal(out, T_N)) out.append("응") }
                ch == 'っ' || ch == 'ッ' -> {
                    // a doubled consonant: ㅅ on the syllable before, unless the line ends there
                    if (i + 1 < text.length && BASE.containsKey(text[i + 1])) addFinal(out, T_S)
                }
                ch == 'ー' -> Unit   // a long vowel: not written
                SMALL_Y.containsKey(ch) && lastWasKana && out.isNotEmpty() -> {
                    val prev = out.substring(out.length - 1)
                    val p = parts(prev)
                    val y = SMALL_Y.getValue(ch)
                    if (p != null && p[2] == 0) {
                        out.setLength(out.length - 1)
                        // ち・じ・し + ゃ: 차, 자, 샤 (ㅊ and ㅈ take the plain vowel)
                        val v = if (p[0] == 14 || p[0] == 12) vowelOf(y) else when (y) { 'a' -> V_YA; 'u' -> V_YU; else -> V_YO }
                        out.append(withVowel(prev, v))
                    } else out.append(BASE[ch] ?: "")
                }
                SMALL_V.containsKey(ch) && lastWasKana && out.isNotEmpty() && (text[i - 1] in "ふフヴゔてテでデうウつツ") -> {
                    // ファ 파, ティ 티, ウィ 위, ツァ 차
                    val prev = out.substring(out.length - 1)
                    val p = parts(prev)
                    val y = SMALL_V.getValue(ch)
                    if (p != null && p[2] == 0) {
                        out.setLength(out.length - 1)
                        val v = if (p[0] == 11 && p[1] == V_U) when (y) { 'a' -> V_WA; 'i' -> V_WI; 'e' -> V_WE; 'o' -> V_WO; else -> V_U }
                        else vowelOf(y)
                        // ファ 파 (ふ alone is 후)
                        out.append(if (p[0] == 18) join(17, v, 0) else withVowel(prev, v))
                    } else out.append(BASE[ch] ?: "")
                }
                BASE.containsKey(ch) -> out.append(BASE[ch])
                else -> {
                    // Japanese punctuation and spaces the Korean way
                    out.append(when (ch) { '、' -> ", "; '。' -> ". "; '　' -> " "; '！' -> "!"; '？' -> "?"; '～' -> "~"; else -> ch.toString() })
                    lastWasKana = false; i++; continue
                }
            }
            lastWasKana = true
            i++
        }
        val s = out.toString().replace(Regex(" {2,}"), " ").trim()
        return s.ifEmpty { null }
    }

    // ---------------------------------------------------------------- romaji → kana → Hangul

    private val ROMAJI: List<Pair<String, String>> = listOf(
        "kya" to "きゃ", "kyu" to "きゅ", "kyo" to "きょ", "gya" to "ぎゃ", "gyu" to "ぎゅ", "gyo" to "ぎょ",
        "sha" to "しゃ", "shu" to "しゅ", "sho" to "しょ", "she" to "しぇ", "shi" to "し",
        "ja" to "じゃ", "ju" to "じゅ", "jo" to "じょ", "je" to "じぇ", "ji" to "じ",
        "cha" to "ちゃ", "chu" to "ちゅ", "cho" to "ちょ", "che" to "ちぇ", "chi" to "ち",
        "tsu" to "つ", "nya" to "にゃ", "nyu" to "にゅ", "nyo" to "にょ", "hya" to "ひゃ", "hyu" to "ひゅ", "hyo" to "ひょ",
        "bya" to "びゃ", "byu" to "びゅ", "byo" to "びょ", "pya" to "ぴゃ", "pyu" to "ぴゅ", "pyo" to "ぴょ",
        "mya" to "みゃ", "myu" to "みゅ", "myo" to "みょ", "rya" to "りゃ", "ryu" to "りゅ", "ryo" to "りょ",
        "fa" to "ふぁ", "fi" to "ふぃ", "fe" to "ふぇ", "fo" to "ふぉ", "fu" to "ふ", "ti" to "てぃ", "di" to "でぃ",
        "ka" to "か", "ki" to "き", "ku" to "く", "ke" to "け", "ko" to "こ",
        "ga" to "が", "gi" to "ぎ", "gu" to "ぐ", "ge" to "げ", "go" to "ご",
        "sa" to "さ", "si" to "し", "su" to "す", "se" to "せ", "so" to "そ",
        "za" to "ざ", "zi" to "じ", "zu" to "ず", "ze" to "ぜ", "zo" to "ぞ",
        "ta" to "た", "tu" to "つ", "te" to "て", "to" to "と",
        "da" to "だ", "du" to "づ", "de" to "で", "do" to "ど",
        "na" to "な", "ni" to "に", "nu" to "ぬ", "ne" to "ね", "no" to "の",
        "ha" to "は", "hi" to "ひ", "hu" to "ふ", "he" to "へ", "ho" to "ほ",
        "ba" to "ば", "bi" to "び", "bu" to "ぶ", "be" to "べ", "bo" to "ぼ",
        "pa" to "ぱ", "pi" to "ぴ", "pu" to "ぷ", "pe" to "ぺ", "po" to "ぽ",
        "ma" to "ま", "mi" to "み", "mu" to "む", "me" to "め", "mo" to "も",
        "ya" to "や", "yu" to "ゆ", "yo" to "よ",
        "ra" to "ら", "ri" to "り", "ru" to "る", "re" to "れ", "ro" to "ろ",
        "wa" to "わ", "wo" to "を", "va" to "ゔぁ", "vi" to "ゔぃ", "vu" to "ゔ", "ve" to "ゔぇ", "vo" to "ゔぉ",
        "a" to "あ", "i" to "い", "u" to "う", "e" to "え", "o" to "お",
    ).sortedByDescending { it.first.length }

    private fun macron(ch: Char) = when (ch) { 'ā' -> "aa"; 'ī' -> "ii"; 'ū' -> "uu"; 'ē' -> "ee"; 'ō' -> "ou"; 'â' -> "aa"; 'î' -> "ii"; 'û' -> "uu"; 'ê' -> "ee"; 'ô' -> "ou"; else -> null }

    /**
     * Hepburn romaji (NetEase `romalrc`) to Hangul. NetEase often splits it syllable by syllable ("me n do u"), so the
     * romaji tokens of a run are read together ("멘도우"); a token that is not romaji (an English word) is kept as it is
     * and ends the run. Null when nothing could be read.
     */
    @JvmStatic
    fun romajiToHangul(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val out = ArrayList<String>()
        val run = StringBuilder()
        var any = false
        fun flush() {
            if (run.isEmpty()) return
            val h = kanaToHangul(run.toString())
            if (h != null) { out.add(h); any = true }
            run.setLength(0)
        }
        val tokens = text.trim().split(Regex("\\s+"))
        // split syllable by syllable (most tokens one kana long): read the run together; else word by word
        val syllables = tokens.count { it.length <= 3 } * 5 >= tokens.size * 4 && tokens.size > 2
        for (raw in tokens) {
            val w0 = StringBuilder()
            for (ch in raw.lowercase()) w0.append(macron(ch) ?: ch.toString())
            val w = w0.toString().trim { !it.isLetter() && it != '\'' && it != '-' }
            if (w.isEmpty()) continue
            val kana = romajiWordToKana(w)
            if (kana != null) { run.append(kana); if (!syllables) flush() }
            else { flush(); out.add(raw) }
        }
        flush()
        return if (any) out.joinToString(" ") else null
    }

    private fun romajiWordToKana(w: String): String? {
        val b = StringBuilder()
        var i = 0
        while (i < w.length) {
            val ch = w[i]
            val next = if (i + 1 < w.length) w[i + 1] else ' '
            when {
                ch == '\'' || ch == '-' -> { i++; continue }
                // ん: n at the end or before a consonant (or an apostrophe); m before b, p, m (shimbun)
                ch == 'n' && next !in "aeiouy" -> { b.append('ん'); i++; continue }
                ch == 'm' && next in "bpm" -> { b.append('ん'); i++; continue }
                // a doubled consonant (kk, tt, ss, pp, tch): small っ
                (ch == next && ch !in "aeioun") || (ch == 't' && w.startsWith("tch", i)) -> { b.append('っ'); i++; continue }
            }
            val m = ROMAJI.firstOrNull { w.startsWith(it.first, i) } ?: return null
            b.append(m.second)
            i += m.first.length
        }
        return b.toString()
    }

    // ---------------------------------------------------------------- filling a result

    /**
     * Puts the pronunciation line on the lines of [r] that can have one. [romaji]: the provider's romaji lyrics as
     * timed lines (null: none); a line takes the romaji line timed closest to it, within 1.2 s. True when a line changed.
     */
    @JvmStatic
    fun fill(r: Lyrics.Result?, romaji: Lyrics.Result?): Boolean {
        if (r == null || !isJapanese(r)) return false
        var changed = false
        val rl = romaji?.lines?.filter { it.text.isNotBlank() }
        for (l in r.lines) {
            if (l.pron != null || !hasKana(l.text) && l.text.none { isHan(it) }) continue
            var p: String? = null
            if (rl != null && r.synced && romaji.synced) {
                val near = rl.minByOrNull { Math.abs(it.time - l.time) }
                if (near != null && Math.abs(near.time - l.time) <= 1200L) p = romajiToHangul(near.text)
            }
            if (p == null) p = kanaToHangul(l.text)
            if (p != null && p != l.text) { l.pron = p; changed = true }
        }
        return changed
    }
}

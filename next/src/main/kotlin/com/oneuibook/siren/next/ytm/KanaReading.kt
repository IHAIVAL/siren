package com.oneuibook.siren.next.ytm

/**
 * Whether a title in Latin letters can be the reading of a title in Japanese (2.8.5, user 12-13 "없는건 아닌데 못잡네":
 * 폴백 모드 marked ジョジョ〜その血の運命 and 裏切り者のレクイエム - Giorno Ver. 재생 불가 while YouTube Music lists both,
 * as "JOJO SONO CHINO SADAME" by 富永TOMMY弘明 and "Uragirimonono Requiem Giorno Ver." by 菅野祐悟: the title in Latin
 * letters and the artist in kanji, the other way round from Spotify's list, so no name of the two was the same).
 *
 * A kanji's reading is only in a dictionary, so this does not read the title; it checks what can be checked without
 * one. The Japanese title's hiragana have one reading each, its Latin words are themselves, and both must stand in the
 * Latin title in the same order, with room between them for the kanji and the katakana (a loanword is spelt its own
 * way: レクイエム, "Requiem") and no more room than those could fill: その血の運命 is "… sono … no …" and so
 * "jojo sono chi no sadame", and not "JoJo Sonochino Kioku～end of THE WORLD～", which is too long after its "no". A
 * title with too little to check ([MIN_SURE] letters) is not said to be the same.
 */
object KanaReading {
    /** At least this many Latin letters must be known for sure (hiragana read, Latin words) before a title is said to fit. */
    const val MIN_SURE = 4

    /** One of [a] and [b] is written in Japanese, the other in Latin letters only, and the Latin one can be its reading. */
    fun same(a: String, b: String): Boolean {
        val x = java.text.Normalizer.normalize(a, java.text.Normalizer.Form.NFKC)
        val y = java.text.Normalizer.normalize(b, java.text.Normalizer.Form.NFKC)
        val (jp, latin) = when {
            japanese(x) && latinOnly(y) -> x to y
            japanese(y) && latinOnly(x) -> y to x
            else -> return false
        }
        val p = pattern(jp) ?: return false
        return p.second >= MIN_SURE && Regex(p.first).matches(letters(latin))
    }

    private fun hira(c: Char) = c in 'ぁ'..'ゖ'
    private fun kata(c: Char) = c in 'ァ'..'ヺ'
    private fun han(c: Char) = c in '一'..'鿿' || c in '㐀'..'䶿' || c == '々'
    private fun ascii(c: Char) = c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9'
    private fun japanese(s: String) = s.any { hira(it) || kata(it) || han(it) }
    private fun latinOnly(s: String) = s.any { it.isLetter() } && s.none { it.isLetter() && it.code > 0x24F }

    /** A Latin title as its letters and digits: lowercase, without accents. */
    private fun letters(s: String): String = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).lowercase()
        .filter { it in 'a'..'z' || it in '0'..'9' }

    private val ONE: Map<Char, String> = run {
        val m = HashMap<Char, String>()
        fun row(kana: String, vararg r: String) { for ((i, ch) in kana.withIndex()) m[ch] = r[i] }
        row("あいえお", "a", "i", "e", "o")
        row("かきくけこ", "ka", "ki", "ku", "ke", "ko"); row("がぎぐげご", "ga", "gi", "gu", "ge", "go")
        row("さしすせそ", "sa", "(?:shi|si)", "su", "se", "so"); row("ざじずぜぞ", "za", "(?:ji|zi)", "zu", "ze", "zo")
        row("たちつてと", "ta", "(?:chi|ti)", "(?:tsu|tu)", "te", "to"); row("だぢづでど", "da", "(?:ji|di)", "(?:zu|du)", "de", "do")
        row("なにぬねの", "na", "ni", "nu", "ne", "no")
        // (は and へ as words are said "wa" and "e")
        row("はひふへほ", "(?:ha|wa)", "hi", "(?:fu|hu)", "(?:he|e)", "ho")
        row("ばびぶべぼ", "ba", "bi", "bu", "be", "bo"); row("ぱぴぷぺぽ", "pa", "pi", "pu", "pe", "po")
        row("まみむめも", "ma", "mi", "mu", "me", "mo"); row("やゆよ", "ya", "yu", "yo")
        row("らりるれろ", "ra", "ri", "ru", "re", "ro"); row("わを", "wa", "(?:o|wo)")
        m['ん'] = "[nm]"
        m
    }
    /** The sound before a small ゃ ゅ ょ. */
    private val BEFORE_Y = mapOf('き' to "ky", 'ぎ' to "gy", 'し' to "(?:sh|sy)", 'じ' to "(?:j|jy|zy)", 'ち' to "(?:ch|ty)", 'に' to "ny",
        'ひ' to "hy", 'び' to "by", 'ぴ' to "py", 'み' to "my", 'り' to "ry")
    private val SMALL_Y = mapOf('ゃ' to "a", 'ゅ' to "u", 'ょ' to "o")

    /** [jp] as a pattern over a Latin title's letters, and how many of its letters are sure; null when it has what can't be checked (Hangul). */
    private fun pattern(jp: String): Pair<String, Int>? {
        val out = StringBuilder()
        var sure = 0
        var i = 0
        while (i < jp.length) {
            val c = jp[i]
            when {
                ascii(c) -> { out.append(c.lowercaseChar()); sure++; i++ }
                hira(c) -> {
                    val y = jp.getOrNull(i + 1)?.let { SMALL_Y[it] }
                    val before = BEFORE_Y[c]
                    when {
                        y != null && before != null -> { out.append(before).append(y); sure += 2; i += 2 }
                        // (a long sound's う is written or not: とう "to", "tou"; the small っ doubles the next sound's first letter)
                        c == 'う' -> { out.append("u?"); i++ }
                        c == 'っ' -> { out.append("[a-z]?"); i++ }
                        ONE[c] != null -> { out.append(ONE[c]); sure += 2; i++ }
                        else -> { out.append("[a-z]{0,2}"); i++ }
                    }
                }
                // (katakana: a name is read as it is written, a loanword is spelt its own way; kanji: a reading of a few
                // letters each, a long one now and then: 魂 "tamashii")
                kata(c) || c == 'ー' -> { var n = 0; while (i < jp.length && (kata(jp[i]) || jp[i] == 'ー')) { n++; i++ }; out.append("[a-z]{1,${3 * n + 2}}") }
                han(c) -> { var n = 0; while (i < jp.length && han(jp[i])) { n++; i++ }; out.append("[a-z]{1,${4 * n + 5}}") }
                c.isLetter() -> return null
                else -> i++
            }
        }
        return out.toString() to sure
    }
}

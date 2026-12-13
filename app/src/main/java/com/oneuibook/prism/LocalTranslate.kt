package com.oneuibook.prism

/** An on-device translator: source texts in [from] → their translations in [to] (same size), or null on failure. */
fun interface LocalTranslator {
    @Throws(Exception::class)
    fun translate(texts: List<String>, from: String, to: String): List<String>?
}

/**
 * L1-E1: line-by-line source language for the engines that need one (Android's on-device translation, later ML Kit).
 * A Japanese song's English lines are translated as English, not as Japanese. Lines are grouped by language, each group
 * goes to the translator on its own, and a failed group leaves only its own lines untranslated.
 */
object LocalTranslate {
    private fun isHangul(ch: Char) = ch in '가'..'힣' || ch in 'ᄀ'..'ᇿ' || ch in '㄰'..'㆏'
    private fun isKana(ch: Char) = ch in '぀'..'ヿ' || ch in 'ㇰ'..'ㇿ'
    private fun isHan(ch: Char) = ch in '一'..'鿿' || ch in '㐀'..'䶿'
    private fun isLatin(ch: Char) = Character.isLetter(ch) && ch.code < 0x250

    /**
     * Hangul → ko; kana → ja; Han only → the song's language when that is ja or zh, else zh; Latin letters only → en;
     * anything else (no letters, other scripts, mixed Han and Latin) → the song's language.
     */
    @JvmStatic
    fun lineLang(line: String, songLang: String): String {
        var hangul = false; var kana = false; var han = false; var latin = false; var other = false
        for (ch in line) {
            when {
                isHangul(ch) -> hangul = true
                isKana(ch) -> kana = true
                isHan(ch) -> han = true
                isLatin(ch) -> latin = true
                Character.isLetter(ch) -> other = true
            }
        }
        if (hangul) return "ko"
        if (kana) return "ja"
        if (han && !latin && !other) return if (songLang == "ja" || songLang == "zh") songLang else "zh"
        if (latin && !han && !other) return "en"
        return songLang
    }

    /**
     * Translates [texts] into [target] group by group. Lines whose language is [target] are skipped. The result has one
     * entry per text, in order: the translation, or null (skipped, or its group failed).
     */
    @JvmStatic
    fun byLine(texts: List<String>, songLang: String, target: String, tr: LocalTranslator): List<String?> {
        val out = arrayOfNulls<String>(texts.size)
        val groups = LinkedHashMap<String, MutableList<Int>>()
        for ((i, t) in texts.withIndex()) {
            val lang = lineLang(t, songLang)
            if (lang == target) continue
            groups.getOrPut(lang) { ArrayList() }.add(i)
        }
        for ((lang, idx) in groups) {
            val got = try { tr.translate(idx.map { texts[it] }, lang, target) } catch (e: Exception) { null }
            if (got == null || got.size != idx.size) continue
            for ((k, i) in idx.withIndex()) out[i] = got[k]
        }
        return out.toList()
    }
}

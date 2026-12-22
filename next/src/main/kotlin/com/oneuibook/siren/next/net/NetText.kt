package com.oneuibook.siren.next.net

import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.text.Normalizer

/**
 * Text from files and servers that don't say how it is written: `.lrc` files, the names an old FTP server lists, an old
 * MP3's tags. UTF-8 when it is whole UTF-8, UTF-16 by its mark, else the likeliest of Korean (CP949) and Japanese
 * (Shift_JIS, EUC-JP), by how many of its letters are the everyday ones of that language.
 */
object NetText {
    private fun charset(vararg names: String): Charset? = names.firstNotNullOfOrNull { runCatching { Charset.forName(it) }.getOrNull() }
    // (the names Android's ICU and a desktop Java know them by)
    val KOREAN: Charset? by lazy { charset("x-windows-949", "MS949", "windows-949", "cp949", "EUC-KR") }
    val JAPANESE: Charset? by lazy { charset("windows-31j", "Shift_JIS") }
    private val EUC_JP: Charset? by lazy { charset("EUC-JP") }

    fun decode(b: ByteArray): String {
        if (b.size >= 3 && b[0] == 0xEF.toByte() && b[1] == 0xBB.toByte() && b[2] == 0xBF.toByte()) return String(b, 3, b.size - 3, Charsets.UTF_8)
        if (b.size >= 2 && b[0] == 0xFF.toByte() && b[1] == 0xFE.toByte()) return String(b, 2, b.size - 2, Charsets.UTF_16LE)
        if (b.size >= 2 && b[0] == 0xFE.toByte() && b[1] == 0xFF.toByte()) return String(b, 2, b.size - 2, Charsets.UTF_16BE)
        strict(b, Charsets.UTF_8)?.let { return it }
        return old(b) ?: String(b, Charsets.ISO_8859_1)
    }

    /** [b] in the likeliest old encoding, or null when it is whole in none. */
    fun old(b: ByteArray): String? = listOf(KOREAN, JAPANESE, EUC_JP).filterNotNull()
        .mapNotNull { c -> strict(b, c)?.let { it to score(it, c === KOREAN) } }.maxByOrNull { it.second }?.first

    /** [b] in [c], or null when a byte of it is none of [c]'s. */
    fun strict(b: ByteArray, c: Charset): String? = runCatching {
        c.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b)).toString()
    }.getOrNull()

    private fun score(s: String, korean: Boolean): Double {
        var sum = 0.0; var n = 0
        for (ch in s) {
            if (ch.code < 0x80) continue
            n++
            sum += when (ch) {
                in '\uAC00'..'\uD7A3' -> if (korean && everyday(ch)) 1.0 else -0.3
                in '\u3041'..'\u30FE' -> if (korean) 0.4 else 1.0
                in '\u4E00'..'\u9FFF' -> if (korean) 0.3 else 0.6
                in '\uFF61'..'\uFF9F' -> -0.5   // (half-width kana: Korean bytes read as Shift_JIS)
                else -> 0.1
            }
        }
        return if (n == 0) 0.0 else sum / n
    }

    /** One of the 2,350 syllables of the first Korean standard (the rest of CP949 hardly occurs in names). */
    private fun everyday(ch: Char): Boolean {
        val b = runCatching { ch.toString().toByteArray(KOREAN!!) }.getOrNull() ?: return false
        return b.size == 2 && (b[0].toInt() and 0xFF) in 0xB0..0xC8 && (b[1].toInt() and 0xFF) >= 0xA1
    }

    /** A name for people: a Mac writes 한 as ㅎ+ㅏ+ㄴ in file names, which no search finds. */
    fun shown(name: String): String = if (Normalizer.isNormalized(name, Normalizer.Form.NFC)) name else Normalizer.normalize(name, Normalizer.Form.NFC)
}

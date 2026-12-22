package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.core.ffi.kanaToHangul as coreKanaToHangul
import com.oneuibook.siren.next.core.ffi.lyricsFillPron
import com.oneuibook.siren.next.core.ffi.lyricsIsJapanese
import com.oneuibook.siren.next.core.ffi.romajiToHangul as coreRomajiToHangul
import com.oneuibook.siren.next.core.wire

/**
 * Sing (§3.3): a Hangul pronunciation line under Japanese lyric lines (core/siren-lyrics, hangul.rs).
 *
 * Kanji have several readings that only a dictionary knows, so a line gets a pronunciation only when one can be worked
 * out without guessing: from the provider's own romaji line (NetEase `romalrc`), or from the line itself when it is
 * written in kana only. Other lines get none.
 */
object Romaji {
    fun isHan(ch: Char) = ch in '一'..'鿿' || ch in '㐀'..'䶿' || ch == '々'

    /** Lyrics sung (at least partly) in Japanese: a few lines with kana. */
    fun isJapanese(r: Lyrics?): Boolean = r != null && lyricsIsJapanese(r.wire())

    /**
     * Kana to Hangul, the way Korean listeners usually write Japanese lyrics (か 카, が 가, つ 츠, ん ㄴ받침, っ ㅅ받침).
     * Null when the text has kanji (their reading is unknown) or no kana at all. Other characters are kept.
     */
    fun kanaToHangul(text: String?): String? = coreKanaToHangul(text.wire())

    /** Hepburn romaji (NetEase `romalrc`) to Hangul; an English word is kept as it is. Null when nothing could be read. */
    fun romajiToHangul(text: String?): String? = coreRomajiToHangul(text.wire())

    /**
     * [r] with the pronunciation line on the lines that can have one. [romaji]: the provider's romaji lyrics as timed
     * lines (null: none); a line takes the romaji line timed closest to it, within 1.2 s.
     */
    fun fill(r: Lyrics, romaji: Lyrics?): Lyrics = lyricsFillPron(r.wire(), romaji?.wire()).app()
}

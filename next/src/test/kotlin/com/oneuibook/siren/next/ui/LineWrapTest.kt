package com.oneuibook.siren.next.ui

import com.mocharealm.accompanist.lyrics.ui.internal.text.graphemeBoundaries
import com.mocharealm.accompanist.lyrics.ui.internal.text.lineBreakBoundaries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 3.16.0 (user "그리고 줄바꿈 좀 손봐주면 안돼?", 輝いて消えない / ものに手を伸ばして in a picture to share): where lyrics are broken, with
 * the platform's own ICU and widths that are the same everywhere (a full-width letter is 1). Runs on the PC as well, over
 * Skia's ICU (ui/build.gradle.kts): the same rows.
 */
@RunWith(RobolectricTestRunner::class)
class LineWrapTest {
    private fun wide(c: Char) = when {
        c == ' ' || c in ",.!?'’:;" -> 0.3f
        c.code < 128 && c.isLetterOrDigit() -> 0.58f
        else -> 1f
    }
    private fun wide(s: String) = s.trimEnd().fold(0f) { w, c -> w + wide(c) }
    private fun ranks(t: String) = LineWrap.ranks(t, lineBreakBoundaries(t, null))

    private fun rows(t: String, max: Float): List<String> {
        val letters = graphemeBoundaries(t)
        val r = ranks(t).also { for (i in it.indices) if (!letters[i]) it[i] = Int.MAX_VALUE }
        var from = 0
        return LineWrap.rows(t.length, r, max) { a, b -> wide(t.substring(a, b)) }!!.map { to -> t.substring(from, to).also { from = to } }
    }

    /** [want]: the rows, / between them. */
    private fun check(want: String, max: Float) {
        val t = want.replace(" / ", " ").replace("/", "")
        val got = rows(t, max)
        assertEquals(want, got.joinToString("/") { it }.replace(" /", " / "))
        assertEquals("nothing lost", t, got.joinToString(""))
        assertTrue(got.toString(), got.all { wide(it) <= max })
    }

    /** The line of the user's picture and the plan's other lines, at a phone's width. */
    @Test fun linesOfTheLyricsAreBrokenWhereTheyPause() {
        check("輝いて消えないものに/手を伸ばして", LINE)
        check("輝いて消えない物に/手を伸ばして", LINE)
        check("偶然の先、必然の先、/言葉は光すらも超えて", LINE)
        check("このイデアが描くでしょう / (イデアが溢れて眠れない)", LINE)
        check("君のお願いを/全部叶えてあげたいんだ", LINE)
        check("ずっとずっと/探していたあの日の思い出を", LINE)
        check("I love youが言えなくて/泣いていた夜に", LINE)
    }

    /** The pronunciations of the user's first picture: they were broken inside 히카리 and 코토바와. */
    @Test fun pronunciationsAreBrokenAtTheirCommas() {
        check("구우젠노 히카리, 히츠젠노 히카리, / 운메이와 치츠조오 코에테", CAPTION)
        check("구우젠노 사키, 히츠젠노 사키, / 코토바와 히카리스라모 코에테", CAPTION)
        check("텐조오노 사키, 호시보시노 사키, / 우추우노 사키, 긴가오 코에테", CAPTION)
    }

    @Test fun aLineThatFitsIsLeftWhole() {
        for (t in listOf("この", "이", "輝いて、消えない", "그래, 너를 사랑해", "I love you")) assertEquals(listOf(t), rows(t, LINE))
    }

    /** The rank of the place marked | in [t]. */
    private fun at(t: String) = ranks(t.replace("|", ""))[t.indexOf('|')]

    @Test fun howWellAPlaceReadsBroken() {
        assertEquals(LineWrap.MARK, at("先、|言葉"))
        assertEquals(LineWrap.MARK, at("히카리, |히츠젠노"))
        assertEquals(LineWrap.SPACE, at("나는 |너를"))
        assertEquals(LineWrap.PARTICLE, at("ものに|手を"))
        assertEquals(LineWrap.PARTICLE, at("名前を|ください"))
        assertEquals(LineWrap.PARTICLE, at("だから|君は"))
        assertEquals(LineWrap.SCRIPT, at("消えない|光"))
        assertEquals(LineWrap.SCRIPT, at("夜|love"))
        // (one word: 思い出, 受け取る; お stays with 願い, so the line is broken before it)
        assertEquals(LineWrap.LETTER, at("思い|出"))
        assertEquals(LineWrap.LETTER, at("受け|取る"))
        assertEquals(LineWrap.LETTER, at("君のお|願い"))
        assertEquals(LineWrap.SCRIPT, at("君の|お願い"))
        assertEquals(LineWrap.PARTICLE, at("星に|お願い"))
        // (what is said of a quote stays with it)
        assertEquals(LineWrap.LETTER, at("「さよなら」|と言った"))
        assertEquals(LineWrap.MARK, at("「さよなら」|君は"))
        for (t in listOf("히|카리", "エイ|プリルフール", "エイプリル|フール", "lo|ve", "don|'t", "don'|t", "待っ|て", "き|ゃ", "人|々", "先|、言葉",
            "(|イデア", "히카리|, ", "히카리,| 히츠", "가\n\u200B|나")) assertEquals(t, LineWrap.WORD, at(t))
    }

    /** A word is cut only when it is wider than the row by itself, and then only that word. */
    @Test fun onlyAWordWiderThanTheRowIsCut() {
        val long = "가".repeat(40)
        for (t in listOf(long, "나는 $long 너를 사랑해")) {
            val got = rows(t, LINE)
            assertEquals(t, got.joinToString(""))
            assertTrue(got.toString(), got.all { wide(it) <= LINE })
            for (w in listOf("나는", "너를", "사랑해").filter { it in t }) assertTrue("$w in $got", got.any { w in it })
        }
        // (at every width a word fits in, it is whole)
        val t = "돌아보면 늘 같은 자리였는데 손을 놓던 그 순간에도 나는 너를 미워할 수 없었어"
        for (max in 5..40) for (r in rows(t, max.toFloat()).dropLast(1)) assertTrue("$max: $r", r.endsWith(' '))
    }

    private companion object {
        /** A line's letters and a caption's on a phone. */
        const val LINE = 14.5f
        const val CAPTION = 24.5f
    }
}

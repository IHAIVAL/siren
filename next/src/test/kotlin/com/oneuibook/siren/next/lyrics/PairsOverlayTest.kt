package com.oneuibook.siren.next.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 2.5.0 round TR1 (user 12-09, Vaundy 怪獣の花唄: Apple's word-synced lines + a blog's translation; "君の歌" and the last
 * "すぎてく日々には鈍感な君へ" shown with no translation while their neighbours had one): a page line over several synced
 * lines no longer leaves the later ones without its translation.
 */
class PairsOverlayTest {
    private fun line(t0: Long, t1: Long, text: String) =
        Line(t0, t1, text, words = text.mapIndexed { i, c -> Word(t0 + i * (t1 - t0) / text.length, (t1 - t0) / text.length, c.toString()) })

    private val page = listOf(
        PageLine("君が好きだと叫びたい", "너를 좋아한다고 외치고 싶어"),
        PageLine("思い出すのは 君の歌", "떠오르는 건 너의 노래"),
        PageLine("夜を越えて会いに行く", "밤을 넘어 만나러 가"),
        PageLine("すぎてく日々には鈍感な君へ", "지나가는 날들에는 둔감한 너에게"),
    )

    @Test fun aPageLineOverTwoSyncedLinesMakesThemOneShownLine() {
        val r = Lyrics(listOf(
            line(0, 2_000, "君が好きだと叫びたい"),
            line(2_000, 3_500, "思い出すのは"),
            line(3_600, 5_000, "君の歌"),
            line(5_200, 7_000, "夜を越えて会いに行く"),
            line(7_200, 8_500, "すぎてく日々には"),
            line(8_600, 10_000, "鈍感な君へ"),
        ), synced = true)
        val o = Pairs.overlay(r, page, wantKo = true)!!
        assertEquals(listOf("君が好きだと叫びたい", "思い出すのは 君の歌", "夜を越えて会いに行く", "すぎてく日々には 鈍感な君へ"), o.lines.map { it.text })
        assertEquals(page.map { it.ko }, o.lines.map { it.trans })
        val merged = o.lines[1]
        assertEquals(2_000L, merged.startMs)
        assertEquals(5_000L, merged.endMs)
        assertEquals("the words of both, in a row", "思い出すのは 君の歌", merged.words!!.joinToString("") { it.text })
    }

    @Test fun tooFarApartEachLineShowsTheTranslation() {
        val r = Lyrics(listOf(
            line(0, 2_000, "君が好きだと叫びたい"),
            line(2_000, 3_500, "思い出すのは"),
            line(6_000, 7_500, "君の歌"),
            line(7_600, 9_000, "夜を越えて会いに行く"),
            line(9_200, 12_000, "すぎてく日々には鈍感な君へ"),
        ), synced = true)
        val o = Pairs.overlay(r, page, wantKo = true)!!
        assertEquals(5, o.lines.size)
        assertEquals("떠오르는 건 너의 노래", o.lines[1].trans)
        assertEquals("not left without one", "떠오르는 건 너의 노래", o.lines[2].trans)
        assertEquals("밤을 넘어 만나러 가", o.lines[3].trans)
    }

    @Test fun aSyncedLineNoPageLineReachesKeepsItsOwn() {
        val r = Lyrics(listOf(
            line(0, 2_000, "君が好きだと叫びたい"),
            line(2_000, 5_000, "思い出すのは君の歌"),
            line(5_200, 6_000, "ラララ"),
            line(6_200, 8_000, "夜を越えて会いに行く"),
            line(8_200, 11_000, "すぎてく日々には鈍感な君へ"),
        ), synced = true)
        val o = Pairs.overlay(r, page, wantKo = true)!!
        assertEquals(5, o.lines.size)
        assertNull(o.lines[2].trans)
    }

    /**
     * 2.5.0 round TR2 (user 12-09, You & 合図 / 音乃瀬奏: the site gives the meaning first and the sound second, so the sound
     * showed as the translation): the page's two Korean lines are set the right way round by how the original sounds.
     */
    @Test fun aPageWithTheMeaningFirstIsTurnedRound() {
        val swapped = listOf(
            PageLine("ねえ きこえる", "있잖아 들려?", "네에 키코에루"),
            PageLine("あいずを おくるよ", "신호를 보낼게", "아이즈오 오쿠루요"),
            PageLine("君の なまえを よぶ", "너의 이름을 불러", "키미노 나마에오 요부"),
            PageLine("Hello", "안녕", "헬로"),
        )
        // (PageLine(orig, ko, pron): the page read as "sound, then meaning" put the meaning in pron)
        val o = Pairs.ordered(swapped.map { PageLine(it.orig, it.pron, it.ko) })
        assertEquals(swapped.map { it.ko }, o.map { it.ko })
        assertEquals(swapped.map { it.pron }, o.map { it.pron })
        assertEquals("already right: left as it is", swapped, Pairs.ordered(swapped))
        val one = listOf(PageLine("ねえ きこえる", "있잖아 들려?"), PageLine("あいずを おくるよ", "신호를 보낼게"), PageLine("Hello", "안녕"))
        assertEquals("one Korean line: nothing to turn", one, Pairs.ordered(one))
    }
}

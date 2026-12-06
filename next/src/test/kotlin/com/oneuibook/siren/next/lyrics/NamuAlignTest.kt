package com.oneuibook.siren.next.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 0.0.9 feedback (Vaundy 花占い / CHAINSAW BLOOD, "싱크랑 줄바꿈이 다른건데"): Namuwiki's lines put on synced lyrics that
 * break their lines elsewhere, and Namuwiki's two lyrics layouts as the QA thread recorded them (masked page skeletons in
 * the project files, namu/README.md). The lines here are made up for the test.
 */
class NamuAlignTest {
    private fun synced(vararg l: String) = Lyrics(l.mapIndexed { i, t -> Line(1000L + i * 4000L, 0, t) }, synced = true)

    private val A = "君と見上げた夜空の星"
    private val B = "ひとつだけ光っていた"
    private val C = "名前も知らない街で"
    private val D = "迷いながら歩いてた"
    private val E = "明日へ続く道の上"

    /** The page splits the lines elsewhere and writes one word otherwise: every synced line gets its translation. */
    @Test
    fun linesSplitElsewhereStillGetTheirTranslation() {
        val r = synced("願うなら 僕たちを", "出会うよりもずっと遠くに", "歩きだそう 風の中", "光る方へ")
        val page = listOf(
            PageLine("願うなら", "바란다면"),
            PageLine("僕たちを出会うよりも", "우리를 만나기보다"),
            PageLine("ずっと遠くに", "훨씬 멀리"),
            PageLine("歩き出そう風の中", "걸어가자 바람 속"), // 出 where the synced line has だ
            PageLine("光る方へ", "빛나는 쪽으로"),
        )
        val out = Pairs.retime(r, page, wantKo = true)!!
        assertEquals(5, out.lines.size)
        assertTrue(out.lines.all { it.trans != null })
        val walk = out.lines.first { it.text == "歩き出そう風の中" }
        assertEquals("at the synced line it is in, not between its neighbours", 9000L, walk.startMs)
        // a page line inside a synced line: its time where it starts in it
        val far = out.lines.first { it.text == "ずっと遠くに" }
        assertTrue(far.startMs in 5001L until 9000L)
    }

    /**
     * The first chorus is written a little otherwise in the synced lyrics: the old search found the page's first line
     * at the second chorus and lost every line between (too little found, so no translation was put by time at all).
     */
    @Test
    fun aLineFoundAtTheLaterChorusNoLongerLosesTheLinesBetween() {
        val a1 = "君と見あげた夜空の星" // the first chorus, 上 written in kana
        val r = synced(a1, B, C, D, E, A, B)
        val page = listOf(A, B, C, D, E, A, B).map { PageLine(it, "번역 " + it.length) }
        val out = Pairs.retime(r, page, wantKo = true)!!
        assertEquals(listOf(1000L, 5000L, 9000L, 13000L, 17000L, 21000L, 25000L), out.lines.map { it.startMs })
        assertTrue(out.lines.all { it.trans != null })
    }

    /** A page with more than the synced lyrics (a full version over a short one): taken, its other lines left out. */
    @Test
    fun aLongerPageCoversTheSyncedLinesAndItsOtherLinesAreLeftOut() {
        val r = synced(A, B, C)
        val page = listOf(A, B, C, D, E, "遠くで鐘が鳴っている", "ふたりの影が伸びてく").map { PageLine(it, "번역") }
        val out = Pairs.retime(r, page, wantKo = true)!!
        assertEquals(listOf(A, B, C), out.lines.map { it.text })
        assertTrue(out.lines.all { it.trans == "번역" })
        // another song's page is still not taken
        assertNull(Pairs.retime(r, listOf(D, E, "遠くで鐘が鳴っている", "ふたりの影が伸びてく").map { PageLine(it, "번역") }, wantKo = true))
    }

    private fun article(table: String) =
        "<html><head><title>X - 나무위키</title></head><body><h2>1. 개요</h2><p>작사 작곡 가</p><h2>3. 가사</h2>$table<h2>4. 기타</h2><p>가</p></body></html>"

    private val origCell = "<td style=\"background-color:light-dark(rgb(117,10,26),rgb(94,8,21));color:light-dark(#fff,#fff);text-align:center;\"><div><strong>"
    private fun orig(t: String) = "<tr>$origCell$t</strong></div></td></tr>"
    private fun plain(t: String) = "<tr><td style=\"text-align:center;\"><div>$t</div></td></tr>"

    /**
     * CHAINSAW BLOOD's layout: one row per line, the original's cell coloured and bold, its pronunciation and translation
     * in the rows after it; English lines without either; a Korean note in an original's cell at the end. Read as a
     * Korean song's lyrics until now (no translated lines at all).
     */
    @Test
    fun aTableOfOneRowPerLineIsReadByItsCells() {
        val rows = StringBuilder("<table><tbody>")
        rows.append(orig(A)).append(plain(" 키미토 미아게타 요조라노 호시")).append(plain("너와 올려다본 밤하늘의 별"))
        rows.append(orig("Running through the night")) // no rows after it
        rows.append(orig(B)).append(plain("히토츠다케 히캇테이타")).append(plain("하나만 <ruby>빛나<rp>(</rp><rt>빛나</rt><rp>)</rp></ruby>고 있었어<a class=\"x\"><span></span>[1]</a>"))
        rows.append(orig("Don't stop now")).append(orig("Keep on going"))
        rows.append(orig(C)).append(plain("나마에모 시라나이 마치데")).append(plain("이름도 모르는 거리에서"))
        rows.append(orig(D)).append(plain("마요이나가라 아루이테타")).append(plain("헤매면서 걷고 있었어"))
        rows.append(orig("Never look back")).append(orig("Never again"))
        rows.append(orig("이 곡의 가사는 공식 가사집 기준: <a>#</a>"))
        rows.append("</tbody></table>")
        val m = Namuwiki.parse(article(rows.toString()), "X")
        assertEquals(listOf(A, B, C, D), m.pairs.map { it.orig })
        assertEquals("하나만 빛나고 있었어", m.pairs[1].ko)
        assertEquals("키미토 미아게타 요조라노 호시", m.pairs[0].pron)
        assertTrue("never a Korean song's plain lines", m.plain.isEmpty())
    }

    /** 花占い's layout: the whole lyric in one cell, three lines each (original with ruby, pronunciation, translation). */
    @Test
    fun oneCellWithRubyIsReadWithoutTheReadings() {
        val cell = StringBuilder()
        for ((o, k) in listOf(A to "너와 올려다본 밤하늘의 별", B to "하나만 빛나고 있었어", C to "이름도 모르는 거리에서", D to "헤매면서 걷고 있었어")) {
            val ruby = o.replaceFirst("君", "<ruby>君<rp>(</rp><rt>きみ</rt><rp>)</rp></ruby>").replaceFirst("名前", "<ruby>名前<rp>(</rp><rt>なまえ</rt><rp>)</rp></ruby>")
            cell.append(ruby).append("<br>발음 ").append(o.length).append("<br>").append(k).append(" <br><br>")
        }
        val table = "<table><tbody><tr><td><div><strong><span>X</span></strong></div></td></tr><tr><td style=\"background-color:#fff;\"><div><span style=\"color:#524415\">$cell</span></div></td></tr></tbody></table>"
        val m = Namuwiki.parse(article(table), "X")
        assertEquals(listOf(A, B, C, D), m.pairs.map { it.orig })
        assertEquals("하나만 빛나고 있었어", m.pairs[1].ko)
    }
}

package com.oneuibook.siren.next.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    /** b84 (user 12-12 "괴꽃 막줄은 아직도 번역 안붙음"): the last line, bare on the page's reading, takes the same line's translation. */
    @Test fun theLastRepeatTakesTheSameLinesTranslation() {
        val r = Lyrics(listOf(
            line(0, 2_000, "君が好きだと叫びたい"),
            line(2_000, 5_000, "思い出すのは君の歌"),
            line(5_200, 7_000, "夜を越えて会いに行く"),
            line(7_200, 10_000, "すぎてく日々には鈍感な君へ"),
            line(10_200, 12_000, "落ちてく過去は鮮明で"),
            line(12_200, 15_000, "すぎてく日々には鈍感な君へ"),
        ), synced = true)
        val o = Pairs.lay(r, page, wantKo = true)!!
        assertEquals("지나가는 날들에는 둔감한 너에게", o.lines[3].trans)
        assertNull("no page line for it", o.lines[4].trans)
        assertEquals("지나가는 날들에는 둔감한 너에게", o.lines.last().trans)
    }

    /**
     * b84 (user 12-12 "이건 번역출처에서 사비는 번역 안해서 이런건데, 수정안내" → option 1, Vaundy 花占い on yure.me): the page
     * translates the chorus once; its repeats (line-synced lyrics) take that translation, the same text whatever the
     * spaces and marks.
     */
    @Test fun anUntranslatedChorusRepeatTakesTheFirstOnesTranslation() {
        val page = listOf(
            PageLine("花占いで決めた", "꽃점으로 정했어"),
            PageLine("何年経っても妄想が", "몇 년이 지나도 망상이"),
            PageLine("止まらないのは", "멈추지 않는 건"),
            PageLine("君のせいだ", "너 때문이야"),
        )
        val r = Lyrics(listOf(
            Line(1_000, 0, "花占いで決めた"), Line(4_000, 0, "何年経っても妄想が"), Line(7_000, 0, "止まらないのは"),
            Line(10_000, 0, "君のせいだ"), Line(13_000, 0, "知らない言葉"), Line(16_000, 0, "何年経っても、妄想が！"),
        ), synced = true)
        val o = Pairs.lay(r, page, wantKo = true, keepMissing = Pairs.Keep.ALL)!!
        val last = o.lines.last { it.text.startsWith("何年") && it.startMs >= 16_000 }
        assertEquals("몇 년이 지나도 망상이", last.trans)
    }

    /** b84 (Vaundy replica): a synced line the page line only touches does not show its translation again. */
    @Test fun aLineThePageLineOnlyTouchesKeepsItsOwn() {
        val p = listOf(
            PageLine("けれども", "그렇지만"),
            PageLine("「嘘じゃない」と言う", "‘거짓이 아니야’라고 말해"),
            PageLine("彼の目に宿る I はtrue", "그의 눈에 깃든 I는 true"),
            PageLine("僕もそう", "나도 그래"),
        )
        val r = Lyrics(listOf(
            line(0, 1_000, "けれども"),
            line(1_000, 3_000, "「嘘じゃない」と言う"),
            line(3_000, 5_000, "彼の目に宿る I は"),
            line(5_000, 7_500, "true “That's the replica.”"),
            line(7_600, 9_000, "僕もそう"),
        ), synced = true)
        val o = Pairs.overlay(r, p, wantKo = true)!!
        assertEquals(o.lines.joinToString("\n") { it.text + " / " + it.trans }, 5, o.lines.size)
        assertEquals("그의 눈에 깃든 I는 true", o.lines[2].trans)
        assertNull(o.lines[3].trans)
    }

    /** b84 (user 12-12 "주석도 텍스트로 가져오네", 怪獣の花唄 "분명 이젠 네 꿈 속[6]"): footnote marks are taken off. */
    @Test fun footnoteMarksAreTakenOff() {
        val o = Pairs.ordered(listOf(PageLine("きっともう君の夢の中", "분명 이젠 네 꿈 속[6]"), PageLine("もっと騒げ怪獣の歌", "좀 더 떠들어[7] 괴수의 노래", "못토[주 2] 사와게")))
        assertEquals("분명 이젠 네 꿈 속", o[0].ko)
        assertEquals("좀 더 떠들어 괴수의 노래", o[1].ko)
        assertEquals("못토 사와게", o[1].pron)
    }

    /** b87 (user 12-12 風神 "여기도 주석 딸려옴"): a bare mark from any web page goes too; a star inside a Latin word stays. */
    @Test fun bareFootnoteMarksAreTakenOffToo() {
        assertEquals("가만히 지켜보는게 좋은 판단이라네", Pairs.noFootnotes("가만히 지켜보는게 좋은 판단*이라네"))
        assertEquals("하지만 심장이 말하길", Pairs.noFootnotes("하지만 심장이 말하길※"))
        assertEquals("바람에 휘감겨", Pairs.noFootnotes("바람에 휘감겨(주1)"))
        assertEquals("싹이 났다면 양분이라네", Pairs.noFootnotes("싹이 났다면** 양분이라네"))
        assertEquals("꿈 속", Pairs.noFootnotes("꿈 속¹"))
        assertEquals("what the f*ck", Pairs.noFootnotes("what the f*ck"))
        assertEquals("s**t happens", Pairs.noFootnotes("s**t happens"))
        val o = Pairs.ordered(listOf(PageLine("静観がキメの一手なんだって", "가만히 지켜보는게 좋은 판단*이라네", "세이칸가 키메노 잇테난닷테")))
        assertEquals("가만히 지켜보는게 좋은 판단이라네", o[0].ko)
        // (a page's own footnote line at its foot is not a lyric)
        assertTrue(Pairs.FOOTNOTE_LINE.containsMatchIn("* 판단: 원문은 '결정적인 한 수'"))
        assertTrue(Pairs.FOOTNOTE_LINE.containsMatchIn("※ 의역"))
        assertFalse(Pairs.FOOTNOTE_LINE.containsMatchIn("静観がキメの一手なんだって"))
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

    /** Vaundy 風神 as the b87 screenshots show it: Apple's word-synced lines, one short line each where the page has its own. */
    private val fujin = listOf(
        "誰よりも", "「救いたい」と悲劇を気取ってた", "面倒よりも", "それが砕いても、煮込んでも", "食べれない故に",
        "ぬくい痛みに", "報われていたい", "はず…", "ジリジリ", "頬つたって痛いよ", "芽吹いた", "ヒラヒラ", "喉元つたって",
        "でもね", "トクトク", "あたたかいね", "それが", "大脳の意思では",
    )

    private fun fujinApple() = Lyrics(fujin.mapIndexed { i, t -> line(i * 3_000L, i * 3_000L + 2_000, t) }, synced = true)

    /** A blog post in the usual way: each line, its sound, its meaning (the translations the screenshots show, the rest likely). */
    private fun fujinPage(orig: List<String> = fujin) = "<html><body><h2>Vaundy - 風神 가사 번역</h2>" + orig.zip(listOf(
        "다레요리모" to "누구보다도", "스쿠이타이토 히게키오 키돗테타" to "\"구하고 싶다\"며 비극을 연기했어",
        "멘도-요리모" to "번거롭다기 보단", "소레가 쿠다이테모 니콘데모" to "그것이 부숴도, 끓여도", "타베레나이 유에니" to "먹을 수 없었기 때문에",
        "누쿠이 이타미니" to "따스한 아픔에", "무쿠와레테 이타이" to "보답 받고 싶었을-", "하즈" to "-거야...",
        "지리지리" to "찌릿찌릿", "호오 츠탓테 이타이요" to "뺨을 따라 아파", "메부이타" to "싹이 텄어", "히라히라" to "나풀 나풀",
        "노도모토 츠탓테" to "목까지 타고", "데모네" to "하지만", "토쿠토쿠" to "콩닥콩닥", "아타타카이네" to "따뜻하네",
        "소레가" to "그것이", "다이노-노 이시데와" to "대뇌의 생각엔",
    )) { o, (pr, ko) -> "<p>$o</p><p>$pr</p><p>$ko</p>" }.joinToString("") + "<div>Share · 3</div></body></html>"

    /**
     * b87 (user 12-12 "누락", Vaundy 風神, Apple's lines with pepperminto.tistory.com's translation): 誰よりも, ジリジリ, トクトク
     * and 喉元つたって showed no translation while their neighbours had one. The page reader dropped those lines: a short
     * translation made only of syllables Japanese also gives (누구보다도, 찌릿찌릿, 콩닥콩닥, 목까지 타고) was taken for the
     * line's pronunciation. Now the line's own kana tell which Hangul line is the sound, and every Apple line has its
     * translation.
     */
    @Test fun fujinShortLinesKeepTheirTranslation() {
        val pairs = WebPage.pagePairs(fujinPage())
        assertEquals("every line of the page read", fujin, pairs.map { it.orig })
        assertEquals(PageLine("誰よりも", "누구보다도", "다레요리모"), pairs[0])
        val o = Pairs.lay(fujinApple(), pairs, wantKo = true)!!
        assertEquals("Apple's lines stay as they are", fujin, o.lines.map { it.text })
        assertEquals(listOf("누구보다도", "\"구하고 싶다\"며 비극을 연기했어", "번거롭다기 보단", "그것이 부숴도, 끓여도", "먹을 수 없었기 때문에",
            "따스한 아픔에", "보답 받고 싶었을-", "-거야...", "찌릿찌릿", "뺨을 따라 아파", "싹이 텄어", "나풀 나풀", "목까지 타고",
            "하지만", "콩닥콩닥", "따뜻하네", "그것이", "대뇌의 생각엔"), o.lines.map { it.trans })
    }

    /**
     * 2.8.2 (user 12-13 on b105, Vaundy NEO JAPAN, screenshots "여기 누락"): ディストピア stood bare between translated
     * lines. Its translation, 디스토피아, is the same word as its sound, so the page reader had dropped it as the line's
     * pronunciation. A line in katakana alone keeps it: on a page of translations, and where a page gives both lines.
     */
    @Test fun aLoanwordLineKeepsItsTranslation() {
        val neo = listOf("僕らは集うNEO JAPAN" to "우리들은 Neo Japan에 모여", "言いがかりも" to "누명을 써도", "ここなら大丈夫さ" to "여기라면 괜찮아",
            "ディストピア" to "디스토피아", "否 気づかぬが 仏、みな身につけるわ" to "아니, 모르고 있는 게 지복, 다들 몸에 익힐거야", "自動で" to "자동으로",
            "気にせず無能へ" to "신경쓰지말고 무능하게")
        val page = "<html><body>" + neo.joinToString("") { (o, ko) -> "<p>$o</p><p>$ko</p>" } + "</body></html>"
        val pairs = WebPage.pagePairs(page)
        assertEquals(neo.map { it.first }, pairs.map { it.orig })
        assertEquals(PageLine("ディストピア", "디스토피아"), pairs[3])
        // (a page that gives each line its sound and its meaning: the loanword's two lines are the same word)
        val both = "<html><body>" + listOf(Triple("言いがかりも", "이이가카리모", "누명을 써도"), Triple("ここなら大丈夫さ", "코코나라 다이죠-부사", "여기라면 괜찮아"),
            Triple("ディストピア", "디스토피아", "디스토피아"), Triple("自動で", "지도-데", "자동으로"), Triple("気にせず無能へ", "키니세즈 무노-에", "신경쓰지말고 무능하게"))
            .joinToString("") { (o, pr, ko) -> "<p>$o</p><p>$pr</p><p>$ko</p>" } + "</body></html>"
        val p2 = WebPage.pagePairs(both)
        assertEquals("the loanword's line is not left out", 5, p2.size)
        assertEquals("디스토피아", p2[2].ko)
        assertTrue(WebPage.isLoanword("ディストピア") && WebPage.isLoanword("ネオ・ジャパン!") && !WebPage.isLoanword("ジリジリと") && !WebPage.isLoanword("NEO JAPAN") && !WebPage.isLoanword("ア"))
    }

    /** b87: a page of the lines' sounds only still gives nothing (the sound is never shown as a translation). */
    @Test fun aPageOfSoundsOnlyStillGivesNothing() {
        val sounds = "<html><body>" + listOf("誰よりも" to "다레요리모", "ジリジリ" to "지리지리", "トクトク" to "토쿠토쿠", "あたたかいね" to "아타타카이네",
            "でもね" to "데모네").joinToString("") { (o, pr) -> "<p>$o</p><p>$pr</p>" } + "</body></html>"
        assertTrue(WebPage.pagePairs(sounds).isEmpty())
    }

    /**
     * b87: the page writes a line otherwise than Apple ("じりじり" for "ジリジリ", "ドクドク" for "トクトク"): katakana are read
     * as hiragana, and a page line still not found between two found ones goes on the bare Apple line between them.
     */
    @Test fun fujinLinesWrittenOtherwiseStillTakeTheirTranslation() {
        val orig = fujin.map { when (it) { "ジリジリ" -> "じりじり"; "トクトク" -> "ドクドク"; else -> it } }
        val o = Pairs.lay(fujinApple(), WebPage.pagePairs(fujinPage(orig)), wantKo = true)!!
        assertEquals(fujin, o.lines.map { it.text })
        assertEquals("찌릿찌릿", o.lines[8].trans)
        assertEquals("콩닥콩닥", o.lines[14].trans)
        assertTrue("no line left bare", o.lines.all { !it.trans.isNullOrEmpty() })
    }

    /** b87: a bare synced line is only filled when as many page lines are missing there (never a guess between two). */
    @Test fun aMissingPageLineNeedsItsOwnBareLine() {
        val r = Lyrics(listOf(
            line(0, 2_000, "君が好きだと叫びたい"),
            line(2_000, 3_000, "ララ"),
            line(3_000, 4_000, "ルル"),
            line(5_200, 7_000, "夜を越えて会いに行く"),
            line(7_200, 9_000, "すぎてく日々には鈍感な君へ"),
        ), synced = true)
        val page = listOf(
            PageLine("君が好きだと叫びたい", "너를 좋아한다고 외치고 싶어"),
            PageLine("ナナ", "나나"),
            PageLine("夜を越えて会いに行く", "밤을 넘어 만나러 가"),
            PageLine("すぎてく日々には鈍感な君へ", "지나가는 날들에는 둔감한 너에게"),
        )
        val o = Pairs.overlay(r, page, wantKo = true)!!
        assertNull(o.lines[1].trans)
        assertNull(o.lines[2].trans)
    }

    /**
     * b92 (user 12-12 "맨막줄 잘림", 風神): the last line "はず…だから" had no translation. The blog's own Korean text right
     * after it (공감, 구독하기, 출처 …) made three Hangul lines in a row, and the reader dropped such a line whole.
     */
    @Test fun fujinLastLineKeepsItsTranslationBeforeThePagesOwnText() {
        val end = listOf("誰よりも", "「救いたい」と悲劇を気取ってた", "ぬくい痛みに", "救われていた", "はず…だから")
        val ko = listOf("누구보다도", "\"구하고 싶다\"며 비극을 연기했어", "따스한 아픔에", "구원받고 있었을-", "-거야... 그러니까")
        val pr = listOf("다레요리모", "스쿠이타이토 히게키오 키돗테타", "누쿠이 이타미니", "스쿠와레테이타", "하즈 다카라")
        val apple = Lyrics(end.mapIndexed { i, t -> line(i * 3_000L, i * 3_000L + 2_000, t) }, synced = true)
        val foot = "<p>공감</p><p>구독하기</p><p>저작자표시</p><p>출처: 직접 번역</p><p>#Vaundy #풍신</p></body></html>"
        val withSound = "<html><body>" + end.indices.joinToString("") { "<p>${end[it]}</p><p>${pr[it]}</p><p>${ko[it]}</p>" } + foot
        val meaningOnly = "<html><body>" + end.indices.joinToString("") { "<p>${end[it]}</p><p>${ko[it]}</p>" } + foot
        for (page in listOf(withSound, meaningOnly)) {
            val pairs = WebPage.pagePairs(page)
            assertEquals(end, pairs.map { it.orig })
            assertEquals("-거야... 그러니까", pairs.last().ko)
            val o = Pairs.lay(apple, pairs, wantKo = true)!!
            assertEquals(ko, o.lines.map { it.trans })
        }
    }
}

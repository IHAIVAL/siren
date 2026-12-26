package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.nio.file.Files
import java.util.concurrent.Executors

/** Lyrics linked by hand (b32 item 8; old LyricsPick / LyricsPin / LyricsSearch rules). */
@RunWith(RobolectricTestRunner::class)
class LyricsLinkTest {
    private val t = Track(TrackId("spotify:x1"), "いばら", "Ado", "album", 200_000)
    private val jp = listOf("君の声が聞こえる", "夜の空に星が降る", "遠い街の灯りを見て", "明日もきっと歌うから")
    private val ko = listOf("너의 목소리가 들려", "밤하늘에 별이 내려", "먼 도시의 불빛을 보며", "내일도 분명 노래할 테니")
    private fun synced(src: String, first: Long = 10_000) =
        Lyrics(jp.mapIndexed { i, s -> Line(first + i * 5000L, first + i * 5000L + 4000, s) }, true, src, 200_000)
    private val pasted = jp.indices.joinToString("\n") { jp[it] + "\n" + ko[it] }

    private class P(override val id: String, override val name: String, val cands: List<LyricsCand>, val lyrics: Lyrics?) : SyncProvider {
        override fun lookup(q: LyricsQuery, wantKorean: Boolean): Lyrics? = null
        override fun candidates(keyword: String, q: LyricsQuery?) = cands
        override fun load(c: LyricsCand, wantKorean: Boolean) = lyrics
    }

    private val candB = LyricsCand("b", "7", "いばら", "Ado", 200_000, true)
    /** A candidate of another song's lines. */
    private val candC = LyricsCand("c", "8", "いばら", "Ado", 200_000, true)
    private val strange = listOf("全然違う歌の一行目です", "知らない言葉が並ぶ二行目", "どこにもない三行目の歌詞", "最後に来る四行目の言葉")
    private val others = Lyrics(strange.mapIndexed { i, s -> Line(3_000 + i * 5000L, 3_000 + i * 5000L + 4000, s) }, true, "C", 200_000)
    private val changed = ArrayList<Track>()

    private val fills = ArrayList<Lyrics>()

    private fun rig(auto: Lyrics? = synced("Auto"), pins: LyricsPins = LyricsPins(Files.createTempDirectory("pins").toFile()),
                    http: LyricsHttp = LyricsHttp { _, _, _ -> null }, kept: Lyrics? = null, fillAuto: (Lyrics) -> Lyrics? = { null }): Pair<LyricsLink, LyricsPins> {
        val link = LyricsLink(pins, listOf(P("a", "A", emptyList(), null), P("b", "B", listOf(candB), synced("B", first = 12_000)), P("c", "C", listOf(candC), others)),
            Namuwiki(http, null), Genius(http), http, Executors.newFixedThreadPool(2), auto = { auto }, wantKo = { true }, changed = { changed += it },
            fillAuto = { _, base, _ -> fills += base; fillAuto(base) }, kept = { kept })
        return link to pins
    }

    /**
     * 0.0.9 feedback 7 ("싱크만 직접 연결하면 번역이 사라짐"; 0.20.0's syncedLyricsPickedByHandKeepTheAutomaticTranslation):
     * synced lyrics picked by hand with the translation left on automatic still get the automatic translation, on the
     * picked timing; asked once, then kept with the pick. A translation picked by hand is not filled over.
     */
    @Test
    fun syncedLyricsPickedByHandKeepTheAutomaticTranslation() {
        val (link, pins) = rig(fillAuto = { base -> base.copy(source = "Web · " + base.source, lines = base.lines.mapIndexed { i, l -> l.copy(trans = ko[i]) }) })
        assertEquals(LyricsLink.Outcome.OK, link.linkCandidate(t, candB, synced("Auto")))
        val l = (link.shown(t) as LyricsFor.Found).lyrics
        assertEquals("the picked timing", 12_000L, l.lines.first().startMs)
        assertEquals("the translation still filled in", ko, l.lines.map { it.trans })
        assertEquals("asked on the picked lyrics", listOf(12_000L), fills.map { it.lines.first().startMs })
        assertEquals("still a pick of the synced lyrics only", "B · いばら" to null, link.picked(t))
        // kept: shown again without asking again
        assertEquals(ko, (link.shown(t) as LyricsFor.Found).lyrics.lines.map { it.trans })
        assertEquals(1, fills.size)
        // the translation picked by hand wins and nothing is filled over it
        fills.clear()
        val (hand, _) = rig(fillAuto = { error("not asked") })
        hand.linkText(t, pasted, synced("Auto"))
        hand.linkCandidate(t, candB, synced("Auto"))
        assertEquals(ko, (hand.shown(t) as LyricsFor.Found).lyrics.lines.map { it.trans })
        assertTrue(fills.isEmpty())
    }

    private fun shown(pins: LyricsPins) = (pins.shown(t.id.value) as? LyricsFor.Found)?.lyrics

    @Test
    fun aCandidateBecomesTheSongsLyrics() {
        val (link, pins) = rig()
        assertNull(pins.shown(t.id.value))
        assertEquals(LyricsLink.Outcome.OK, link.linkCandidate(t, candB, synced("Auto")))
        assertEquals("B", shown(pins)?.source)
        assertEquals(12_000L, shown(pins)?.lines?.first()?.startMs)
        assertEquals(listOf(t), changed)
        assertEquals("B · いばら" to null, link.picked(t))
    }

    @Test
    fun pastedLinesGoOnTheSyncedLyricsAndStayWhenTheSyncIsPickedAfterwards() {
        val (link, pins) = rig()
        assertEquals(LyricsLink.Outcome.OK, link.linkText(t, pasted, synced("Auto")))
        var l = shown(pins)!!
        assertTrue(l.synced)
        assertEquals(ko, l.lines.map { it.trans })
        assertEquals(10_000L, l.lines.first().startMs)
        assertEquals(null to "Pasted", link.picked(t))
        // (user 12-02 "둘 다 설정 가능하게": the synced lyrics picked afterwards keep the pasted translation)
        assertEquals(LyricsLink.Outcome.OK, link.linkCandidate(t, candB, l))
        l = shown(pins)!!
        assertEquals(12_000L, l.lines.first().startMs)
        assertEquals(ko, l.lines.map { it.trans })
        assertEquals("B · いばら" to "Pasted", link.picked(t))
    }

    @Test
    fun eachPartGoesBackToAutomaticOnItsOwn() {
        val (link, pins) = rig()
        link.linkText(t, pasted, synced("Auto"))
        link.linkCandidate(t, candB, shown(pins))
        link.fillToAutomatic(t)
        assertEquals(12_000L, shown(pins)!!.lines.first().startMs)
        assertTrue(shown(pins)!!.lines.all { it.trans == null })
        assertEquals("B · いばら" to null, link.picked(t))

        link.linkText(t, pasted, shown(pins))
        assertEquals("B · いばら" to "Pasted", link.picked(t))
        link.syncToAutomatic(t)
        assertEquals(10_000L, shown(pins)!!.lines.first().startMs)   // the automatic lookup's timing
        assertEquals(ko, shown(pins)!!.lines.map { it.trans })
        assertEquals(null to "Pasted", link.picked(t))
    }

    @Test
    fun noLyricsAndBackToAutomatic() {
        val (link, pins) = rig()
        link.noLyrics(t)
        assertEquals(LyricsFor.None, pins.shown(t.id.value))
        assertTrue(link.pinned(t))
        link.backToAutomatic(t)
        assertNull(pins.shown(t.id.value))
        assertFalse(link.pinned(t))
    }

    @Test
    fun anotherSongsLinesDoNotReplaceTheSyncPickedByHand() {
        val (link, pins) = rig()
        link.linkCandidate(t, candB, null)
        val other = (1..5).joinToString("\n") { "completely different line number $it\n전혀 다른 줄 $it" }
        // (b106: said as lines that don't fit, the synced lyrics picked by hand kept)
        assertEquals(LyricsLink.Outcome.NO_FIT, link.linkText(t, other, shown(pins)))
        assertEquals("B", shown(pins)?.source)
    }

    private fun namuArticle(lines: List<String>, trans: List<String>) =
        "<html><head><title>chase - 나무위키</title></head><body>작사 batta<h2>1. 개요</h2><p>batta의 노래</p>" +
            "<h2>2. 가사</h2><details><summary>[ 가사 보기 ]</summary>" +
            lines.indices.joinToString("") { lines[it] + "<br>발음 " + it + "<br>" + trans[it] + "<br>" } +
            "</details><h2>3. 여담</h2></body></html>"

    /**
     * b106 (user 12-13 "나무위키 가사 있는데 못불러옴", batta "chase"): Siren's own browser showed the Namuwiki article
     * with its lyrics and "이 가사 연결" said it could not load them; the app's own request for the article got nothing
     * (namu.wiki refuses requests it takes for a bot). The page on screen is read then, and each step is kept for the
     * self test.
     */
    @Test
    fun theNamuwikiPageOnScreenIsReadWhenTheAppsOwnRequestGetsNothing() {
        val (link, pins) = rig()
        val url = "https://namu.wiki/w/chase(batta)"
        LyricsLink.HandTrace.clear()
        assertEquals("the app's own request gets nothing", LyricsLink.Outcome.NOTHING, link.linkAddress(t, url, synced("Auto")))
        assertTrue(LyricsLink.HandTrace.last, LyricsLink.HandTrace.last.contains("HTTP 404"))
        assertTrue(LyricsLink.HandTrace.last.endsWith("outcome: NOTHING"))
        assertNull(pins.shown(t.id.value))
        // the page on screen: laid on the synced lyrics shown, the timing kept
        assertEquals(LyricsLink.Outcome.OK, link.linkUrl(t, url, synced("Auto"), namuArticle(jp, ko)))
        val l = shown(pins)!!
        assertTrue(l.synced)
        assertEquals(10_000L, l.lines.first().startMs)
        assertEquals(ko, l.lines.map { it.trans })
        val trace = LyricsLink.HandTrace.last
        assertTrue(trace, trace.contains("read from the page on screen"))
        assertTrue(trace, trace.contains("4 translated lines"))
        assertTrue(trace, trace.contains("the lyrics shown: Auto, 4 lines → laid on, 4 translated"))
        assertTrue(trace, trace.endsWith("outcome: OK"))
        // a bot check on screen is never read as lyrics
        assertEquals(LyricsLink.Outcome.NOTHING, link.linkUrl(t, url, synced("Auto"), "<html><head><title>Just a moment...</title></head><body>x</body></html>"))
        assertTrue(LyricsLink.HandTrace.last.contains("bot check"))
    }

    /**
     * b106 (user 12-13 "번역가사 붙이면 싱크 날아가는 경우도 있음", chase again): a page whose lines don't fit the synced
     * lyrics shown replaced them with its own lines without timing. Now the synced lyrics stay and it is said; a song
     * that shows no synced lyrics still gets the page's lines as they are.
     */
    @Test
    fun aPageThatDoesNotFitTheSyncedLyricsShownLeavesTheTimingAlone() {
        val other = listOf("全然違う歌の一行目です", "知らない言葉が並ぶ二行目", "どこにもない三行目の歌詞", "最後に来る四行目の言葉")
        val (link, pins) = rig(auto = null)
        val url = "https://namu.wiki/w/chase(batta)"
        assertEquals(LyricsLink.Outcome.NO_FIT, link.linkUrl(t, url, synced("Auto"), namuArticle(other, ko)))
        assertNull("nothing saved over the synced lyrics", pins.shown(t.id.value))
        val trace = LyricsLink.HandTrace.last
        assertTrue(trace, trace.contains("the lyrics shown: Auto, 4 lines → the page's lines don't match them"))
        assertTrue(trace, trace.contains("refused: they would replace the synced lyrics shown with lines without timing"))
        assertTrue(trace, trace.endsWith("outcome: NO_FIT"))
        // no synced lyrics shown: the page's lines, without timing
        assertEquals(LyricsLink.Outcome.OK, link.linkUrl(t, url, Lyrics(jp.map { Line(-1, 0, it) }, false, "Plain", 0), namuArticle(other, ko)))
        assertFalse(shown(pins)!!.synced)
        assertEquals(other, shown(pins)!!.lines.map { it.text })
        assertTrue(LyricsLink.HandTrace.last.contains("saved without timing"))
    }

    private val namuUrl = "https://namu.wiki/w/x"

    /**
     * Audit 12-25 LYRICSUI-3: a page linked by hand was thrown away when only the timing was changed and the page could not be
     * read at that moment (always so for one only the browser gets), and the sheet said it had worked.
     */
    @Test
    fun aPageThatCannotBeReadNowStaysWhenTheTimingIsPicked() {
        val (link, pins) = rig()
        assertEquals(LyricsLink.Outcome.OK, link.linkUrl(t, namuUrl, synced("Auto"), namuArticle(jp, ko)))
        // its lines as they are shown go on the new timing
        assertEquals(LyricsLink.Outcome.OK, link.linkCandidate(t, candB, shown(pins)))
        assertEquals("B · いばら" to "Namuwiki · x", link.picked(t))
        assertEquals(12_000L, shown(pins)!!.lines.first().startMs)
        assertEquals(ko, shown(pins)!!.lines.map { it.trans })
        // they do not match these, and the page cannot be asked: nothing is changed, and it is said
        val was = pins.dir.listFiles()!!.single().readText()
        assertEquals(LyricsLink.Outcome.NOTHING, link.linkCandidate(t, candC, shown(pins)))
        assertEquals(was, pins.dir.listFiles()!!.single().readText())
        // read, and its lines are not these: the timing picked is what counts, as before
        val (read, readPins) = rig(pins = pins, http = { _, _, _ -> namuArticle(jp, ko) })
        assertEquals(LyricsLink.Outcome.OK, read.linkCandidate(t, candC, shown(pins)))
        assertEquals("C · いばら" to null, read.picked(t))
        assertEquals(strange, shown(readPins)!!.lines.map { it.text })
    }

    @Test
    fun aPageThatCannotBeReadNowStaysWhenTheTimingGoesBackToAutomatic() {
        val (link, pins) = rig()
        link.linkUrl(t, namuUrl, synced("Auto"), namuArticle(jp, ko))
        link.linkCandidate(t, candB, shown(pins))
        val was = pins.dir.listFiles()!!.single().readText()
        // no network: the automatic lyrics are not to be had either
        val away = rig(auto = null, pins = pins).first.syncToAutomatic(t)
        assertEquals("the link as it was", listOf(was), pins.dir.listFiles()!!.map { it.readText() })
        assertEquals(LyricsLink.Outcome.NOTHING, away)
        // the automatic lyrics are another song's lines
        assertEquals(LyricsLink.Outcome.NOTHING, rig(auto = others, pins = pins).first.syncToAutomatic(t))
        assertEquals(LyricsLink.Outcome.NO_FIT, rig(auto = others, pins = pins, http = { _, _, _ -> namuArticle(jp, ko) }).first.syncToAutomatic(t))
        assertEquals(listOf(was), pins.dir.listFiles()!!.map { it.readText() })
        assertEquals(LyricsLink.Outcome.OK, link.syncToAutomatic(t))
        assertEquals(null to "Namuwiki · x", link.picked(t))
        assertEquals(10_000L, shown(pins)!!.lines.first().startMs)
        assertEquals(ko, shown(pins)!!.lines.map { it.trans })
    }

    /**
     * Audit 12-25 LYRICSUI-7: a song opened from the list of those without a translation is not on the player, so the sheet
     * gives no lyrics it shows; a page that did not fit its synced lyrics took their place without timing.
     */
    @Test
    fun aPageThatDoesNotFitLeavesTheTimingOfASongNotOnThePlayerAlone() {
        for ((auto, kept) in listOf(synced("Auto") to null, null to synced("Kept"))) {
            val (link, pins) = rig(auto = auto, kept = kept)
            assertEquals(LyricsLink.Outcome.NO_FIT, link.linkUrl(t, namuUrl, null, namuArticle(strange, ko)))
            assertNull(pins.shown(t.id.value))
            assertEquals(LyricsLink.Outcome.OK, link.linkUrl(t, namuUrl, null, namuArticle(jp, ko)))
            assertEquals(10_000L, shown(pins)!!.lines.first().startMs)
            assertEquals(ko, shown(pins)!!.lines.map { it.trans })
        }
        // "no lyrics for this song" was picked, as the ones found are another's: the page's lines are shown as they are
        val (link, pins) = rig()
        link.noLyrics(t)
        assertEquals(LyricsLink.Outcome.OK, link.linkUrl(t, namuUrl, null, namuArticle(strange, ko)))
        assertEquals(strange, shown(pins)!!.lines.map { it.text })
    }

    /** The song of 12-24, a line of one word in it, as Apple times it. */
    private val konoJp = listOf("この") + jp
    private val konoSync = Lyrics(konoJp.mapIndexed { i, s -> Line(12_000 + i * 5000L, 12_000 + i * 5000L + 4000, s) }, true, "B", 200_000)
    private val article = "<html><head><title>x - 나무위키</title></head><body><h2>1. 개요</h2><p>노래</p><h2>2. 가사</h2>" +
        (listOf(listOf("この", "코노", "이")) + jp.indices.map { listOf(jp[it], "발음 $it", ko[it]) }).joinToString("") { l -> l.joinToString("") { "<p>$it</p>" } } + "</body></html>"
    /** Those lyrics as 3.15.0 put them together: 이 thrown away, 코노 in its place. */
    private val konoOld = konoSync.copy(source = "Namuwiki · B", lines = konoSync.lines.mapIndexed { i, l ->
        if (i == 0) l.copy(trans = "코노") else l.copy(trans = ko[i - 1], pron = "발음 ${i - 1}") })

    /** A link made in 3.15.0: no rule in its file. */
    private fun oldPin(e: LyricsPins.Entry): LyricsPins {
        val pins = LyricsPins(Files.createTempDirectory("pins").toFile())
        pins.write(t.id.value, e)
        val f = pins.dir.listFiles()!!.single()
        f.writeText(f.readText().also { assertTrue(it, "\"r\":5," in it) }.replace("\"r\":5,", ""))
        return pins
    }
    private fun caption(l: LyricsFor?) = (l as LyricsFor.Found).lyrics.lines.first().let { it.trans to it.pron }

    /** User 12-24 "코인노래방도 아니고 왜 코노거려": their song was linked by hand, so its lyrics were kept as laid before the fix. */
    @Test
    fun a3ALinkMadeBeforeTheRuleIsLaidAgainOnce() {
        val picked = LyricsPins.Fill("namu", "イデア", "Namuwiki")
        for (e in listOf(
            LyricsPins.Entry("namu", "イデア", t.title, t.artist, 200_000, konoOld, candB, konoSync, picked),
            // the page on the automatic lookup's timing
            LyricsPins.Entry("namu", "イデア", t.title, t.artist, 200_000, konoOld, null, null, picked))) {
            var read = 0
            val http = LyricsHttp { _, _, _ -> read++; article }
            val pins = oldPin(e)
            val link = rig(pins = pins, http = http).first
            assertEquals("이" to "코노", caption(link.shown(t)))
            assertEquals("what was picked stays picked", (if (e.sync != null) "B · いばら" else null) to "Namuwiki · イデア", link.picked(t))
            assertEquals(ko, (link.shown(t) as LyricsFor.Found).lyrics.lines.drop(1).map { it.trans })
            assertEquals("the timing too", konoSync.lines.map { it.startMs }, (link.shown(t) as LyricsFor.Found).lyrics.lines.map { it.startMs })
            // the next run of the app: kept, the page not read again
            assertEquals("이" to "코노", caption(rig(pins = pins, http = http).first.shown(t)))
            assertEquals(1, read)
        }
    }

    @Test
    fun a3ALinkWithTheTranslationOnAutomaticIsFilledAgainOnce() {
        val fresh = konoOld.copy(lines = konoOld.lines.mapIndexed { i, l -> if (i == 0) l.copy(trans = "이", pron = "코노") else l })
        val pins = oldPin(LyricsPins.Entry("b", "7", t.title, t.artist, 200_000, konoOld, candB, konoSync, null))
        val link = rig(pins = pins, fillAuto = { fresh }).first
        assertEquals("이" to "코노", caption(link.shown(t)))
        assertEquals("on the synced lyrics as picked", listOf(konoSync), fills)
        assertEquals("B · いばら" to null, link.picked(t))
        assertEquals("이" to "코노", caption(rig(pins = pins, fillAuto = { error("not asked") }).first.shown(t)))
        // synced lyrics picked alone, nothing of a page's on them: nothing to lay again
        fills.clear()
        val own = konoSync.copy(lines = konoSync.lines.map { it.copy(trans = "제 번역") })
        assertEquals("제 번역" to null, caption(rig(pins = oldPin(LyricsPins.Entry("b", "7", t.title, t.artist, 200_000, own, candB, own, null))).first.shown(t)))
        assertTrue(fills.isEmpty())
    }

    @Test
    fun a3APageThatCannotBeReadLeavesTheLinkAsItIsForTheNextRun() {
        val pins = oldPin(LyricsPins.Entry("namu", "イデア", t.title, t.artist, 200_000, konoOld, candB, konoSync, LyricsPins.Fill("namu", "イデア", "Namuwiki")))
        var asked = 0
        val link = rig(pins = pins, http = { _, _, _ -> asked++; null }).first
        assertEquals("코노" to null, caption(link.shown(t)))
        val once = asked
        assertEquals("코노" to null, caption(link.shown(t)))
        assertEquals("once while the app runs", once, asked)
        assertTrue(pins.read(t.id.value)!!.laidBefore)
        assertEquals("이" to "코노", caption(rig(pins = pins, http = { _, _, _ -> article }).first.shown(t)))
    }

    @Test
    fun a3APageWhoseLinesFitNoMoreLeavesTheLinkAsItIs() {
        val pins = oldPin(LyricsPins.Entry("namu", "イデア", t.title, t.artist, 200_000, konoOld, candB, konoSync, LyricsPins.Fill("namu", "イデア", "Namuwiki")))
        val other = listOf("全然違う歌の一行目です", "知らない言葉が並ぶ二行目", "どこにもない三行目の歌詞", "最後に来る四行目の言葉")
        assertEquals("코노" to null, caption(rig(pins = pins, http = { _, _, _ -> namuArticle(other, ko) }).first.shown(t)))
        assertFalse("not read again", pins.read(t.id.value)!!.laidBefore)
    }

    /** b106: the browser's page as evaluateJavascript gives it (a JSON string), read as the page's HTML. */
    @Test
    fun theBrowsersAnswerIsReadAsThePagesHtml() {
        val d = com.oneuibook.siren.next.browse.LyricsBrowser::decodeJsString
        assertEquals("<html><p class=\"a\">君の声\n</p></html>", d("\"<html><p class=\\\"a\\\">\\u541b\\u306e\\u58f0\\n</p></html>\""))
        assertNull(d("null"))
        assertNull(d(null))
        assertNull(d("\"\""))
        assertNull("too long", d("\"" + "a".repeat(com.oneuibook.siren.next.browse.LyricsBrowser.PAGE_MAX) + "\""))
    }

    @Test
    fun pastedTextWithoutSyncedLyricsIsShownUnsynced() {
        val (link, pins) = rig(auto = null)
        assertEquals(LyricsLink.Outcome.OK, link.linkText(t, pasted, null))
        val l = shown(pins)!!
        assertFalse(l.synced)
        assertEquals(jp, l.lines.map { it.text })
        assertEquals(ko, l.lines.map { it.trans })
    }

    @Test
    fun pastedShapes() {
        val three = jp.indices.joinToString("\n") { jp[it] + "\n발음 줄 $it\n" + ko[it] }
        val m = LyricsLink.parsePasted(three)
        assertEquals(4, m.pairs.size)
        assertEquals("발음 줄 0", m.pairs[0].pron)
        assertEquals(ko[0], m.pairs[0].ko)
        val plain = LyricsLink.parsePasted("첫 줄\n둘째 줄\n셋째 줄\n넷째 줄")
        assertTrue(plain.pairs.isEmpty())
        assertEquals(4, plain.plain.size)
    }

    @Test
    fun candidatesAreRankedAsTheOldSearch() {
        val (link, _) = rig()
        val same = LyricsCand("b", "1", "いばら", "Ado", 201_000, true)
        val plain = LyricsCand("a", "2", "いばら", "Ado", 200_000, false)
        val longer = LyricsCand("a", "3", "いばら", "Ado", 260_000, true)
        val otherArtist = LyricsCand("a", "4", "いばら", "Someone", 200_000, true)
        val live = LyricsCand("a", "5", "いばら (Live)", "Ado", 200_000, true)
        assertEquals(listOf("1", "3", "2", "5", "4").take(2), link.rank(t, listOf(otherArtist, plain, longer, same, live)).map { it.id }.take(2))
        assertEquals(1, LyricsLink.score("いばら", "Ado", 200_000, same))
        assertEquals(150, LyricsLink.score("いばら", "Ado", 200_000, plain))
        assertEquals(400, LyricsLink.score("いばら", "Ado", 200_000, otherArtist))
        // ties: the providers' order (a before b)
        val a = LyricsCand("a", "x", "いばら", "Ado", 200_000, true); val b = LyricsCand("b", "y", "いばら", "Ado", 200_000, true)
        assertEquals(listOf("x", "y"), link.rank(t, listOf(b, a)).map { it.id })
    }

    @Test
    fun addresses() {
        assertEquals("いばら(Ado)", LyricsLink.namuDocOf("https://namu.wiki/w/%E3%81%84%E3%81%B0%E3%82%89(Ado)"))
        assertNull(LyricsLink.namuDocOf("http://namu.wiki/w/x"))
        assertNull(LyricsLink.namuDocOf("https://example.com/w/x"))
        assertTrue(LyricsLink.isGenius("https://genius.com/Ado-ibara-lyrics"))
        assertFalse(LyricsLink.isGenius("https://genius.com.evil.example/x"))
        val (link, _) = rig()
        assertEquals(LyricsLink.Outcome.UNSUPPORTED, link.linkAddress(t, "https://www.google.com/search?q=abc", null))   // (a search page is not a page of lyrics)
    }

    /**
     * (b42 feedback 15, old LyricsPick.linkUrl) a YouTube video's address: its captions become the song's synced lyrics;
     * a video without captions is read from its picture, which needs the song's synced lyrics to put the lines on.
     */
    @Test
    fun aYouTubeVideoGivesItsCaptionsOrIsRead() {
        val (link, pins) = rig()
        val asked = ArrayList<String>()
        val read = ArrayList<String>()
        link.captions = { _, v -> asked += v; if (v == "withCaps") synced("YouTube", first = 11_000) else null }
        link.readVideo = { _, v -> read += v }
        assertEquals("abc", YouTube.videoIdOf("https://www.youtube.com/watch?v=abc"))
        assertEquals("abc", YouTube.videoIdOf("https://youtu.be/abc?si=x"))
        assertEquals("abc", YouTube.videoIdOf("https://m.youtube.com/shorts/abc"))
        assertNull(YouTube.videoIdOf("https://www.youtube.com/results?search_query=abc"))
        assertNull(YouTube.videoIdOf("https://youtube.com.evil.example/watch?v=abc"))
        // no captions and nothing to put the picture's lines on: nothing is linked, nothing is read
        assertEquals(LyricsLink.Outcome.NOTHING, link.linkAddress(t, "https://www.youtube.com/watch?v=noCaps", null))
        assertEquals(LyricsLink.Outcome.NOTHING, link.linkAddress(t, "https://www.youtube.com/watch?v=noCaps", Lyrics(jp.map { Line(0, 0, it) }, false, "Plain", 0)))
        assertTrue(read.isEmpty())
        assertNull(pins.shown(t.id.value))
        // no captions, synced lyrics there: the video is read; the song's lyrics stay until the reading ends
        assertEquals(LyricsLink.Outcome.READING, link.linkAddress(t, "https://youtu.be/noCaps", synced("Auto")))
        assertEquals(listOf("noCaps"), read)
        assertNull(pins.shown(t.id.value))
        // (0.0.8, Ally's check of a reading that ended on nothing usable: lyrics with their own translation took no
        // video lines and it was said at once. 0.0.15 OCR O2: a video asked for by hand is read over a translation too,
        // which its lines replace when they line up; nothing to put them on is still said at once, above)
        val translated = synced("Auto").let { l -> l.copy(lines = l.lines.map { it.copy(trans = "번역") }) }
        assertEquals(LyricsLink.Outcome.READING, link.linkAddress(t, "https://youtu.be/noCaps", translated))
        assertEquals(listOf("noCaps", "noCaps"), read)
        // captions: the song's lyrics, kept for the song
        assertEquals(LyricsLink.Outcome.OK, link.linkAddress(t, "https://www.youtube.com/watch?v=withCaps", synced("Auto")))
        assertEquals("YouTube", shown(pins)?.source)
        assertEquals(11_000L, shown(pins)?.lines?.first()?.startMs)
        assertEquals(listOf("noCaps", "noCaps", "noCaps", "noCaps", "withCaps"), asked)
        assertEquals(listOf("noCaps", "noCaps"), read)
    }
}

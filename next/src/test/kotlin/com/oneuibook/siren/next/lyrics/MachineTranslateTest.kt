package com.oneuibook.siren.next.lyrics

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.nio.file.Files

/** Lyrics machine translation (old LyricsTranslate, LocalTranslate, LyricsTransMemory; old LyricsL1Test cases). */
@RunWith(RobolectricTestRunner::class)
class MachineTranslateTest {
    private val mt = MachineTranslate

    @Before fun memory() { TransMemory.file = Files.createTempDirectory("tm").toFile().resolve(TransMemory.FILE); TransMemory.reload() }
    @After fun noMemory() { TransMemory.file = null; TransMemory.reload() }

    @Test fun lineLanguageIsJudgedPerLine() {
        assertEquals("ja", mt.lineLang("つくった歌の一行目", "en"))
        assertEquals("ja", mt.lineLang("世界", "ja"))
        assertEquals("zh", mt.lineLang("世界", "zh"))
        assertEquals("zh", mt.lineLang("世界", "en"))
        assertEquals("en", mt.lineLang("Made up line in English", "ja"))
        assertEquals("ko", mt.lineLang("만든 노래 first line", "ja"))
        assertEquals("ja", mt.lineLang("♪ ~ !!", "ja"))
        assertEquals("ja", mt.lineLang("Made up 世界", "ja"))
    }

    @Test fun mixedLyricsAreTranslatedInGroupsAndKeepTheirOrder() {
        val lines = listOf("つくった歌の一行目", "Made up line in English", "世界の二行目", "만든 노래", "♪♪", "Another made up line")
        val calls = ArrayList<String>()
        val fake = LineTranslator { texts, from, to -> calls.add("$from>$to:${texts.size}"); texts.map { "[$from]$it" } }
        val out = mt.byLine(lines, "ja", "ko", fake)
        assertEquals(listOf("ja>ko:3", "en>ko:2"), calls)
        assertEquals(listOf("[ja]つくった歌の一行目", "[en]Made up line in English", "[ja]世界の二行目", null, "[ja]♪♪", "[en]Another made up line"), out)
    }

    @Test fun oneFailedGroupKeepsTheOthers() {
        val lines = listOf("つくった歌の一行目", "Made up line in English")
        val fake = LineTranslator { texts, from, _ -> if (from == "en") throw IllegalStateException("no model") else texts.map { "x$it" } }
        assertEquals(listOf("xつくった歌の一行目", null), mt.byLine(lines, "ja", "ko", fake))
        val short = LineTranslator { _, _, _ -> emptyList() }
        assertEquals("a wrong-sized answer is not used", listOf(null, null), mt.byLine(lines, "ja", "ko", short))
    }

    private fun song() = Lyrics(listOf(
        Line(1000, 0, "君の声が聞こえる", trans = "너의 목소리가 들려"),
        Line(5000, 0, "夜の空に星が降る"),
        Line(9000, 0, "夜の空に星が降る"),
        Line(12000, 0, "만든 노래의 한 줄"),
        Line(15000, 0, "作詞：誰か"),
    ), synced = true, source = "Namuwiki · LRCLIB")

    @Test fun onlyTheLinesWithoutATranslationAreAskedOnceAndTheSitesOwnStay() {
        val asked = ArrayList<List<String>>()
        val r = mt.fill(song(), mt.DEEPL, "ko", "DeepL") { src, _ -> asked += src; src.map { "번역:$it" } }!!
        assertEquals(listOf(listOf("夜の空に星が降る")), asked)
        assertEquals("너의 목소리가 들려", r.lines[0].trans)
        assertEquals("번역:夜の空に星が降る", r.lines[1].trans)
        assertEquals("번역:夜の空に星が降る", r.lines[2].trans)
        assertNull("already Korean", r.lines[3].trans)
        assertNull("a credit line", r.lines[4].trans)
        assertEquals("DeepL", r.transBy)
        assertEquals("Namuwiki + DeepL", LyricsInfo.translationSource(r))
        assertTrue(mt.allTranslated(r, "ko"))
    }

    @Test fun keptTranslationsComeBackWithoutAskingAgainAndSurviveAReload() {
        mt.fill(song(), mt.PAPAGO, "ko", "Papago") { src, _ -> src.map { "번역:$it" } }
        TransMemory.reload()
        val r = mt.fill(song(), mt.PAPAGO, "ko", "Papago") { _, _ -> throw AssertionError("asked again") }!!
        assertEquals("번역:夜の空に星が降る", r.lines[1].trans)
        // another engine is asked for its own
        var asked = false
        mt.fill(song(), mt.GOOGLE, "ko", "Google") { src, _ -> asked = true; src.map { "g:$it" } }
        assertTrue(asked)
        TransMemory.clear()
        assertEquals(0, TransMemory.size())
    }

    @Test fun nothingChangesWhenOffFailedOrAnsweredWithTheSameText() {
        assertNull(mt.fill(song(), mt.OFF, "ko", "") { src, _ -> src })
        assertNull(mt.fill(song(), mt.DEEPL, "ko", "DeepL") { _, _ -> null })
        assertNull(mt.fill(song(), mt.DEEPL, "ko", "DeepL") { src, _ -> src })
        assertNull(mt.fill(song(), mt.DEEPL, "ko", "DeepL") { _, _ -> throw java.io.IOException("HTTP 403") })
        assertFalse(mt.allTranslated(song(), "ko"))
    }

    @Test fun theEngineSurvivesTheDiskAndOldFilesStillRead() {
        val r = song().copy(transBy = "DeepL")
        assertEquals("DeepL", LyricsJson.from(LyricsJson.to(r)).transBy)
        assertNull(LyricsJson.from(LyricsJson.to(song())).transBy)
    }

    @Test fun targetAndScriptChecks() {
        assertEquals("ko", mt.targetLang("ko")); assertEquals("ja", mt.targetLang("ja")); assertEquals("en", mt.targetLang("de"))
        assertTrue(mt.alreadyIn("이미 한국어 line", "ko"))
        assertFalse(mt.alreadyIn("日本語の歌詞", "ko"))
        assertEquals("ja", mt.guessLang(listOf("君の声が聞こえる", "Hello")))
        assertEquals("en", mt.guessLang(listOf("Hello there")))
    }

    // ---- gweb: the keyless Google web engine (BitChord study 12-12) ----------------------------------------------

    /** The engine's answer shape: [[[translated, original, …], …], …]; [segs] are the translated pieces. */
    private fun answer(vararg segs: String) = org.json.JSONArray().put(org.json.JSONArray().apply {
        for (x in segs) put(org.json.JSONArray().put(x).put("src").put(org.json.JSONObject.NULL))
    }).put(org.json.JSONObject.NULL).put("ja").toString()

    @Test fun gwebTextEndsEveryLineWithItsMarker() {
        val q = mt.gwebText(listOf("一行目", "二\n行目"))
        assertEquals("一行目\n\uE0000000\uE001\n二 行目\n\uE0000001\uE001\n", q)
    }

    @Test fun gwebAnswerIsSplitOnTheMarkersEitherClosingOne() {
        // the engine cuts the text into sentences on its own: the pieces are joined first
        val body = answer("첫 줄\n\uE0000000\uE001\n", "둘째 줄\n\uE000 0001\uE000\n", "셋째 줄\n\uE0000002\uE001\n")
        assertEquals(listOf("첫 줄", "둘째 줄", "셋째 줄"), mt.gwebSplit(body, 3))
    }

    @Test fun gwebAnswerWithADifferentLineCountIsNotUsed() {
        val lost = answer("첫 줄 둘째 줄\n\uE0000001\uE001\n")
        assertNull(mt.gwebSplit(lost, 2))
        assertNull("not an answer", mt.gwebSplit("<html>429</html>", 1))
        assertNull(mt.gweb(listOf("一行目", "二行目"), "ko") { lost })
    }

    @Test fun gwebSkipsLinesAlreadyInKoreanAndKeepsTheOrder() {
        val sent = ArrayList<String>()
        val out = mt.gweb(listOf("夜の空に星が降る", "이미 한국어 가사", "君の声", " "), "ko") { q ->
            sent += q
            val n = Regex("\uE000").findAll(q).count()
            answer(*Array(n) { "번역$it\n" + mt.gwebMarker(it) + "\n" })
        }!!
        assertEquals(1, sent.size)
        assertFalse("a Korean line is not sent", sent[0].contains("한국어"))
        assertEquals(listOf("번역0", null, "번역1", null), out)
        assertNull("nothing to send", mt.gweb(listOf("이미 한국어"), "ko") { throw AssertionError("asked") })
    }

    @Test fun gwebBatchesStayUnderTheLimitAndAFailedOneLeavesOnlyItsLines() {
        val lines = List(10) { "行".repeat(1000) + it }
        val batches = mt.gwebBatches(lines)
        assertEquals(lines, batches.flatten())
        assertTrue(batches.all { b -> mt.gwebText(b).length <= mt.GWEB_BATCH || b.size == 1 })
        assertTrue(batches.size > 1)
        var n = 0
        val out = mt.gweb(lines, "ko") { q ->
            synchronized(this) { n++ }
            if (q.contains("行".repeat(1000) + "0")) null
            else { val c = Regex("\uE000").findAll(q).count(); answer(*Array(c) { "줄\n" + mt.gwebMarker(it) + "\n" }) }
        }!!
        assertEquals(batches.size, n)
        val firstBatch = batches[0].size
        assertTrue(out.take(firstBatch).all { it == null })
        assertTrue(out.drop(firstBatch).all { it == "줄" })
    }

    @Test fun gwebFillsLikeTheOtherEnginesAndIsKeptByItsOwnName() {
        val body = { q: String -> val c = Regex("\uE000").findAll(q).count(); answer(*Array(c) { "기계$it\n" + mt.gwebMarker(it) + "\n" }) }
        val r = mt.fill(song(), mt.GWEB, "ko", "Google 기계 번역") { src, _ -> mt.gweb(src, "ko", body) }!!
        assertEquals("기계0", r.lines[1].trans)
        assertEquals("너의 목소리가 들려", r.lines[0].trans)
        assertEquals("Namuwiki + Google 기계 번역", LyricsInfo.translationSource(r))
        assertEquals("기계0", TransMemory.get(mt.GWEB, "ko", "夜の空に星が降る"))
        assertNull("kept per engine", TransMemory.get(mt.GOOGLE, "ko", "夜の空に星が降る"))
        assertTrue(mt.quickFirst(mt.GWEB)); assertFalse(mt.quickFirst(mt.DEEPL))
        assertEquals("off by default", mt.OFF, mt.engine(org.robolectric.RuntimeEnvironment.getApplication().getSharedPreferences("t", 0)))
    }

    @Test fun enginesOnlyTalkToTheirHostsOverHttps() {
        assertTrue(mt.allowed("https://translate.googleapis.com/translate_a/single"))
        assertFalse(mt.allowed("http://translate.googleapis.com/translate_a/single"))
        assertFalse(mt.allowed("https://translate.google.com/translate_a/single"))
        assertFalse(mt.allowed("https://translate.googleapis.com.evil.example/x"))
    }
}

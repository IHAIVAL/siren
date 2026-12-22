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
        assertEquals("ja", mt.guessLang(listOf("君の声が聞こえる", "Hello")))
        assertEquals("en", mt.guessLang(listOf("Hello there")))
    }

    @Test fun gwebFillsLikeTheOtherEnginesAndIsKeptByItsOwnName() {
        val r = mt.fill(song(), mt.GWEB, "ko", "Google 기계 번역") { src, _ -> src.indices.map { "기계$it" } }!!
        assertEquals("기계0", r.lines[1].trans)
        assertEquals("너의 목소리가 들려", r.lines[0].trans)
        assertEquals("Namuwiki + Google 기계 번역", LyricsInfo.translationSource(r))
        assertEquals("기계0", TransMemory.get(mt.GWEB, "ko", "夜の空に星が降る"))
        assertNull("kept per engine", TransMemory.get(mt.GOOGLE, "ko", "夜の空に星が降る"))
        assertTrue(mt.quickFirst(mt.GWEB)); assertFalse(mt.quickFirst(mt.DEEPL))
        assertEquals("off by default", mt.OFF, mt.engine(org.robolectric.RuntimeEnvironment.getApplication().getSharedPreferences("t", 0)))
    }
}

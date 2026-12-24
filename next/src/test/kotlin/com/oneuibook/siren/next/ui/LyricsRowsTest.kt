package com.oneuibook.siren.next.ui

import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine
import com.mocharealm.accompanist.lyrics.ui.internal.preparation.prepareLyricsLineInternal
import com.mocharealm.accompanist.lyrics.ui.preparation.PreparedLine
import com.mocharealm.accompanist.lyrics.ui.profile.DefaultLyricsProfiles
import com.oneuibook.siren.next.lyrics.LyricsTimeline.Shown
import com.oneuibook.siren.next.lyrics.LyricsTimeline.Span
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 3.16.0 (user "그리고 줄바꿈 좀 손봐주면 안돼?"): the rows the lyrics library lays a line and its captions out in ([LineWrap]). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class LyricsRowsTest {
    private val measurer = TextMeasurer(createFontFamilyResolver(RuntimeEnvironment.getApplication()), Density(1f), LayoutDirection.Ltr)

    private fun style(sp: Float) = TextStyle(fontSize = sp.sp, fontWeight = FontWeight.Bold, textMotion = TextMotion.Animated)

    /** [text], timed as a whole, laid out as the lyrics page has it, [w] dp wide. */
    private fun line(text: String, w: Float, caption: String? = null, pronFrom: Int = -1): PreparedLine {
        val l = Shown(0, 4000, text, caption, credit = false, spans = listOf(Span(text.length, 0, 4000)), pronFrom = pronFrom)
        val s = LyricsStyle.DEFAULT
        return prepareLyricsLineInternal(LyricsAcc.line(l) as KaraokeLine, DefaultLyricsProfiles, measurer, style(s.lineSp), style(s.backSp),
            style(s.captionSp), w, 1f, showPhonetic = true, translationStyle = style(s.captionSp))
    }

    private fun rows(l: PreparedLine): List<String> = l.rows.map { r ->
        r.runs.flatMap { it.groups }.flatMap { it.units }.joinToString("") { u ->
            val t = u.text.layout.layoutInput.text.text
            u.text.sourceRange?.let { t.substring(it.min, it.max) } ?: t
        }
    }

    private fun rows(l: TextLayoutResult): List<String> = (0 until l.lineCount).map { l.layoutInput.text.text.substring(l.getLineStart(it), l.getLineEnd(it)) }

    /** The pronunciations of イデアが溢れて眠れない in the user's picture were broken inside 히카리, 코토바와 and 우추우노. */
    @Test fun aCaptionIsNotBrokenInsideAWord() {
        val prons = listOf("구우젠노 히카리, 히츠젠노 히카리, 운메이와 치츠조오 코에테", "구우젠노 사키, 히츠젠노 사키, 코토바와 히카리스라모 코에테",
            "텐조오노 사키, 호시보시노 사키, 우추우노 사키, 긴가오 코에테")
        val trans = "우연의 끝, 필연의 끝, 말은 빛마저도 넘어서 닿지 못할 곳까지"
        for (pron in prons) for (w in 280..400 step 20) {
            val got = rows(line("この", w.toFloat(), "$trans\n$pron", trans.length + 1).phonetic!!).map { it.replace("\n", "").replace("\u200B", "") }
            assertTrue("$w: $got", got.size > 2)
            assertEquals(trans + pron, got.joinToString(""))
            assertTrue("$w: $got", got.all { it.endsWith(' ') || trans.endsWith(it) || pron.endsWith(it) })
        }
        // (on a phone: after the comma)
        assertEquals("구우젠노 히카리, 히츠젠노 히카리,", rows(line("この", 380f, prons[0]).phonetic!!).first().trim())
    }

    /** 輝いて消えないものに手を伸ばして was broken before もの or inside it. */
    @Test fun aLineIsBrokenAfterItsParticle() {
        for (w in listOf(320f, 350f, 380f, 410f)) {
            val got = rows(line("輝いて消えないものに手を伸ばして", w))
            assertEquals("$w", listOf("輝いて消えないものに", "手を伸ばして"), got)
        }
        assertEquals(listOf("偶然の先、必然の先、", "言葉は光すらも超えて"), rows(line("偶然の先、必然の先、言葉は光すらも超えて", 380f)))
    }

    /** Words of other scripts are left as they were: an English line at its spaces, a Korean one at its own. */
    @Test fun aLineOfWordsIsBrokenAtItsSpaces() {
        for (t in listOf("Second line of the song that is long enough to wrap onto two lines", "돌아보면 늘 같은 자리였는데 손을 놓던 그 순간에도 나는 너를 미워할 수 없었어"))
            for (w in 240..460 step 20) {
                val got = rows(line(t, w.toFloat()))
                assertEquals(t, got.joinToString(""))
                assertTrue("$w: $got", got.size > 1 && got.dropLast(1).all { it.endsWith(' ') })
            }
    }
}

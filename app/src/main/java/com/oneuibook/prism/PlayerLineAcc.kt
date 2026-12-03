package com.oneuibook.prism

import android.content.Context
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle

/**
 * The preview line over the plateau in Compose (user 12-03 21:20, "미리보기 가사는 구버전이잖아"): the line
 * being sung, as the lyrics page draws it ([PlayerLyricsAcc]), bottom-aligned in the preview's place, the next one
 * fading in as it starts. Only the sung line (no next line, user rule).
 */
internal class PlayerLineAcc(private val position: () -> Long) {
    var res by mutableStateOf<Lyrics.Result?>(null)
    var title by mutableStateOf("")
    var lineSp by mutableFloatStateOf(22f)
    var subSp by mutableFloatStateOf(15f)
    var phonetic by mutableStateOf(false)

    fun view(c: Context): ComposeView = ComposeView(c).apply { setContent { Pane() } }

    @Composable
    private fun Pane() {
        val r = res ?: return
        if (!r.synced || r.lines.isNullOrEmpty()) return
        val t = title
        val lines = r.lines
        // (a Compose clock, read every frame)
        val now = remember { mutableIntStateOf(position().toInt()) }
        LaunchedEffect(Unit) { while (true) withFrameMillis { now.intValue = position().toInt() } }
        val idx by remember(lines) {
            derivedStateOf {
                val p = now.intValue.toLong()
                var i = -1
                for (k in lines.indices) if (lines[k].time <= p) i = k else break
                val end = if (i >= 0) (if (lines[i].endTime > lines[i].time) lines[i].endTime else lines.getOrNull(i + 1)?.time ?: (lines[i].time + 4000)) else 0L
                if (i >= 0 && p > end + 400) -1 else i
            }
        }
        val shadow = Shadow(Color(0x99000000), Offset(0f, 2f), 16f)
        val main = TextStyle(color = Color.White, fontSize = lineSp.sp, fontWeight = FontWeight.Bold, shadow = shadow)
        // (user 12-03 21:39, "번역을 강조해야하는데 발음을 강조하고 강조가 미리보기에 나옴": the preview is plain text, no
        // sung-word highlight; the translation under the line, bright; the pronunciation only with Sing on, dim, last)
        val trans = TextStyle(color = Color(0xF2FFFFFF), fontSize = subSp.sp, fontWeight = FontWeight.Bold, shadow = shadow)
        val pron = TextStyle(color = Color(0x99FFFFFF), fontSize = (subSp * 0.9f).sp, fontWeight = FontWeight.Medium, shadow = shadow)
        val sing = phonetic
        Crossfade(targetState = idx, animationSpec = tween(320), label = "previewLine", modifier = Modifier.fillMaxSize()) { i ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
                val line = if (i >= 0) lines.getOrNull(i) else null
                if (line != null) Column(Modifier.fillMaxWidth()) {
                    // (user 12-03 21:57, "미리보기에서 단어 추적 가사 안됨": the words light up as they are sung, by the
                    // word timing (or across the line's time where there is none); no glow)
                    val p = now.intValue.toLong()
                    BasicText(PreviewWords.sungText(line, p, PreviewWords.lineEnd(lines, i)), Modifier.fillMaxWidth(), style = main)
                    val tr = line.trans?.takeIf { it.isNotBlank() }
                    if (tr != null) BasicText(tr, Modifier.fillMaxWidth().padding(top = 2.dp), style = trans)
                    val pr = line.pron?.takeIf { it.isNotBlank() }
                    if (sing && pr != null) BasicText(pr, Modifier.fillMaxWidth().padding(top = 2.dp), style = pron)
                }
            }
        }
    }

}

/** The preview line's words, lit as they are sung (see [PlayerLineAcc]). */
internal object PreviewWords {
    @JvmStatic fun lineEnd(lines: List<Lyrics.Line>, i: Int): Long {
        val l = lines[i]
        return if (l.endTime > l.time) l.endTime else lines.getOrNull(i + 1)?.time ?: (l.time + 4000)
    }

    /** The line with what is sung by [p] bright and the rest dim. */
    @JvmStatic fun sungText(line: Lyrics.Line, p: Long, end: Long): AnnotatedString {
        val text = line.text ?: ""
        val lit = SpanStyle(color = Color.White)
        val dim = SpanStyle(color = Color(0x73FFFFFF))
        val words = line.words
        return buildAnnotatedString {
            if (!words.isNullOrEmpty()) {
                for (w in words) withStyle(if (w.start <= p) lit else dim) { append(w.text) }
            } else {
                val k = if (end > line.time) ((p - line.time).toFloat() / (end - line.time)).coerceIn(0f, 1f) else 1f
                val n = Math.round(text.length * k)
                withStyle(lit) { append(text.substring(0, n)) }
                withStyle(dim) { append(text.substring(n)) }
            }
        }
    }
}

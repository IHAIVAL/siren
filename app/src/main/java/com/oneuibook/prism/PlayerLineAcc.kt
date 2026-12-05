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
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.text.style.TextMotion
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine
import com.mocharealm.accompanist.lyrics.core.model.synced.SyncedLine
import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.KaraokeLineText
import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.KaraokeBreathingDots
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeAlignment
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp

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
        val sing = phonetic
        // (user 12-03 22:12, "가사 전체에선 단어별 잘 추종하는데 미리보기만 그러잖아?": the preview is the lyrics page's own
        // line: the same converted lines (word timing, or the same estimate), the same Accompanist line drawing, the same
        // caption (translation, then the pronunciation with Sing), see PlayerLyricsAcc)
        val lyrics = remember(r, t, sing) { LyricsLab.captionsBright(LyricsLab.toAccompanist(r, t), sing) }
        val now = remember { mutableIntStateOf(position().toInt()) }
        LaunchedEffect(Unit) { while (true) withFrameMillis { now.intValue = position().toInt() } }
        // (user 12-03 22:41, "간주중 표시 미리보기에서 안나옴": the slot is a line (>= 0), or the page's breathing dots
        // before the first line / in a break of over 5 s (-2 - k: the break before line k), or nothing (-1); the same
        // rule as Accompanist's own timeline, see LyricsPlaybackTimeline)
        val idx by remember(lyrics) {
            derivedStateOf {
                val p = now.intValue
                val lines = lyrics.lines
                var i = -1
                for (k in lines.indices) if (lines[k].start <= p) i = k else break
                when {
                    i < 0 -> if (lines.isNotEmpty() && lines[0].start > 5000 && p >= 0) -2 else -1
                    p <= lines[i].end + 400 -> i
                    i + 1 < lines.size && lines[i + 1].start - lines[i].end > 5000 -> -2 - (i + 1)
                    else -> -1
                }
            }
        }
        val shadow = Shadow(Color(0x99000000), Offset(0f, 2f), 16f)
        val main = TextStyle(fontSize = lineSp.sp, fontWeight = FontWeight.Bold, textMotion = TextMotion.Animated, shadow = shadow)
        val sub = TextStyle(fontSize = subSp.sp, fontWeight = FontWeight.Bold, textMotion = TextMotion.Animated, shadow = shadow)
        Crossfade(targetState = idx, animationSpec = tween(320), label = "previewLine", modifier = Modifier.fillMaxSize()) { i ->
            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
                val maxW = maxWidth
                if (i <= -2) {
                    val k = -2 - i
                    val lines = lyrics.lines
                    KaraokeBreathingDots(
                        alignment = KaraokeAlignment.Start,
                        startTimeMs = if (k == 0) 0 else lines[k - 1].end,
                        endTimeMs = lines[k].start,
                        currentTimeProvider = { now.intValue },
                        modifier = Modifier.requiredWidth(maxW + 32.dp),
                        lineHeight = (lineSp * 1.3f).dp,
                    )
                    return@BoxWithConstraints
                }
                when (val line = if (i >= 0) lyrics.lines.getOrNull(i) else null) {
                    // (user 12-03 22:24: Accompanist keeps 16dp each side of a line; the line is 32dp wider than the
                    // box and centred, so its text starts at the box's edge, under the plateau's title)
                    is KaraokeLine -> KaraokeLineText(
                        line, { now.intValue },
                        modifier = Modifier.requiredWidth(maxW + 32.dp).wrapContentHeight(Alignment.Bottom, unbounded = true),
                        normalLineTextStyle = main,
                        translationTextStyle = sub,
                        accompanimentLineTextStyle = sub,
                        phoneticTextStyle = sub,
                        blendMode = BlendMode.Plus,
                        showTranslation = false,
                        showPhonetic = true,
                    )
                    is SyncedLine -> Column(Modifier.fillMaxWidth()) {
                        BasicText(line.content, Modifier.fillMaxWidth(), style = main.copy(color = Color.White))
                        line.phonetic?.let { BasicText(it, Modifier.fillMaxWidth().padding(top = 2.dp), style = sub.copy(color = Color.White)) }
                    }
                    else -> {}
                }
            }
        }
    }
}

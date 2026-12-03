package com.oneuibook.prism

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mocharealm.accompanist.lyrics.ui.composable.list.LyricsScrollChain
import com.mocharealm.accompanist.lyrics.ui.composable.list.rememberLyricsLazyListState
import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.KaraokeLyricsView
import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.LyricsAnchor
import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.LyricsFade

/**
 * The player's synced lyrics drawn by Accompanist lyrics-ui (user 12-03 20:37 KST, after trying it on the trial page:
 * "accompanist 자막 좋네. 근데 줄 올라갈때 튀는거만 조금 줄여서 적용해줘"). The lyrics view (NowPlaying.LyricsView) keeps
 * everything around the lines: the notices, the source line, the Aa / Sing / start buttons and their menus; the lines
 * themselves are this view's, over the same viewport, timed as our page times them ([LyricsLab.toAccompanist]: word timing,
 * else the line filled by letters), with the song's own sync nudge.
 *
 * The bounce: the lines after the sung one follow it on springs ([LyricsScrollChain]); Accompanist's own damping (12 at a
 * stiffness of 100, a ratio of 0.6) overshoots and comes back. Here it is 18 (0.9), with a looser pull between the lines,
 * so they follow nearly without overshooting.
 */
internal class PlayerLyricsAcc(private val position: () -> Long, private val seekTo: (Long) -> Unit) {
    var res by mutableStateOf<Lyrics.Result?>(null)
    var title by mutableStateOf("")
    /** The lines' size (sp), the lyrics page's own (size setting included). */
    var lineSp by mutableFloatStateOf(26f)
    var subSp by mutableFloatStateOf(17f)
    /** Pronunciation lines: only with Sing on (user 2026-12-01). */
    var phonetic by mutableStateOf(false)
    /** Where the sung line sits, from the viewport's top (px). */
    var anchorPx by mutableFloatStateOf(0f)

    fun view(c: Context): ComposeView = ComposeView(c).apply { setContent { Pane() } }

    @Composable
    private fun Pane() {
        val r = res ?: return
        if (!r.synced || r.lines.isNullOrEmpty()) return
        val t = title
        val lyrics = remember(r, t) { LyricsLab.translationBright(LyricsLab.toAccompanist(r, t)) }
        val state = rememberLyricsLazyListState()
        // (user 12-03 21:18-21:20, "블러 가득에 가사 안보이고 추적가사 안되고": Accompanist reads the time through a snapshot
        // flow, so only a change of Compose state reaches it; the plain clock was read once and the sung line froze, the
        // lines blurring by their distance from it. The clock goes into state every frame)
        val now = remember { mutableIntStateOf(position().toInt()) }
        LaunchedEffect(Unit) { while (true) withFrameMillis { now.intValue = position().toInt() } }
        val d = LocalDensity.current
        val main = TextStyle(fontSize = lineSp.sp, fontWeight = FontWeight.Bold, textMotion = TextMotion.Animated)
        val sub = TextStyle(fontSize = subSp.sp, fontWeight = FontWeight.Bold, textMotion = TextMotion.Animated)
        KaraokeLyricsView(
            state, lyrics, { now.intValue },
            { line -> seekTo(line.start.toLong()) }, {},
            modifier = Modifier.fillMaxSize(),
            normalLineTextStyle = main,
            translationTextStyle = sub,
            phoneticTextStyle = sub.copy(fontWeight = FontWeight.SemiBold, textMotion = TextMotion.Static),
            // (user 12-03 21:37, "가사 올라가는게 겁나 버벅댐": every line blurred by its distance, redrawn each frame of the
            // scroll, cost the frames; the lines keep their dimming, without the blur)
            useBlurEffect = false,
            // (user 12-03 21:48, "아래 가사 너무 안보인다": Accompanist fades the lower half of the page by default; a short
            // fade at the foot only, so the lines under the sung one read and the page uses its room)
            bottomFade = LyricsFade.Fixed(48.dp),
            // (the slots are swapped, see LyricsLab.translationBright: the translation always, bright; the pronunciation
            // with Sing on, dim)
            showTranslation = phonetic,
            showPhonetic = true,
            anchor = LyricsAnchor.Fixed(with(d) { anchorPx.coerceAtLeast(0f).toDp() }),
            scrollChain = CHAIN,
        )
    }

    companion object {
        /** Accompanist's on by default for synced lyrics on the lyrics page. */
        @JvmField var ON = true
        /** The lines' follow springs: damping 18 at stiffness 100 (ratio 0.9; Accompanist's own is 12, 0.6). */
        @JvmField val CHAIN = LyricsScrollChain(stiffness = 100f, damping = 18f, coupling = 0.5f)
    }
}

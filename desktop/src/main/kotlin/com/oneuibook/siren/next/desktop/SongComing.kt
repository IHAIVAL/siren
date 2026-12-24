package com.oneuibook.siren.next.desktop

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Press
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmStream
import kotlinx.coroutines.delay

/** Why a YouTube Music song did not sound, as far as the user can do something about it or has to know. */
enum class SongWhy(val text: Int) {
    NO_ANSWER(R.string.pc_song_no_answer),
    SIGN_IN(R.string.pc_song_sign_in),
    SIGN_IN_AGAIN(R.string.pc_ytm_over),
    UNPLAYABLE(R.string.pc_song_unplayable),
    REFUSED(R.string.pc_song_refused),
    /** Its address came, but the sound could not be read. */
    UNREAD(R.string.pc_song_unread);

    companion object {
        /** By what the clients answered ([YtmStream.lastMiss]); [came]: there was an address. */
        fun of(miss: String?, came: Boolean, signedIn: Boolean, over: Boolean): SongWhy {
            val lines = miss.orEmpty().lines().filter { it.isNotBlank() }
            return when {
                came -> UNREAD
                over -> SIGN_IN_AGAIN
                // (the account's own player never got an answer, or nobody did)
                lines.isEmpty() || lines.any { it.startsWith("InnerTubeX") && "no answer in" in it } || lines.all { "no answer" in it } -> NO_ANSWER
                lines.any { "UNPLAYABLE" in it } -> UNPLAYABLE
                !signedIn && "LOGIN_REQUIRED" in miss.orEmpty() -> SIGN_IN
                else -> REFUSED
            }
        }
    }
}

/**
 * How the YouTube Music songs on their way come, by video: fetched since when, or why not. The player shows a song as playing
 * from the moment it is asked for, so without this a song that never comes is a pause button at 0:00 (user 12-24). On the
 * window's thread.
 */
class SongComing(private val now: () -> Long, private val why: (video: String) -> SongWhy) {
    sealed interface At {
        data class Fetched(val since: Long) : At
        data class Lost(val why: SongWhy) : At
    }

    private val songs = mutableStateMapOf<String, At>()

    /** What the core said of the last song that broke, for the report. */
    var lastLost: String? = null
        private set

    fun of(video: String?): At? = video?.let { songs[it] }

    fun told(video: String, way: PcVoices.Way) {
        when (way) {
            PcVoices.Way.Asked -> {
                songs.entries.filter { it.value is At.Lost }.forEach { songs -= it.key }
                songs[video] = At.Fetched(now())
            }
            PcVoices.Way.Came, PcVoices.Way.Left -> songs -= video
            is PcVoices.Way.Lost -> { lastLost = way.why; songs[video] = At.Lost(why(video)) }
        }
    }

    fun close(video: String) { songs -= video }

    companion object {
        /** A song that comes sooner says nothing of it. */
        const val QUIET_MS = 1_200L
        const val SLOW_MS = 6_000L
    }
}

/** Over the player and the pages: the playing song is still being fetched, or did not come, why, and once more. */
@Composable
fun SongNote(app: PcApp) {
    val s by app.store.state.collectAsState()
    val video = s.track?.id?.value?.takeIf { it.startsWith("ytm:") }?.removePrefix("ytm:")?.takeIf { !s.output.remote } ?: return
    val at = app.coming.of(video) ?: return
    val since = (at as? SongComing.At.Fetched)?.since
    var gone by remember(video, since) { mutableLongStateOf(0L) }
    if (since != null) LaunchedEffect(video, since) { while (true) { gone = android.os.SystemClock.elapsedRealtime() - since; delay(250) } }
    // (a song that stands ready to be played on, as after a start, is fetched in peace)
    if (since != null && (gone < SongComing.QUIET_MS || !s.playback.playing)) return
    val look = LocalLook.current
    Box(Modifier.fillMaxSize().padding(bottom = 96.dp, start = 16.dp, end = 16.dp), contentAlignment = Alignment.BottomCenter) {
        Row(Modifier.testTag("song note").widthIn(max = 400.dp).shadow(12.dp, RoundedCornerShape(20.dp)).background(if (look.dark) Color(0xF02C2C2E) else Color(0xF0FFFFFF), RoundedCornerShape(20.dp))
            .padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (at is SongComing.At.Lost) {
                Column(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Words(stringResource(R.string.pc_song_lost), look.text, FontWeight.SemiBold)
                    Words(stringResource(at.why.text), look.text.copy(alpha = 0.72f))
                }
                Tap(stringResource(R.string.retry), look.accent) { if (!app.store.value.playback.playing) app.play.toggle() }
                Tap(stringResource(R.string.close), look.text.copy(alpha = 0.72f)) { app.coming.close(video) }
            } else {
                Turning(look.accent)
                Words(if (gone < SongComing.SLOW_MS) stringResource(R.string.pc_song_coming) else stringResource(R.string.pc_song_slow, (gone / 1000).toInt()), look.text)
            }
        }
    }
}

@Composable
private fun Words(text: String, color: Color, weight: FontWeight = FontWeight.Medium) = BasicText(text, style = TextStyle(fontSize = 14.sp, fontWeight = weight, color = color))

@Composable
private fun Tap(text: String, color: Color, onClick: () -> Unit) =
    Box(Modifier.pressable(Press.ROW, onClick).heightIn(min = 44.dp).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) { Words(text, color, FontWeight.SemiBold) }

@Composable
private fun Turning(color: Color) {
    val turn by rememberInfiniteTransition(label = "coming").animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "turn")
    Canvas(Modifier.size(18.dp)) { drawArc(color, turn, 270f, useCenter = false, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round)) }
}

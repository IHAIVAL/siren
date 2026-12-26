package com.oneuibook.siren.next.desktop.shell

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.desktop.PcApp
import kotlinx.coroutines.delay

/**
 * Where the playing song is, read again only as often as the bar can show it: a song of four minutes moves a bar of 500 px two of them
 * a second. While it stands, nothing is read and nothing drawn.
 */
@Stable
internal class PlayTime {
    var ms by mutableLongStateOf(0L)
    var length by mutableLongStateOf(0L)
    val part: Float get() = if (length > 0) (ms.toFloat() / length).coerceIn(0f, 1f) else 0f
    /** In whole seconds, for the words. */
    val second by derivedStateOf { ms / 1000 * 1000 }
}

@Composable
internal fun rememberPlayTime(app: PcApp): PlayTime {
    val t = remember { PlayTime() }
    val s by app.store.state.collectAsState()
    val p = s.playback
    LaunchedEffect(p, s.track?.id) {
        t.length = s.track?.durationMs ?: 0L
        do { t.ms = p.positionAt(SystemClock.elapsedRealtime()).coerceIn(0, maxOf(0, t.length)); delay(TICK_MS) } while (p.playing)
    }
    return t
}

private const val TICK_MS = 250L

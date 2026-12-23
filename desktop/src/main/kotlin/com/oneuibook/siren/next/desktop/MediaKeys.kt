package com.oneuibook.siren.next.desktop

import android.graphics.Bitmap
import android.os.SystemClock
import com.oneuibook.siren.next.desktop.ffi.MediaButton
import com.oneuibook.siren.next.desktop.ffi.MediaControls
import com.oneuibook.siren.next.desktop.ffi.MediaListener
import com.oneuibook.siren.next.state.PlayerState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream

/**
 * The keyboard's media keys and Windows' own controls (beside the volume, on the lock screen): the song that plays, its
 * cover and where it is are told to Windows, what is pressed there is done here ([MediaControls]). Nothing of it is needed
 * to play: where Windows has none, [said] tells why.
 */
class MediaKeys(private val app: PcApp, private val scope: CoroutineScope, private val io: CoroutineDispatcher) {
    /** For the report: "ok", or what Windows said. */
    @Volatile var said = "not asked"
        private set
    /** The last button Windows passed on, for the check. */
    @Volatile var last: MediaButton? = null
        private set
    private var controls: MediaControls? = null

    private val listener = object : MediaListener {
        override fun pressed(button: MediaButton) {
            last = button
            scope.launch { press(button) }
        }

        override fun moved(ms: ULong) { scope.launch { if (app.store.value.track != null) app.play.seek(ms.toLong()) } }
    }

    /** The song, as Windows shows it. */
    private data class Told(val title: String, val artist: String, val album: String, val cover: Bitmap?)

    /** [window]: its number at Windows. */
    fun start(window: Long) {
        scope.launch(io) {
            val c = runCatching { MediaControls.open(window, listener) }.onFailure { said = "$it" }.getOrNull() ?: return@launch
            controls = c
            said = "ok"
            launch {
                combine(app.store.state, app.art.ready) { s, ready -> s.track?.let { Told(it.title, it.artist, it.album, ready[it.id]?.cover) } }
                    .distinctUntilChanged().collectLatest { t -> if (t != null) tell { c.show(t.title, t.artist, t.album, t.cover?.let(::small)) } }
            }
            // (Windows' bar runs on by itself between two of these)
            app.store.state.map { s -> listOf(s.track?.id, s.playback.playing, s.playback.reportedAtMs, s.playback.durationMs) }
                .distinctUntilChanged().collectLatest {
                    do {
                        val p = app.store.value.playback
                        if (app.store.value.track != null) tell { c.state(p.playing, p.positionAt(SystemClock.elapsedRealtime()).coerceAtLeast(0).toULong(), p.durationMs.coerceAtLeast(0).toULong()) }
                        delay(AGAIN_MS)
                    } while (p.playing)
                }
        }
    }

    private inline fun tell(f: () -> Unit) { runCatching(f).onFailure { said = "$it" } }

    private fun press(b: MediaButton) = when (act(b, app.store.value)) {
        Act.TOGGLE -> app.play.toggle()
        Act.NEXT -> app.play.next()
        Act.PREVIOUS -> app.play.previous()
        Act.NONE -> {}
    }

    /** What Windows shows for the song now, "next" pressed there; for the check. */
    fun pressNext(): String = controls?.pressNext(app.store.value.track?.title.orEmpty()) ?: said

    fun close() { controls?.close(); controls = null }

    enum class Act { TOGGLE, NEXT, PREVIOUS, NONE }

    companion object {
        private const val AGAIN_MS = 5_000L
        private const val COVER_PX = 300

        /** A keyboard's one key is "play" or "pause" by what Windows believes: only what changes something is done. */
        fun act(b: MediaButton, s: PlayerState): Act = when {
            s.track == null -> Act.NONE
            b == MediaButton.NEXT -> Act.NEXT
            b == MediaButton.PREVIOUS -> Act.PREVIOUS
            (b == MediaButton.PLAY) != s.playback.playing -> Act.TOGGLE
            else -> Act.NONE
        }

        private fun small(b: Bitmap): ByteArray = ByteArrayOutputStream().also {
            Bitmap.createScaledBitmap(b, COVER_PX, COVER_PX * b.height / b.width, true).compress(Bitmap.CompressFormat.JPEG, 90, it)
        }.toByteArray()
    }
}

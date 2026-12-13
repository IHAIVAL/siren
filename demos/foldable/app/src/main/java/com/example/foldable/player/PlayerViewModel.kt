package com.example.foldable.player

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.SystemClock
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Playback, independent of the screen. One instance lives through folds, rotations, split screen and activity
 * re-creation; no layout change creates, resets or seeks it.
 *
 * The demo has no audio files: playback is simulated by a clock (position, play/pause, next/previous). To use a real
 * player, keep this class as the owner and forward the calls to a MediaController (see README).
 */
class PlayerViewModel : ViewModel() {

    private val _ui = MutableStateFlow(PlayerUiState(tracks = DemoTracks.all))
    val ui: StateFlow<PlayerUiState> = _ui.asStateFlow()

    private val _artwork = MutableStateFlow<ArtworkState?>(null)
    val artwork: StateFlow<ArtworkState?> = _artwork.asStateFlow()

    private val cache = HashMap<Int, ArtworkState>()
    private var ticker: Job? = null
    private var artJob: Job? = null

    init {
        showArtwork(_ui.value.current)
        play()
    }

    fun togglePlay() = if (_ui.value.isPlaying) pause() else play()

    fun play() {
        _ui.update { it.copy(isPlaying = true) }
        if (ticker?.isActive == true) return
        ticker = viewModelScope.launch {
            var last = SystemClock.elapsedRealtime()
            while (isActive && _ui.value.isPlaying) {
                delay(TICK_MS)
                val now = SystemClock.elapsedRealtime()
                val step = now - last
                last = now
                val s = _ui.value
                if (s.positionMs + step >= s.current.durationMs) onTrackEnd() else _ui.update { it.copy(positionMs = it.positionMs + step) }
            }
        }
    }

    fun pause() {
        _ui.update { it.copy(isPlaying = false) }
        ticker?.cancel()
        ticker = null
    }

    fun next() = playAt(nextIndex(_ui.value))

    fun previous() {
        val s = _ui.value
        // Like most players: past 3 s, previous restarts the song.
        if (s.positionMs > 3_000) seekTo(0f) else playAt((s.index - 1 + s.tracks.size) % s.tracks.size)
    }

    fun playAt(index: Int) {
        _ui.update { it.copy(index = index, positionMs = 0L) }
        showArtwork(_ui.value.current)
    }

    fun seekTo(fraction: Float) {
        _ui.update { it.copy(positionMs = (it.current.durationMs * fraction.coerceIn(0f, 1f)).toLong()) }
    }

    fun toggleShuffle() = _ui.update { it.copy(shuffle = !it.shuffle) }

    fun cycleRepeat() = _ui.update { it.copy(repeat = RepeatMode.entries[(it.repeat.ordinal + 1) % RepeatMode.entries.size]) }

    private fun onTrackEnd() {
        val s = _ui.value
        when {
            s.repeat == RepeatMode.ONE -> seekTo(0f)
            s.repeat == RepeatMode.OFF && !s.shuffle && s.index == s.tracks.lastIndex -> { seekTo(0f); pause() }
            else -> next()
        }
    }

    private fun nextIndex(s: PlayerUiState): Int =
        if (s.shuffle && s.tracks.size > 1) (s.tracks.indices - s.index).random() else (s.index + 1) % s.tracks.size

    private fun showArtwork(track: Track) {
        cache[track.id]?.let { _artwork.value = it; return }
        artJob?.cancel()
        artJob = viewModelScope.launch {
            val art = withContext(Dispatchers.Default) { paintArtwork(track) }
            cache[track.id] = art
            _ui.update { it.copy(artworkLoads = it.artworkLoads + 1) }
            if (_ui.value.current.id == track.id) _artwork.value = art
        }
    }

    companion object {
        private const val TICK_MS = 200L
        private const val ART_PX = 640
        private const val BLUR_PX = 20

        /** Paints a stand-in cover (the demo ships no images). */
        fun paintArtwork(track: Track): ArtworkState {
            val bmp = Bitmap.createBitmap(ART_PX, ART_PX, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val size = ART_PX.toFloat()
            p.shader = LinearGradient(0f, 0f, size, size, track.colorA, track.colorB, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, size, size, p)
            p.shader = RadialGradient(size * 0.3f, size * 0.25f, size * 0.6f, 0x66FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, size, size, p)
            p.shader = null
            p.color = 0x33000000
            c.drawCircle(size * 0.72f, size * 0.7f, size * 0.22f, p)
            p.color = 0x55FFFFFF
            p.style = Paint.Style.STROKE
            p.strokeWidth = size * 0.012f
            for (i in 1..4) c.drawCircle(size * 0.72f, size * 0.7f, size * 0.06f * i, p)
            p.style = Paint.Style.FILL
            p.color = 0xEEFFFFFF.toInt()
            p.textSize = size * 0.11f
            p.isFakeBoldText = true
            c.drawText(track.title.uppercase(), size * 0.07f, size * 0.16f, p)
            p.isFakeBoldText = false
            p.textSize = size * 0.06f
            p.color = 0xBBFFFFFF.toInt()
            c.drawText(track.artist, size * 0.07f, size * 0.25f, p)

            val small = Bitmap.createScaledBitmap(bmp, BLUR_PX, BLUR_PX, true)
            val one = Bitmap.createScaledBitmap(small, 1, 1, true)
            return ArtworkState(track.id, bmp.asImageBitmap(), small.asImageBitmap(), one.getPixel(0, 0))
        }
    }
}

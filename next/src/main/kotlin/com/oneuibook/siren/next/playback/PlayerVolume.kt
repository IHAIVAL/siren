package com.oneuibook.siren.next.playback

import android.content.Context
import android.media.AudioManager
import com.oneuibook.siren.next.state.OutputDevice

/**
 * 3.6.4 (user 12-20 "플레이어에 음량바 넣을수 있는 옵션"): what the player's volume bar shows and sets: this phone's media
 * volume wherever the sound is this phone's (any source, any local route), the Connect device's own on a Spotify Connect
 * device; none on another Siren (Siren 링크). Old Player.volume01 / setVolume01.
 */
object PlayerVolume {
    /** The volume 0–1 for [out], or -1 where there is none to show. [remote]: the Connect device's 0–100 or -1. */
    fun level(c: Context, out: OutputDevice, remote: Int): Float = when (out.kind) {
        OutputDevice.Kind.SIREN -> -1f
        OutputDevice.Kind.CONNECT -> if (remote < 0) -1f else remote / 100f
        else -> {
            val am = c.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            val max = am?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 0
            if (am == null || max <= 0) -1f else am.getStreamVolume(AudioManager.STREAM_MUSIC) / max.toFloat()
        }
    }

    /** Sets [out]'s volume to [v] (0–1); [setRemote] sends a Connect device's (0–100, [done]: let go). */
    fun set(c: Context, out: OutputDevice, v: Float, done: Boolean, setRemote: (Int, Boolean) -> Unit) {
        val k = v.coerceIn(0f, 1f)
        when (out.kind) {
            OutputDevice.Kind.SIREN -> {}
            OutputDevice.Kind.CONNECT -> setRemote(Math.round(k * 100f), done)
            else -> {
                val am = c.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
                val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                if (max > 0) runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(k * max), 0) }
            }
        }
    }
}

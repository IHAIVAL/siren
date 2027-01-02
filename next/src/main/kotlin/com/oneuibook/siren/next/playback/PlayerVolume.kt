package com.oneuibook.siren.next.playback

import android.content.Context
import android.media.AudioManager
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.state.OutputDevice

/**
 * 3.6.4 (user 12-20 "플레이어에 음량바 넣을수 있는 옵션"): what the player's volume bar shows and sets: this phone's media
 * volume wherever the sound is this phone's (any source, any local route), the Connect device's own on a Spotify Connect
 * device, and the other Siren's own while this one is its remote, where that one says it. Old Player.volume01 / setVolume01.
 */
object PlayerVolume {
    /** What the system sends when a volume is another (its name is in no list of Android's; Media3 listens for it too). */
    const val CHANGED = "android.media.VOLUME_CHANGED_ACTION"

    /** The volume of what plays, wherever that is. */
    fun level(app: SirenApp): Float = level(app, app.store.value.output, app.spotify.remoteVolume, app.link.remote.volume)
    fun set(app: SirenApp, v: Float, done: Boolean) =
        set(app, app.store.value.output, v, done, app.link.remote::setVolume) { p, d -> app.spotify.setRemoteVolume(p, d) }

    /** A level as 0–100, or -1. */
    fun percent(level: Float): Int = if (level < 0f) -1 else Math.round(level * 100f)

    /** The volume 0–1 for [out], or -1 where there is none to show. [remote]: the Connect device's 0–100 or -1; [told]: the other Siren's. */
    fun level(c: Context, out: OutputDevice, remote: Int, told: Int = -1): Float = when (out.kind) {
        OutputDevice.Kind.SIREN -> if (told < 0) -1f else told / 100f
        OutputDevice.Kind.CONNECT -> if (remote < 0) -1f else remote / 100f
        else -> {
            val am = c.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            val max = am?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 0
            if (am == null || max <= 0) -1f else am.getStreamVolume(AudioManager.STREAM_MUSIC) / max.toFloat()
        }
    }

    /** Sets [out]'s volume to [v] (0–1); [setRemote] sends a Connect device's (0–100, [done]: let go), [setTold] another Siren's. */
    fun set(c: Context, out: OutputDevice, v: Float, done: Boolean, setTold: (Int) -> Unit = {}, setRemote: (Int, Boolean) -> Unit) {
        val k = v.coerceIn(0f, 1f)
        when (out.kind) {
            OutputDevice.Kind.SIREN -> setTold(Math.round(k * 100f))
            OutputDevice.Kind.CONNECT -> setRemote(Math.round(k * 100f), done)
            else -> {
                val am = c.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
                val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                if (max > 0) runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(k * max), 0) }
            }
        }
    }
}

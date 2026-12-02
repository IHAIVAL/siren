package com.oneuibook.prism

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager

/**
 * What happens to the sound this device plays (songs on the device, and Spotify through Siren's own in-app player)
 * when something else needs the speaker (F1, user 2026-12-01):
 * - headphones unplugged or a Bluetooth headset gone: pause, so the song doesn't come out of the speaker
 *   (Settings > Playback "Pause when headphones are removed", on by default);
 * - a call or navigation prompt takes the audio focus for a while: pause, and play again when it gives the focus back
 *   ("Resume after calls and prompts", on by default); a short sound lowers the level instead (the system ducks the
 *   focus holder by itself, so the in-app Spotify player now asks for the focus as well).
 *
 * Spotify played on another device or in the Spotify app isn't Siren's sound: that app handles both.
 */
object PlaybackGuard {
    const val PREF_UNPLUG = "pause_on_unplug"
    const val PREF_RESUME = "resume_after_focus"

    private var focus: AudioFocusRequest? = null
    private var am: AudioManager? = null
    /** Paused by a short focus loss (a call): play again when the focus comes back. */
    @JvmStatic var resumeOnGain = false
        private set

    /** The sound is this device's to manage: an on-device song, or Spotify in Siren's in-app player. */
    @JvmStatic
    fun ownsSound(): Boolean = Player.local() || SpotifyWeb.active()

    @JvmStatic
    fun pauseOnUnplug(c: Context): Boolean = MainActivity.prefs(c).getBoolean(PREF_UNPLUG, true)

    @JvmStatic
    fun resumeAfterFocus(c: Context): Boolean = MainActivity.prefs(c).getBoolean(PREF_RESUME, true)

    // ---------------------------------------------------------------- audio focus
    /** Asks for the audio focus for music (on-device songs, and the in-app Spotify player when it starts playing). */
    @JvmStatic
    fun requestFocus(c: Context): Boolean {
        val app = c.applicationContext
        val m = am ?: (app.getSystemService(Context.AUDIO_SERVICE) as AudioManager).also { am = it }
        val f = focus ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setOnAudioFocusChangeListener { ch -> onFocusChange(app, ch) }
            .build().also { focus = it }
        resumeOnGain = false
        return m.requestAudioFocus(f) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    /** Gives the focus back (the on-device player stopped for Spotify elsewhere). */
    @JvmStatic
    fun abandonFocus() {
        resumeOnGain = false
        val f = focus ?: return
        try { am?.abandonAudioFocusRequest(f) } catch (_: Exception) {}
    }

    /** The decision for a focus change, apart from doing it (tests). Returns "pause", "resume" or null. */
    @JvmStatic
    fun focusAction(change: Int, playing: Boolean, owns: Boolean, pausedByFocus: Boolean, resumeOn: Boolean): String? = when (change) {
        AudioManager.AUDIOFOCUS_LOSS, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> if (playing && owns) "pause" else null
        AudioManager.AUDIOFOCUS_GAIN -> if (pausedByFocus && resumeOn && !playing && owns) "resume" else null
        else -> null
    }

    private fun onFocusChange(c: Context, change: Int) {
        Spotify.MAIN.post {
            val a = focusAction(change, Player.playing, ownsSound(), resumeOnGain, resumeAfterFocus(c))
            when (a) {
                "pause" -> {
                    pauseNow()
                    // a call or a prompt: it hands the focus back when it ends; another music app (LOSS) doesn't
                    resumeOnGain = change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                }
                "resume" -> {
                    resumeOnGain = false
                    Player.toggle()
                }
                else -> if (change == AudioManager.AUDIOFOCUS_LOSS) resumeOnGain = false
            }
        }
    }

    /** Pauses whatever this device plays (no fade: the other sound is starting now). */
    private fun pauseNow() {
        if (Player.local()) LocalMusic.pauseNow()
        else if (SpotifyWeb.active() && Player.playing) Player.toggle()
    }

    // ---------------------------------------------------------------- headphones unplugged
    private var noisy: BroadcastReceiver? = null

    /** Listens while the playback service runs (it runs while this device plays). */
    @JvmStatic
    fun register(c: Context) {
        if (noisy != null) return
        val r = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, i: Intent) {
                if (i.action != AudioManager.ACTION_AUDIO_BECOMING_NOISY) return
                if (!pauseOnUnplug(ctx) || !Player.playing || !ownsSound()) return
                resumeOnGain = false
                pauseNow()
            }
        }
        try {
            c.applicationContext.registerReceiver(r, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
            noisy = r
        } catch (_: Exception) {}
    }

    @JvmStatic
    fun unregister(c: Context) {
        val r = noisy ?: return
        noisy = null
        try { c.applicationContext.unregisterReceiver(r) } catch (_: Exception) {}
    }
}

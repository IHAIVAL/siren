package com.oneuibook.siren.next.playback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager

/**
 * Audio focus for sound this phone makes (the in-app Spotify device plays inside a WebView, which holds none itself):
 * a call or another player pauses it, a short prompt ducks it, and it resumes after a short loss if it was playing.
 */
class AudioFocus(context: Context, private val pause: () -> Unit, private val resume: () -> Unit, private val level: (Float) -> Unit) {
    private val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var held = false
    private var resumeOnGain = false

    private val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
        .setOnAudioFocusChangeListener { change ->
            com.oneuibook.siren.next.ci.Ci.note("focus change=$change held=$held")
            when (change) {
                AudioManager.AUDIOFOCUS_LOSS -> { held = false; resumeOnGain = false; pause() }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> { resumeOnGain = true; pause() }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> level(DUCK)
                AudioManager.AUDIOFOCUS_GAIN -> { level(1f); if (resumeOnGain) { resumeOnGain = false; resume() } }
            }
        }
        .build()

    /** Playback started here. */
    fun gain(): Boolean {
        if (held) return true
        held = am.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        com.oneuibook.siren.next.ci.Ci.note("focus asked, granted=$held")
        return held
    }

    /** Paused: let go, unless the pause was this class's own for a short loss (it resumes on gain). */
    fun pausedHere() { if (!resumeOnGain) abandon() }

    /** The sound moved to another device, or nothing plays. */
    fun abandon() {
        resumeOnGain = false
        if (!held) return
        am.abandonAudioFocusRequest(request)
        com.oneuibook.siren.next.ci.Ci.note("focus let go")
        held = false
    }

    companion object { const val DUCK = 0.2f }
}

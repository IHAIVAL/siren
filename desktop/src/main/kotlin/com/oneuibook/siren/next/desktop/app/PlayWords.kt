package com.oneuibook.siren.next.desktop.app

import android.content.Context
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.spotify.PlayReasons
import com.oneuibook.siren.next.spotify.SpotifyPlayback

/** A play the user asked for went nowhere: why in the user's words (the phone's SirenApp.sayProblem). */
internal fun Context.wordsOf(p: SpotifyPlayback.Problem): String = when (p.code) {
    0 -> getString(R.string.play_failed_device)
    SpotifyPlayback.NO_SOUND -> getString(R.string.pc_no_sound, p.detail.ifBlank { getString(R.string.play_no_sound_unknown) })
    SpotifyPlayback.REMOTE_GONE -> getString(R.string.play_remote_gone, p.detail)
    SpotifyPlayback.STARTING -> getString(R.string.play_starting)
    SpotifyPlayback.TRANSFER_FAILED -> playWhy(-1, p.reason, p.message)?.let { getString(R.string.play_transfer_failed_why, p.detail, it) } ?: getString(R.string.play_transfer_failed, p.detail)
    else -> playWhy(p.code, p.detail, p.message)?.let { getString(R.string.play_failed_why, it) }
        ?: getString(R.string.play_failed_code, listOf(p.code.toString(), p.detail).filter { it.isNotBlank() }.joinToString(" "))
}

/** Spotify's reason in words; null: not one Siren knows. */
internal fun Context.playWhy(code: Int, reason: String, message: String): String? = when (PlayReasons.kind(code, reason, message)) {
    PlayReasons.Kind.NOT_CONTROLLABLE -> R.string.why_not_controllable
    PlayReasons.Kind.PREMIUM -> R.string.why_premium
    PlayReasons.Kind.RATE_LIMITED -> R.string.why_rate_limited
    PlayReasons.Kind.NO_DEVICE -> R.string.why_no_device
    PlayReasons.Kind.CANT_PLAY_THIS -> R.string.why_cant_play_this
    PlayReasons.Kind.NO_MORE_SONGS -> R.string.why_no_more_songs
    PlayReasons.Kind.SIGNED_OUT -> R.string.why_signed_out
    else -> null
}?.let(::getString)

package com.oneuibook.siren.next.playback

import android.content.Intent
import android.view.KeyEvent

/**
 * Media keys that reach this device's session while it only shows another device's song (user 01-02 "갤럭시 버즈 루프",
 * "와리가리"; self-test reports 48 and 49 of 27.0102.1). The Buds are connected to both devices at once. Every time the
 * phone began to play, a pause key came to the tablet, whose session showed the phone's song as playing: the tablet
 * handed it on over the link, and the phone stopped half a second after its start (five times of five; the phone's own
 * session got no key at all). A key that Bluetooth or the system sends to a device is meant for the sound of that
 * device, and here there is none.
 *
 * So play, pause and stop by such a key are not handed on to the device that plays. What the user presses on something
 * they see still is: Siren's own buttons, the media card and the lock screen (they come as the session's commands, not
 * as keys), Siren's notification (this app), a remote or widget app (an app's own package and uid: Good Lock's remote,
 * KWGT), a watch, and the keys for the next and the last song.
 */
object RemoteKeys {
    /** Whether [keyCode] from [sender] (package; null: not known) with [uid] does what it says. [remote]: the song shown plays on another device. */
    fun passes(remote: Boolean, keyCode: Int, sender: String?, uid: Int): Boolean = !remote || keyCode !in STARTS_OR_STOPS || !ofTheSystem(sender, uid)

    /** Bluetooth (the Buds, a car, a keyboard) and the system itself (a wired button), not an app the user pressed in. */
    fun ofTheSystem(sender: String?, uid: Int): Boolean =
        uid < 0 || uid % PER_USER < FIRST_APP_UID || sender.isNullOrEmpty() || sender == "android" || sender == LEGACY || sender.contains("bluetooth", ignoreCase = true)

    /**
     * A media key at the session, before Media3 makes a command of it (which would name this app as its sender, as the
     * reports' "session pause from <this app>" did). Writes who sent what; true: done with, nothing is to follow.
     */
    fun taken(remote: Boolean, sender: String?, uid: Int, intent: Intent): Boolean {
        @Suppress("DEPRECATION")
        val k = intent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT) ?: return false
        val passes = passes(remote, k.keyCode, sender, uid)
        if (k.action == KeyEvent.ACTION_DOWN && k.repeatCount == 0) {
            val line = "key " + name(k.keyCode) + " from " + (sender ?: "?") + (if (ofTheSystem(sender, uid)) " (system)" else "") +
                if (passes) "" else ", not handed on: the song plays on another device"
            EventLogs.mediaKeys.add(line)
            if (remote) EventLogs.buds.add(line)
        }
        return !passes
    }

    fun name(keyCode: Int): String = when (keyCode) {
        KeyEvent.KEYCODE_MEDIA_PLAY -> "PLAY"
        KeyEvent.KEYCODE_MEDIA_PAUSE -> "PAUSE"
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> "PLAY_PAUSE"
        KeyEvent.KEYCODE_HEADSETHOOK -> "HEADSETHOOK"
        KeyEvent.KEYCODE_MEDIA_STOP -> "STOP"
        KeyEvent.KEYCODE_MEDIA_NEXT -> "NEXT"
        KeyEvent.KEYCODE_MEDIA_PREVIOUS -> "PREVIOUS"
        else -> keyCode.toString()
    }

    /** Media3's name for a caller the system did not name (MediaSession.ControllerInfo.LEGACY_CONTROLLER_PACKAGE_NAME). */
    private const val LEGACY = "android.media.session.MediaController"
    /** android.os.Process.FIRST_APPLICATION_UID, and the step between users' uids. */
    private const val FIRST_APP_UID = 10_000
    private const val PER_USER = 100_000
    private val STARTS_OR_STOPS = setOf(KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
        KeyEvent.KEYCODE_HEADSETHOOK, KeyEvent.KEYCODE_MEDIA_STOP)
}

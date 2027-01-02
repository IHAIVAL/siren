package com.oneuibook.siren.next.playback

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper

/**
 * What Android may read on this phone as "an app plays", and the Bluetooth outputs that came and went, on one clock
 * ([EventLogs.buds]): after the user's Buds went over to a device that did not sound (01-02), its self-test says what
 * Siren did there just before. It only listens. The clip, the web player's unlock, the lyric video and the headphones
 * that are gone are written where they happen. Everything on the main thread.
 */
object BudsSigns {
    private val log get() = EventLogs.buds
    /** What the session's player says now, also while no session is there to say it. */
    private var said = ""
    private var open = false
    private var front = false
    /** A Bluetooth output just came to this phone (버즈 진단 waits for it). */
    var came: (() -> Unit)? = null

    /** What the session says now, in words; null: there is none. */
    val sessionNow: String? get() = if (open) said else null

    /** The session's player says [words] from now on. */
    fun session(words: String) {
        if (words == said) return
        said = words
        if (open) log.add("session $words")
    }
    fun opened() { open = true; log.add("session opened, $said") }
    fun closed() {
        if (front) log.add("foreground service gone")
        open = false; front = false
        log.add("session closed")
    }

    /** Media3 wants the session's service in the foreground, or no longer. */
    fun foreground(on: Boolean) {
        if (on == front) return
        front = on
        log.add(if (on) "foreground service asked for" else "foreground service let go")
    }
    /** Android did not let it. */
    fun refused() { front = false; log.add("foreground service refused (off screen)") }

    private val ear = object : AudioDeviceCallback() {
        private var first = true
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>?) {
            val kinds = added.orEmpty().mapNotNull(::kind).distinct()
            // (the first call tells what is there already)
            val already = first; first = false
            if (kinds.isEmpty()) return
            log.add("Bluetooth output " + (if (already) "here at start: " else "came: ") + kinds.joinToString(", "))
            if (!already) came?.invoke()
        }
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>?) {
            val kinds = removed.orEmpty().mapNotNull(::kind).distinct()
            if (kinds.isNotEmpty()) log.add("Bluetooth output left: " + kinds.joinToString(", "))
        }
    }

    fun listen(c: Context) { runCatching { audio(c)?.registerAudioDeviceCallback(ear, Handler(Looper.getMainLooper())) } }

    /** A Bluetooth output is on this phone now. */
    fun here(c: Context): Boolean = runCatching { audio(c)?.getDevices(AudioManager.GET_DEVICES_OUTPUTS).orEmpty().any { kind(it) != null } }.getOrDefault(false)

    private fun audio(c: Context) = c.getSystemService(AudioManager::class.java)

    /** The kind of a Bluetooth output for music, never its name; null: anything else, a microphone too. */
    private fun kind(d: AudioDeviceInfo): String? = if (d.isSource && !d.isSink) null else when (d.type) {
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "A2DP"
        AudioDeviceInfo.TYPE_BLE_HEADSET -> "LE headset"
        AudioDeviceInfo.TYPE_BLE_SPEAKER -> "LE speaker"
        else -> null
    }
}

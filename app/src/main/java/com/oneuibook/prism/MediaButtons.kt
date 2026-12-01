package com.oneuibook.prism

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.view.KeyEvent

/**
 * The app's media button receiver (user 2026-12-01: "KWGT에서 사이렌 잡히게"). Music widgets such as KWGT list the
 * apps that declare one as music players, and send play / pause / next / previous to the one the user picks. While
 * something is loaded the keys go the notification's way (Player); with nothing loaded they are ignored.
 */
class MediaButtons : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent?) {
        if (i?.action != Intent.ACTION_MEDIA_BUTTON) return
        @Suppress("DEPRECATION")
        val k = i.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT) ?: return
        if (k.action != KeyEvent.ACTION_DOWN || k.repeatCount > 0) return
        val a = action(k.keyCode, Player.playing) ?: return
        if (Player.track == null) return
        when (a) {
            "toggle" -> Player.toggle()
            "next" -> Player.next()
            "prev" -> Player.prev()
        }
    }

    companion object {
        /** What a key does ("toggle", "next", "prev"), or null. Pure, for tests. */
        @JvmStatic
        fun action(keyCode: Int, playing: Boolean): String? = when (keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK -> "toggle"
            KeyEvent.KEYCODE_MEDIA_PLAY -> if (playing) null else "toggle"
            KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_STOP -> if (playing) "toggle" else null
            KeyEvent.KEYCODE_MEDIA_NEXT -> "next"
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> "prev"
            else -> null
        }
    }
}

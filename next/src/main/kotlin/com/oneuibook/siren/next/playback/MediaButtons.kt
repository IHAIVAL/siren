package com.oneuibook.siren.next.playback

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.view.KeyEvent
import com.oneuibook.siren.next.SirenApp

/**
 * Media keys sent to the app from outside (2.0.0 item 20, user "굿락 리모컨은 아직 안됨"): 0.20.0 had this receiver
 * (MediaButtons.kt, "media keys from other apps"), Next had none, so a remote that sends MEDIA_BUTTON to the app's
 * receiver (Good Lock's One Hand Operation+ remote, music widgets such as KWGT; the notification's ⏸ goes to the
 * session and worked) reached nothing. Media3 also names it to the system as the session's media button receiver.
 * While a song is loaded the keys go where the notification's do ([PlayRouter]); with none they are ignored (no
 * playback resumption). Media3's own MediaButtonReceiver is not used: it drops every key but ▶ on Android 8+.
 */
class MediaButtons : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent?) {
        if (i?.action != Intent.ACTION_MEDIA_BUTTON) return
        @Suppress("DEPRECATION")
        val k = i.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT) ?: return
        if (k.action != KeyEvent.ACTION_DOWN || k.repeatCount > 0) return
        val app = c.applicationContext as? SirenApp ?: return
        val st = app.store.value
        val a = action(k.keyCode, st.playback.playing)
        log?.invoke(k.keyCode, a)
        EventLogs.mediaKeys.add("key " + KeyEvent.keyCodeToString(k.keyCode) + " → " + (if (st.track == null) "no song, ignored" else a?.name ?: "nothing (already so)"))
        if (a == null || st.track == null) return
        when (a) {
            Action.TOGGLE -> app.play.toggle()
            Action.NEXT -> app.play.next()
            Action.PREVIOUS -> app.play.previous()
        }
    }

    enum class Action { TOGGLE, NEXT, PREVIOUS }

    companion object {
        /** The self-test's record of the keys that came (key code, what was done; null: nothing). */
        @Volatile var log: ((Int, Action?) -> Unit)? = null

        /** What a key does, or null (old MediaButtons.action). Pure, for tests. */
        fun action(keyCode: Int, playing: Boolean): Action? = when (keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK -> Action.TOGGLE
            KeyEvent.KEYCODE_MEDIA_PLAY -> if (playing) null else Action.TOGGLE
            KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_STOP -> if (playing) Action.TOGGLE else null
            KeyEvent.KEYCODE_MEDIA_NEXT -> Action.NEXT
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> Action.PREVIOUS
            else -> null
        }
    }
}

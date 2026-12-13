package com.oneuibook.siren.next.spotify

/**
 * 2.8.7 (user 12-13 "커넥트로 타기기에 보낸 후 곡 넘어갔을때 상단바에서 안바뀌는게 그대로네"; first said 12-09, 2.5.0 round C1):
 * the phone that sent the playback to another Connect device keeps its media session, so the status bar's, the lock
 * screen's and the widget's song is the store's. C1 kept the session; but the store itself heard of the other device's
 * next song only from the activity's poll, which stops with the app off screen (MainActivity.onStop), so the card kept
 * the song of the last answer until the app was opened again.
 *
 * This asks on while the app is off screen and the phone's screen is on (someone can see the card): after [pollMs],
 * the app-on-screen rule itself (just after the song's end, at most 90 s apart; 0: nothing to follow, the phone did
 * not send the playback away or plays itself). With the screen off nothing is asked; as it comes on, once at once.
 * Everything on the main thread; [later] runs a task after a delay there, [cancel] takes it back.
 */
class AwayFollow(
    private val pollMs: () -> Long,
    private val ask: (force: Boolean) -> Unit,
    private val later: (Long, Runnable) -> Unit,
    private val cancel: (Runnable) -> Unit,
) {
    private var appOnScreen = true
    private var screenOn = true
    private var armed = false
    private val tick = Runnable { armed = false; step(first = false, now = true) }

    /** The app's own window came on screen or left it (on screen the activity's own poll asks). */
    fun app(onScreen: Boolean) { appOnScreen = onScreen; cancel(tick); armed = false; step(first = true, now = false) }

    /** The phone's screen went on or off: on, the card is brought up to date at once. */
    fun screen(on: Boolean) { screenOn = on; cancel(tick); armed = false; step(first = true, now = on) }

    /** The player's state changed: with nothing waiting (nothing was there to follow), looked at again. */
    fun changed() { if (!armed) step(first = true, now = false) }

    private fun step(first: Boolean, now: Boolean) {
        if (appOnScreen || !screenOn) return
        val ms = pollMs()
        if (ms <= 0L) return
        if (now) ask(first)
        armed = true
        later(ms, tick)
    }
}

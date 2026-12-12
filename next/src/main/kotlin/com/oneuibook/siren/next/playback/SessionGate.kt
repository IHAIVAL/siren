package com.oneuibook.siren.next.playback

import com.oneuibook.siren.next.state.PlayerState

/**
 * When the app holds a media session (its notification, the status bar's and lock screen's card, the Now Bar).
 *
 * 2.5.0 round C1 (user 12-09: sent to a Connect device, the status bar's song stayed the old one as the songs went on):
 * the session stays while a remote Connect device plays, its songs from the store as for this phone's sound. It is a
 * local session (no remote volume of its own, [StorePlayer] keeps Media3's local device info), so the volume keys stay
 * the phone's own, as the old rule of no session there wanted. Was: none while the output was a Connect device, and the
 * card the system kept was never brought up to date.
 */
object SessionGate {
    /** A session for [s]: whenever a song is there, unless sessions are [off] (the tests). */
    fun wanted(s: PlayerState, off: Boolean): Boolean = s.track != null && !off
}

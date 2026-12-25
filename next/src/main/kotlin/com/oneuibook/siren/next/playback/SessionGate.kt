package com.oneuibook.siren.next.playback

import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.PlayerState

/**
 * When the app holds a media session (its notification, the status bar's and lock screen's card, the Now Bar): whenever
 * the phone shows a song that is live, as a remote too. User 12-25, with two cards on the phone as the tablet's remote
 * ("위에게 나오고", "아래건 없아도 되는데"): the media card is what a remote shows, and the only one.
 *
 * Before: none for a device only found playing (b83 item 11, user 12-12: the Buds went over to a tablet that showed the
 * phone's song as its own playback), an ordinary notification in its place (12-23). What the session says now is that the
 * sound is not here ([StorePlayer.deviceOf]); the volume keys stay the phone's own by it.
 */
object SessionGate {
    /**
     * A session for [s]: a song there, unless sessions are [off] (the tests), that plays on this phone, on a Connect
     * device this phone sent it to ([sentFromHere], this run of the app; 2.5.0 round C1), or on a device found playing
     * for as long as that is live ([foundLive], [RemoteCard]). Another Siren is never "sent to": it tells what it plays,
     * and is gone when it is out of reach.
     */
    fun wanted(s: PlayerState, off: Boolean, sentFromHere: Boolean = false, foundLive: Boolean = false): Boolean =
        s.track != null && !off && (!s.output.remote || foundLive || (sentFromHere && s.output.kind == OutputDevice.Kind.CONNECT))
}

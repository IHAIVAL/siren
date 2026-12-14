package com.oneuibook.siren.next.link

/**
 * 2.10.3 (user 12-14, S20 → Tab → Fold: "그 후론 재생기기 안넘겨지고 s20에서만 나옴", "넘어갈때마다 … 처음부터 재생됨";
 * card "Spotify 넘기기로"): how a hand-over between the user's Sirens goes, pure so it is tested without a phone.
 */
object LinkHand {
    /**
     * A Spotify song goes over as a Spotify transfer to the other Siren's own player ([Peer.spotifyDevice]): Spotify keeps
     * the place, the queue and the shuffle, in one request. Only when that Siren's player is not there yet (no device id)
     * is the song list sent instead ([LinkHub.take]). Never to this device's own player ([own]).
     */
    fun bySpotify(owner: String, peerDevice: String, own: String?): Boolean =
        owner == LinkSession.SPOTIFY && peerDevice.isNotEmpty() && peerDevice != own

    /**
     * User 12-14 "재생기기 넘어갈때 다른 기기에서도 실시간으로 바뀌질 않음": another Siren started or stopped playing, or
     * plays another song, so Spotify's playback may have moved: true when [now] differs so from [before] (by device id;
     * a device coming or going alone is not a change of playback).
     */
    fun playbackMoved(before: List<Peer>, now: List<Peer>): Boolean {
        val was = before.associateBy { it.id }
        return now.any { p -> was[p.id]?.let { o -> o.playing != p.playing || (p.playing && o.title != p.title) } == true }
    }
}

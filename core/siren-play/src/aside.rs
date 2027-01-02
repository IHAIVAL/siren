//! The preview feed's short sounds are not this player's (docs/PREVIEW_FEED_PLAN.md 2.4): the song that plays here steps
//! aside for them, fading out, and comes back when the feed is left. Its queue, its place and what is written down of it
//! stay as they are.

use crate::Brain;

impl Brain {
    /// The feed is to sound: the song playing on this device fades out as a soft pause does, and shows as paused
    /// at once. Another device plays on.
    pub fn step_aside(&mut self) {
        let (playing, song) = self
            .store
            .with(|s| (s.playback.playing, s.track.as_ref().map(|t| t.id.clone())));
        if !playing || self.book.host.remote() {
            return;
        }
        self.pauses();
        let stopped = if self.phone_owns() {
            self.phone_fade_out();
            true
        } else {
            self.book.spotify.as_ref().is_some_and(|s| s.fade_out_here())
        };
        self.aside = song.filter(|_| stopped);
    }

    /// The feed was left: the song that stopped for it plays on, if it is still the one that stands there.
    pub fn step_back(&mut self) {
        let song = self.aside.take();
        let (playing, shown) = self
            .store
            .with(|s| (s.playback.playing, s.track.as_ref().map(|t| t.id.clone())));
        if song.is_some() && song == shown && !playing {
            self.toggle();
        }
    }

    /// It is not the feed any more that keeps the song from playing: the user started it, the headphones were pulled out,
    /// another app plays. It does not come back by itself.
    pub fn stay_aside(&mut self) {
        self.aside = None;
    }
}

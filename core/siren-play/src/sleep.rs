//! The sleep timer: stops the music after some minutes, or when the playing song ends. Its last seconds fade out when the
//! sound is this phone's; another device is only paused.

use crate::state::OutputKind;
use crate::{Brain, Due};

pub const FADE_MS: i64 = 8_000;
const STEP_MS: i64 = 100;
/// The time left is looked at this often until the fade.
const WAIT_MS: i64 = 30_000;
/// The playing song is looked at this often while its end is waited for.
const LOOK_MS: i64 = 1000;
/// The level is full again this long after the pause, so the next play is not silent.
const FULL_AFTER_MS: i64 = 600;

/// The level over the fade, given the time left (1: full, 0: silent).
pub fn fade_level(left_ms: i64) -> f32 {
    (left_ms as f32 / FADE_MS as f32).clamp(0.0, 1.0)
}

#[derive(Default)]
pub(crate) struct Sleep {
    /// When the music stops, 0: no timed stop.
    pub(crate) ends_at: i64,
    /// Stop when the song playing now ends.
    pub(crate) end_of_song: bool,
    song: Option<String>,
    fading: bool,
    /// What an older setting put off is stale.
    set: u32,
}

impl Brain {
    pub fn sleep_in(&mut self, minutes: i32) {
        self.sleep_off();
        let now = self.shell.clock();
        self.sleep.ends_at = now + i64::from(minutes) * 60_000;
        self.sleep_wait(self.sleep.ends_at - now);
    }

    /// Until the fade, in steps: what the shell puts off stands still while a phone's processor sleeps, the clock does not.
    fn sleep_wait(&mut self, left: i64) {
        let wait = (left - FADE_MS).clamp(0, WAIT_MS);
        self.later(wait, Due::SleepFade(self.sleep.set));
    }

    pub fn sleep_at_end(&mut self) {
        self.sleep_off();
        self.sleep.end_of_song = true;
        self.sleep.song = self.shown();
        self.later(LOOK_MS, Due::SleepLook(self.sleep.set));
        // (a song already handed to the player to follow gaplessly would start: dropped)
        self.phone_queue_changed();
    }

    pub fn sleep_off(&mut self) {
        self.sleep.set += 1;
        if self.sleep.fading {
            self.level(1.0);
        }
        self.sleep = Sleep {
            set: self.sleep.set,
            ..Sleep::default()
        };
    }

    fn shown(&self) -> Option<String> {
        self.store.with(|s| s.track.as_ref().map(|t| t.id.clone()))
    }

    fn sleep_pause(&mut self) {
        if self.store.with(|s| s.playback.playing) {
            self.toggle();
        }
    }

    /// The sleep timer stops at this song's end: nothing is started early.
    pub(crate) fn holds_next(&self) -> bool {
        self.sleep.end_of_song || self.shell.holds_next()
    }

    /// A song of a player that knows its own end is over: true when the timer waited for that, and the timer is over too.
    pub(crate) fn sleep_takes_end(&mut self) -> bool {
        let waited = self.sleep.end_of_song;
        if waited {
            self.sleep_off();
        }
        waited
    }

    /// The song changed while the end of the one that played was waited for: stop now.
    pub(crate) fn sleep_look(&mut self, set: u32) {
        if set != self.sleep.set || !self.sleep.end_of_song {
            return;
        }
        let id = self.shown();
        if id.is_some() && id != self.sleep.song {
            self.sleep_off();
            self.sleep_pause();
        } else {
            self.later(LOOK_MS, Due::SleepLook(set));
        }
    }

    pub(crate) fn sleep_fade(&mut self, set: u32) {
        if set != self.sleep.set || self.sleep.ends_at <= 0 {
            return;
        }
        let left = self.sleep.ends_at - self.shell.clock();
        if left > FADE_MS {
            self.sleep_wait(left);
            return;
        }
        if left > 0 {
            self.sleep.fading = true;
            // (another device's volume stays as the user set it)
            if self.store.with(|s| s.output.kind) != OutputKind::Connect {
                self.level(fade_level(left));
            }
            self.later(STEP_MS, Due::SleepFade(set));
            return;
        }
        let faded = std::mem::take(&mut self.sleep.fading);
        self.sleep.ends_at = 0;
        self.sleep_pause();
        if faded {
            self.later(FULL_AFTER_MS, Due::FullLevel);
        }
    }
}

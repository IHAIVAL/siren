//! Samples on their way to the sound callback, and how many of them were heard: what of an output is the same on every
//! system. The callback's side ([`Feed::fill`]) takes no lock and no memory.

use crate::ring::Ring;
use std::sync::atomic::{AtomicU32, AtomicU64, Ordering::Relaxed};
use std::time::Duration;

pub(crate) const CHANNELS: usize = 2;

pub(crate) struct Feed {
    ring: Ring,
    rate: u32,
    /// What the callback was handed last: its first frame, how many, and when that one is heard (µs of [`Feed::fill`]'s
    /// clock).
    from: AtomicU64,
    count: AtomicU64,
    heard_at: AtomicU64,
    /// µs, 0 for not yet
    first_sound: AtomicU64,
    pub(crate) burst: AtomicU32,
    pub(crate) gaps: AtomicU32,
}

impl Feed {
    /// Room for `ahead_ms` of sound.
    pub(crate) fn new(rate: u32, ahead_ms: u32) -> Self {
        let frames = (rate as usize * ahead_ms as usize / 1000).max(1);
        Self {
            ring: Ring::new(frames * CHANNELS),
            rate,
            from: AtomicU64::new(0),
            count: AtomicU64::new(0),
            heard_at: AtomicU64::new(0),
            first_sound: AtomicU64::new(0),
            burst: AtomicU32::new(0),
            gaps: AtomicU32::new(0),
        }
    }

    /// Takes the frames there is room for; how many. One thread only, the one that calls [`Feed::clear`].
    pub(crate) fn write(&self, samples: &[f32]) -> u32 {
        (self.ring.push(samples.iter().copied()) / CHANNELS) as u32
    }

    /// What waits is not played any more.
    pub(crate) fn clear(&self) {
        self.ring.clear();
    }

    /// The next sound for the callback, which was called at `now` and is heard `way` later. (On the system's real-time
    /// thread: atomics only.)
    pub(crate) fn fill(&self, out: &mut [f32], now: Duration, way: Duration) {
        let (from, real) = self.ring.pull(out);
        self.burst.store((out.len() / CHANNELS) as u32, Relaxed);
        let started = self.first_sound.load(Relaxed) > 0;
        if real == 0 {
            // (nothing plays: the output runs on for a moment before it rests)
            return;
        }
        if started && real < out.len() {
            self.gaps.fetch_add(1, Relaxed);
        }
        if !started {
            self.first_sound.store((now.as_micros() as u64).max(1), Relaxed);
        }
        self.from.store((from / CHANNELS) as u64, Relaxed);
        self.count.store((real / CHANNELS) as u64, Relaxed);
        self.heard_at.store((now + way).as_micros() as u64, Relaxed);
    }

    /// How many of the frames written were heard at `now`; what was cleared counts as heard.
    pub(crate) fn heard(&self, now: Duration) -> u64 {
        let (from, count) = (self.from.load(Relaxed), self.count.load(Relaxed));
        let since = now.as_micros() as i64 - self.heard_at.load(Relaxed) as i64;
        let played = from as i64 + (since * i64::from(self.rate) / 1_000_000).min(count as i64);
        (played.max(0) as u64).max((self.ring.cleared() / CHANNELS) as u64)
    }

    pub(crate) fn first_sound_ms(&self) -> Option<f64> {
        Some(self.first_sound.load(Relaxed))
            .filter(|us| *us > 0)
            .map(|us| us as f64 / 1000.0)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    const MS: fn(u64) -> Duration = Duration::from_millis;

    #[test]
    fn frames_are_heard_as_they_come_out_not_as_they_are_taken() {
        let f = Feed::new(1000, 100);
        assert_eq!(f.heard(MS(5)), 0);
        assert_eq!(f.write(&[0.5; 2 * 60]), 60);
        let mut out = [0.0; 2 * 10];
        f.fill(&mut out, MS(100), MS(30));
        assert_eq!(f.heard(MS(110)), 0, "still on its way");
        assert_eq!(f.heard(MS(134)), 4);
        assert_eq!(f.heard(MS(500)), 10, "no more than it was handed");
        f.fill(&mut out, MS(110), MS(30));
        assert_eq!(f.heard(MS(134)), 4, "the ones before are still to be heard");
        assert_eq!(f.heard(MS(145)), 15);
        assert_eq!((f.first_sound_ms(), f.gaps.load(Relaxed)), (Some(100.0), 0));
    }

    #[test]
    fn what_is_cleared_is_silent_and_done_with() {
        let f = Feed::new(1000, 100);
        f.write(&[0.5; 2 * 60]);
        let mut out = [0.0; 2 * 10];
        f.fill(&mut out, MS(0), MS(0));
        f.clear();
        assert_eq!(f.heard(MS(1)), 60);
        assert_eq!(f.write(&[0.25; 2 * 100]), 100, "all its room is free at once");
        f.fill(&mut out, MS(10), MS(0));
        assert_eq!(out, [0.25; 20]);
        assert_eq!(f.heard(MS(15)), 65);
    }

    #[test]
    fn running_dry_counts_once_a_time_and_an_end_does_not() {
        let f = Feed::new(1000, 100);
        f.write(&[0.5; 2 * 15]);
        let mut out = [9.0; 2 * 10];
        for t in [0, 10, 20, 30] {
            f.fill(&mut out, MS(t), MS(0));
        }
        assert_eq!(f.gaps.load(Relaxed), 1);
        assert_eq!(out, [0.0; 20]);
        assert_eq!(f.heard(MS(99)), 15);
    }
}

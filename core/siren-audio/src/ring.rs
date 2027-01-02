//! The two queues between the threads that prepare the sound and the one that must never wait for them: one writer, one
//! reader, no lock.

use std::cell::UnsafeCell;
use std::mem::MaybeUninit;
use std::sync::Arc;
use std::sync::atomic::{AtomicU32, AtomicU64, AtomicUsize, Ordering::*};

/// Decoded frames, left and right in turn. The writer is a song's decoding thread, the reader the mixer.
pub(crate) struct Frames {
    data: Box<[AtomicU32]>,
    room: u64,
    /// So many of the frames taken last are not written over: the reader can go [`Frames::back`] to them.
    keep: u64,
    written: AtomicU64,
    read: AtomicU64,
    /// How far `read` was before it went back. Only the reader looks at it.
    top: AtomicU64,
}

impl Frames {
    pub fn new(frames: usize) -> Self {
        Self::keeping(frames, 0)
    }

    /// Room for `frames`, and for `keep` more that were taken already.
    pub fn keeping(frames: usize, keep: usize) -> Self {
        let room = frames + keep;
        Self {
            data: std::iter::repeat_with(|| AtomicU32::new(0)).take(room * 2).collect(),
            room: room as u64,
            keep: keep as u64,
            written: AtomicU64::new(0),
            read: AtomicU64::new(0),
            top: AtomicU64::new(0),
        }
    }

    pub fn waiting(&self) -> u64 {
        self.written.load(Acquire) - self.read.load(Acquire)
    }

    pub fn space(&self) -> u64 {
        (self.room - self.keep).saturating_sub(self.waiting())
    }

    /// Takes as many of `frames` as there is space for, and says how many that is.
    pub fn push(&self, frames: &[f32]) -> usize {
        let n = (frames.len() as u64 / 2).min(self.space());
        let at = self.written.load(Relaxed);
        for (i, f) in frames.as_chunks::<2>().0.iter().take(n as usize).enumerate() {
            let s = self.slot(at + i as u64);
            self.data[s].store(f[0].to_bits(), Relaxed);
            self.data[s + 1].store(f[1].to_bits(), Relaxed);
        }
        self.written.store(at + n, Release);
        n as usize
    }

    /// Calls `each` with the next `n` frames, which must be waiting.
    pub fn take(&self, n: usize, mut each: impl FnMut(usize, f32, f32)) {
        let at = self.read.load(Relaxed);
        for i in 0..n {
            let s = self.slot(at + i as u64);
            each(
                i,
                f32::from_bits(self.data[s].load(Relaxed)),
                f32::from_bits(self.data[s + 1].load(Relaxed)),
            );
        }
        self.read.store(at + n as u64, Release);
    }

    /// The reader goes back by `n` frames, or by as many of them as are kept; says how many that is.
    pub fn back(&self, n: u64) -> u64 {
        let at = self.read.load(Relaxed);
        let top = self.top.load(Relaxed).max(at);
        // (the writer may have seen `read` at `top`, and written up to `keep` frames short of a whole round after it)
        let n = n.min(at).min(self.keep.saturating_sub(top - at));
        self.top.store(top, Relaxed);
        self.read.store(at - n, Release);
        n
    }

    fn slot(&self, frame: u64) -> usize {
        (frame % self.room) as usize * 2
    }
}

struct Shared<T> {
    slots: Box<[UnsafeCell<MaybeUninit<T>>]>,
    pushed: AtomicUsize,
    popped: AtomicUsize,
}

// SAFETY: a slot is touched by one side at a time: the pusher before it moves `pushed` past it, the popper after that
// and until it moves `popped` past it.
unsafe impl<T: Send> Sync for Shared<T> {}
// SAFETY: the slots own their values, which may change threads.
unsafe impl<T: Send> Send for Shared<T> {}

impl<T> Drop for Shared<T> {
    fn drop(&mut self) {
        let end = *self.pushed.get_mut();
        for i in *self.popped.get_mut()..end {
            let i = i % self.slots.len();
            // SAFETY: pushed and not popped, so it holds a value; nobody else is left to take it.
            unsafe { self.slots[i].get_mut().assume_init_drop() };
        }
    }
}

pub(crate) struct Pusher<T>(Arc<Shared<T>>);
pub(crate) struct Popper<T>(Arc<Shared<T>>);

/// A queue of `len` values at most.
pub(crate) fn queue<T: Send>(len: usize) -> (Pusher<T>, Popper<T>) {
    let s = Arc::new(Shared {
        slots: std::iter::repeat_with(|| UnsafeCell::new(MaybeUninit::uninit()))
            .take(len)
            .collect(),
        pushed: AtomicUsize::new(0),
        popped: AtomicUsize::new(0),
    });
    (Pusher(s.clone()), Popper(s))
}

impl<T> Pusher<T> {
    pub fn space(&self) -> usize {
        self.0.slots.len() - (self.0.pushed.load(Relaxed) - self.0.popped.load(Acquire))
    }

    /// Hands `v` back when the queue is full.
    pub fn push(&mut self, v: T) -> Result<(), T> {
        if self.space() == 0 {
            return Err(v);
        }
        let at = self.0.pushed.load(Relaxed);
        // SAFETY: there is space, so the popper is done with this slot and does not look at it before `pushed` moves.
        unsafe { (*self.0.slots[at % self.0.slots.len()].get()).write(v) };
        self.0.pushed.store(at + 1, Release);
        Ok(())
    }
}

impl<T> Popper<T> {
    pub fn pop(&mut self) -> Option<T> {
        let at = self.0.popped.load(Relaxed);
        if at == self.0.pushed.load(Acquire) {
            return None;
        }
        // SAFETY: pushed and not popped yet, so it holds a value the pusher will not touch before `popped` moves.
        let v = unsafe { (*self.0.slots[at % self.0.slots.len()].get()).assume_init_read() };
        self.0.popped.store(at + 1, Release);
        Some(v)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn frames_come_out_as_they_went_in_while_both_sides_run() {
        let r = Arc::new(Frames::new(100));
        let w = r.clone();
        let t = std::thread::spawn(move || {
            let mut i = 0u32;
            while i < 50_000 {
                let some: Vec<f32> = (i..(i + 37).min(50_000))
                    .flat_map(|v| [v as f32, -(v as f32)])
                    .collect();
                i += w.push(&some) as u32;
            }
        });
        let mut next = 0f32;
        while next < 50_000.0 {
            r.take((r.waiting() as usize).min(23), |_, a, b| {
                assert_eq!((a, b), (next, -next));
                next += 1.0;
            });
        }
        t.join().unwrap();
        assert_eq!((r.waiting(), r.space()), (0, 100));
    }

    #[test]
    fn what_was_taken_last_can_be_taken_again() {
        let r = Frames::keeping(10, 4);
        let some = |from: u32, n: u32| (from..from + n).flat_map(|v| [v as f32; 2]).collect::<Vec<_>>();
        let take = |n: usize| {
            let mut got = Vec::new();
            r.take(n, |_, a, _| got.push(a as u32));
            got
        };
        assert_eq!((r.push(&some(0, 14)), r.back(3)), (10, 0));
        assert_eq!(take(2), [0, 1]);
        assert_eq!((r.back(9), take(8)), (2, (0..8).collect()));
        assert_eq!((r.push(&some(10, 9)), r.waiting(), r.space()), (8, 10, 0));
        // (no more than is kept, however often it is asked)
        assert_eq!((r.back(3), r.back(3), r.waiting(), r.space()), (3, 1, 14, 0));
        assert_eq!(take(14), (4..18).collect::<Vec<_>>());
        assert_eq!((r.push(&some(18, 20)), r.back(4)), (10, 4));
        assert_eq!(take(14), (14..28).collect::<Vec<_>>());
    }

    #[test]
    fn a_full_queue_hands_back_and_a_dropped_one_drops_what_is_left() {
        let v = Arc::new(());
        let (mut p, mut q) = queue(2);
        assert!(p.push(v.clone()).is_ok() && p.push(v.clone()).is_ok() && p.push(v.clone()).is_err());
        drop(q.pop());
        assert!(p.push(v.clone()).is_ok());
        assert_eq!(Arc::strong_count(&v), 3);
        drop((p, q));
        assert_eq!(Arc::strong_count(&v), 1);
    }
}

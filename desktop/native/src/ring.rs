use std::sync::atomic::{AtomicU32, AtomicUsize, Ordering};

/// Samples on their way to the sound callback: one writer, one reader, no lock and no allocation on either side.
pub(crate) struct Ring {
    /// f32 bits
    slots: Box<[AtomicU32]>,
    /// (64 bits: they never come round) Samples ever written and ever read; the difference is what waits.
    written: AtomicUsize,
    read: AtomicUsize,
    /// What was written before this one is not to be read any more.
    cleared: AtomicUsize,
}

impl Ring {
    pub(crate) fn new(samples: usize) -> Self {
        Self {
            slots: (0..samples).map(|_| AtomicU32::new(0)).collect(),
            written: AtomicUsize::new(0),
            read: AtomicUsize::new(0),
            cleared: AtomicUsize::new(0),
        }
    }

    /// The sample the reader goes on with.
    fn next(&self) -> usize {
        self.read
            .load(Ordering::Acquire)
            .max(self.cleared.load(Ordering::Acquire))
    }

    pub(crate) fn waiting(&self) -> usize {
        self.written.load(Ordering::Acquire) - self.next()
    }

    /// Drops what waits. The writer only. (A reader at work right now may still take what is written after this in its
    /// place: a few samples, once.)
    pub(crate) fn clear(&self) {
        self.cleared
            .store(self.written.load(Ordering::Relaxed), Ordering::Release);
    }

    /// How many samples had been written at the last [`Ring::clear`].
    pub(crate) fn cleared(&self) -> usize {
        self.cleared.load(Ordering::Relaxed)
    }

    /// Takes as many of `samples` as there is room for; how many. One thread only.
    pub(crate) fn push(&self, samples: impl ExactSizeIterator<Item = f32>) -> usize {
        let at = self.written.load(Ordering::Relaxed);
        let room = self.slots.len() - self.waiting();
        let n = samples.len().min(room);
        for (i, s) in samples.take(n).enumerate() {
            self.slots[(at + i) % self.slots.len()].store(s.to_bits(), Ordering::Relaxed);
        }
        self.written.store(at + n, Ordering::Release);
        n
    }

    /// Fills `out`, with silence where nothing waits; which sample was the first and how many were real. The sound callback
    /// only.
    pub(crate) fn pull(&self, out: &mut [f32]) -> (usize, usize) {
        let at = self.next();
        let n = (self.written.load(Ordering::Acquire) - at).min(out.len());
        for (i, o) in out[..n].iter_mut().enumerate() {
            *o = f32::from_bits(self.slots[(at + i) % self.slots.len()].load(Ordering::Relaxed));
        }
        out[n..].fill(0.0);
        self.read.store(at + n, Ordering::Release);
        (at, n)
    }
}

#[cfg(test)]
mod tests {
    use super::Ring;

    #[test]
    fn what_goes_in_comes_out_in_order_and_silence_after_it() {
        let r = Ring::new(4);
        assert_eq!(r.push([1.0, 2.0, 3.0].into_iter()), 3);
        let mut out = [9.0; 2];
        assert_eq!(r.pull(&mut out), (0, 2));
        assert_eq!(out, [1.0, 2.0]);
        assert_eq!(r.push([4.0, 5.0, 6.0, 7.0].into_iter()), 3, "no more than fits");
        let mut out = [9.0; 6];
        assert_eq!(r.pull(&mut out), (2, 4));
        assert_eq!(out, [3.0, 4.0, 5.0, 6.0, 0.0, 0.0]);
        assert_eq!(r.waiting(), 0);
    }

    #[test]
    fn two_threads_lose_nothing() {
        let r = Ring::new(64);
        std::thread::scope(|s| {
            s.spawn(|| {
                let mut next = 0u32;
                while next < 100_000 {
                    let end = (next + 48).min(100_000);
                    next += r.push((next..end).map(|v| v as f32)) as u32;
                    std::thread::yield_now();
                }
            });
            let (mut seen, mut out) = (0u32, [0.0; 32]);
            while seen < 100_000 {
                let (_, n) = r.pull(&mut out);
                for v in &out[..n] {
                    assert_eq!(*v, seen as f32);
                    seen += 1;
                }
                std::thread::yield_now();
            }
        });
    }
}

//! The tests' memory: counts how often a thread takes some, for what may take none.

use std::alloc::{GlobalAlloc, Layout, System};
use std::cell::Cell;

struct Counting;

thread_local!(static TAKEN: Cell<usize> = const { Cell::new(0) });

// SAFETY: the system's own allocator; the count is a number of the thread's that takes no memory itself.
unsafe impl GlobalAlloc for Counting {
    unsafe fn alloc(&self, l: Layout) -> *mut u8 {
        let _ = TAKEN.try_with(|t| t.set(t.get() + 1));
        // SAFETY: as the caller promised.
        unsafe { System.alloc(l) }
    }
    unsafe fn dealloc(&self, p: *mut u8, l: Layout) {
        let _ = TAKEN.try_with(|t| t.set(t.get() + 1));
        // SAFETY: as the caller promised.
        unsafe { System.dealloc(p, l) }
    }
}

#[global_allocator]
static MEMORY: Counting = Counting;

/// How often `job` takes memory or gives some back.
pub(crate) fn taken_by(job: impl FnOnce()) -> usize {
    let before = TAKEN.get();
    job();
    TAKEN.get() - before
}

//! The user's own music servers (docs/NETWORK_SOURCES_PLAN.md).

use std::sync::{Arc, Mutex, MutexGuard, PoisonError};

mod cache;
mod check;
pub mod dav;
#[cfg(test)]
mod fake;
pub mod fs;
pub mod ftp;
mod ftp_list;
mod http;
mod keep;
mod music;
pub mod names;
mod range;
mod reach;
mod scan;
mod songs;
mod time;
mod tls;

pub use check::Tried;
pub use keep::{Staying, Stuck};
pub use music::{Lane, Music, Others, Shell, SongBytes, Status};
pub use scan::Tags;

pub type Job = Box<dyn FnOnce() + Send>;
/// Where jobs run, one after another (the tests: at once).
type Runner = Arc<dyn Fn(Job) + Send + Sync>;

fn locked<T>(m: &Mutex<T>) -> MutexGuard<'_, T> {
    m.lock().unwrap_or_else(PoisonError::into_inner)
}

/// Keeps what is told in the order it happened: nobody tells of an older state after a newer one.
#[derive(Default)]
struct Teller(Mutex<()>);

impl Teller {
    /// `change` changes something and says what is to be told of it.
    fn after<A, T>(&self, change: impl FnOnce() -> A, tell: impl FnOnce(A) -> T) -> T {
        let _one = locked(&self.0);
        tell(change())
    }
}

//! Synced lyrics, from a provider's answer to the lines the page draws: the files read ([lrc], [ttml], [formats]), which
//! answer is taken ([rank], [song]), where lines end ([ends]), the Korean lines and the pronunciations ([korean],
//! [hangul], [page], [pairs]; a machine's, apart from those: [reading]), another recording's timing ([borrow]) and what is
//! drawn ([timeline]); and what is kept of them on the disk ([kept], [memory]). Only [find] and [translate::engines] ask
//! the network. Korean lines are never a machine's.

mod model;

pub mod borrow;
pub mod credit;
pub mod credits;
pub mod ends;
pub mod find;
pub mod formats;
pub mod genius;
pub mod hangul;
pub mod html;
pub mod kept;
pub mod korean;
pub mod lrc;
pub mod memory;
pub mod namuwiki;
pub mod page;
pub mod pairs;
pub mod rank;
pub mod reading;
pub mod song;
pub mod timeline;
pub mod translate;
pub mod ttml;
pub mod web;
pub mod youtube;

pub use model::{Backing, Line, Lyrics, TOGETHER, Word};

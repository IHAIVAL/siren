//! A list another device handed over: in which order it came, and the songs of it that come later than those it began with.

use crate::phone::shuffle;
use std::collections::{HashMap, VecDeque};

/// Where a song stands in a list: as it plays on the device it came from, and as it was picked there.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct Stand {
    pub plays: usize,
    pub picked: usize,
}

/// The order a list came in.
#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct Order {
    /// It is as shuffled here as it was there; None: as a list tapped here.
    pub shuffle: Option<bool>,
    /// Of each of its songs, as they play. The whole list may have more than these.
    pub stands: Vec<Stand>,
}

impl Order {
    /// `songs`, which are in the order they play, as they were picked, and the order they play in as places among those.
    pub(crate) fn laid<T: Clone>(&self, songs: &[T]) -> (Vec<T>, Vec<usize>) {
        let n = songs.len();
        let mut by_pick: Vec<usize> = (0..n).collect();
        if self.shuffle == Some(true) && self.stands.len() == n {
            by_pick.sort_by_key(|i| self.stands[*i].picked);
        }
        let mut slots = vec![0; n];
        for (place, i) in by_pick.iter().enumerate() {
            slots[*i] = place;
        }
        (by_pick.iter().map(|i| songs[*i].clone()).collect(), slots)
    }
}

/// The list that came and plays here, until the rest of it is there or another takes its place.
#[derive(Debug, Default)]
pub(crate) struct Came {
    /// Its songs that are here, by the player's ids.
    songs: Vec<(String, Stand)>,
    /// It was shuffled here since.
    pub drawn: bool,
}

impl Came {
    pub fn new(ids: impl Iterator<Item = String>, order: &Order) -> Self {
        Self {
            songs: ids.zip(order.stands.iter().copied()).collect(),
            drawn: false,
        }
    }

    /// The song `id` of it is `new` now.
    pub fn replaced(&mut self, id: &str, new: &str) {
        for s in self.songs.iter_mut().filter(|s| s.0 == id) {
            s.0 = new.to_owned();
        }
    }

    /// Which of `songs`, the queue as it was picked, are of it, and where they stand.
    fn stands(&self, songs: impl Iterator<Item = String>) -> Vec<Option<Stand>> {
        let mut by_pick: Vec<&(String, Stand)> = self.songs.iter().collect();
        by_pick.sort_by_key(|s| s.1.picked);
        let mut left: HashMap<&str, VecDeque<Stand>> = HashMap::new();
        for (id, stand) in by_pick {
            left.entry(id).or_default().push_back(*stand);
        }
        songs.map(|id| left.get_mut(&*id)?.pop_front()).collect()
    }
}

/// A queue as it is here.
pub(crate) struct Here<'a, T> {
    /// Its songs as they were picked.
    pub songs: &'a [T],
    /// The order they play in, as places among those.
    pub slots: &'a [usize],
    /// The one it is on.
    pub index: usize,
    pub shuffle: bool,
}

/// The same with more songs.
pub(crate) struct Wide<T> {
    pub songs: Vec<T>,
    pub slots: Vec<usize>,
    /// Where each place of the queue is now.
    at: Vec<usize>,
}

impl<T> Wide<T> {
    pub fn place(&self, was: usize) -> usize {
        self.at.get(was).copied().unwrap_or(was)
    }

    /// The same for how many songs from its start: 0 is none.
    pub fn end(&self, was: usize) -> usize {
        was.checked_sub(1).map_or(0, |last| self.place(last) + 1)
    }
}

#[derive(Clone, Copy)]
enum From {
    Old(usize),
    New(usize),
}

/// `n` rows with `new`, each before the first row that stands after it, the last ones before the `end`-th. `stands`: where
/// a row stands, None for one that is not of the list: that stays after the row before it.
fn woven(n: usize, end: usize, stands: impl Fn(usize) -> Option<usize>, new: impl Iterator<Item = usize>) -> Vec<From> {
    let mut new: Vec<(usize, usize)> = new.enumerate().map(|(k, stand)| (stand, k)).collect();
    new.sort_unstable();
    let mut new = new.into_iter().peekable();
    let mut out = Vec::new();
    for i in 0..n {
        let until = if i == end { Some(usize::MAX) } else { stands(i) };
        while let Some((_, k)) = new.next_if(|(stand, _)| until.is_some_and(|u| *stand < u)) {
            out.push(From::New(k));
        }
        out.push(From::Old(i));
    }
    out.extend(new.map(|(_, k)| From::New(k)));
    out
}

/// `here` with the songs `new` of the list that `came`, which stand at `stands`. `id`: the player's id of a song; `by_itself`:
/// one that came after the list had run out; `draws`: as [`crate::Shell::draws`].
pub(crate) fn widened<T: Clone>(
    here: &Here<T>,
    came: &Came,
    (new, stands): (&[T], &[Stand]),
    id: impl Fn(&T) -> String,
    by_itself: impl Fn(&T) -> bool,
    draws: &dyn Fn(usize) -> Vec<usize>,
) -> Wide<T> {
    let (songs, slots) = (here.songs, here.slots);
    let rows = came.stands(songs.iter().map(id));
    // (songs that came by themselves stay last, unless it is among them already)
    let own = |l: &mut dyn Iterator<Item = usize>| l.take_while(|i| by_itself(&songs[*i])).count();
    let on = slots.get(here.index).map_or(0, |i| i + 1);
    let end = (songs.len() - own(&mut (0..songs.len()).rev())).max(on);
    let picked = woven(
        songs.len(),
        end,
        |i| rows[i].map(|s| s.picked),
        stands.iter().map(|s| s.picked),
    );
    let mut old_at = vec![0; songs.len()];
    let mut new_at = vec![0; new.len()];
    for (place, from) in picked.iter().enumerate() {
        match from {
            From::Old(i) => old_at[*i] = place,
            From::New(k) => new_at[*k] = place,
        }
    }
    let all: Vec<T> = picked
        .iter()
        .map(|from| match from {
            From::Old(i) => songs[*i].clone(),
            From::New(k) => new[*k].clone(),
        })
        .collect();
    if !here.shuffle {
        return Wide {
            slots: (0..all.len()).collect(),
            at: slots.iter().map(|i| old_at[*i]).collect(),
            songs: all,
        };
    }
    let end = (slots.len() - own(&mut slots.iter().rev().copied())).max(here.index + 1);
    let plays = if came.drawn {
        // (shuffled here: among those still to come)
        let mut among: Vec<From> = (0..new.len()).map(From::New).collect();
        let next = (here.index + 1).min(end);
        among.extend((next..end).map(From::Old));
        let drawn = draws(among.len());
        shuffle(&mut among, &drawn);
        let mut old = next..end;
        for from in among.iter_mut().filter(|f| matches!(f, From::Old(_))) {
            *from = From::Old(old.next().unwrap_or(next));
        }
        let (before, after) = ((0..next).map(From::Old), (end..slots.len()).map(From::Old));
        before.chain(among).chain(after).collect()
    } else {
        woven(
            slots.len(),
            end,
            |q| rows[slots[q]].map(|s| s.plays),
            stands.iter().map(|s| s.plays),
        )
    };
    let mut at = vec![0; slots.len()];
    for (place, from) in plays.iter().enumerate() {
        if let From::Old(q) = from {
            at[*q] = place;
        }
    }
    Wide {
        songs: all,
        slots: plays
            .iter()
            .map(|from| match from {
                From::Old(q) => old_at[slots[*q]],
                From::New(k) => new_at[*k],
            })
            .collect(),
        at,
    }
}

//! This device's own players, as a hand-over and another device's remote work them.

use siren_play::list::SpotifyList;
use siren_play::song::PhoneSong;
use siren_play::spotify::Spotify;
use siren_play::state::Place;
use siren_play::{Added, More, Order, Player, RADIO_PREFIX, Stand, Store};
use siren_sync::entry::{Entry, Playlist};
use std::sync::{Arc, Mutex, PoisonError};

/// A button of the player.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Press {
    Toggle,
    Next,
    Previous,
    /// The song before, wherever this one is.
    PreviousSong,
    Seek(i64),
    Shuffle,
    Repeat,
    /// A row of 이어서 재생.
    Jump(i32),
}

/// What is asked to play here. `ms`: from there in its first song.
#[derive(Debug, Clone, PartialEq)]
pub enum Play {
    /// A Spotify playlist or album from its song `offset`; refused, `uris` from `index`. On this device's own player.
    Context {
        context: String,
        offset: String,
        uris: Vec<String>,
        index: i32,
        ms: i64,
    },
    Uris {
        uris: Vec<String>,
        index: i32,
        ms: i64,
    },
    Phone {
        list: Vec<PhoneSong>,
        index: i32,
        key: Option<String>,
        title: Option<String>,
        order: Order,
    },
    Radio {
        seed: PhoneSong,
        name: String,
    },
    /// Its first song, if a Spotify one, on this device's own player.
    Shared {
        playlist: Playlist,
        index: i32,
        ms: i64,
        order: Order,
    },
    /// Songs of any source, `at` where they say they play from; the first as `Shared`'s.
    List {
        songs: Vec<Entry>,
        at: Place,
        index: i32,
        ms: i64,
        order: Order,
    },
}

/// Whose queue plays here.
#[derive(Debug, Clone, PartialEq)]
pub enum Queue {
    Shared {
        queue: Vec<Entry>,
        index: usize,
        playlist: String,
        /// Of each song its place in the order they were picked in.
        picked: Vec<usize>,
        /// The player's id of what plays in place of the song it is on.
        stand_in: Option<String>,
    },
    Phone {
        queue: Arc<Vec<Arc<PhoneSong>>>,
        index: usize,
        /// The songs in the order they were picked in.
        picked: Arc<Vec<Arc<PhoneSong>>>,
        radio: bool,
    },
    Spotify,
}

pub trait Here: Send + Sync {
    fn press(&self, b: Press);
    fn play(&self, p: Play);
    fn queue(&self) -> Queue;
    /// The list Spotify was asked to play here last.
    fn spotify_list(&self) -> SpotifyList;
    /// Another number after every start asked for here but [`Here::play`]'s.
    fn starts(&self) -> u64;
    /// Another number after every one of those that was a new play.
    fn lists(&self) -> u64;
    /// Another number after every pause someone wanted here, by a button or by pulling out the headphones.
    fn pauses(&self) -> u64;
    /// Songs of the queue that can't be had here now play from elsewhere: those with the player's ids, each in its place. Not
    /// the one that plays, nor one that can be had after all.
    fn replace(&self, songs: Vec<(String, PhoneSong)>);
    /// More songs of the list [`Here::play`] began, which stand at `stands` in it: around those it has, and what plays is not
    /// touched. Nothing when another list plays by now.
    fn more(&self, songs: More, stands: Vec<Stand>);
    /// Nothing plays here and nothing here waits to play. Only this device's own sound is stopped, never Spotify's
    /// playback, which may be the other device's by now; and the queues are put away, which would take this player's stop as
    /// a song's end and start their next song. Nor does the end of a call start it again.
    fn empty(&self);
    /// Spotify plays on this device, started here from another one: what else had its player lets go.
    fn spotify_takes(&self);
    /// What waits here for the end of a call, paused, does not start again then: another device plays by now.
    fn stay_silent(&self);
    /// What plays or waits here is kept, before [`Here::empty`] puts it away, for [`Here::bring_back`].
    fn put_by(&self);
    /// It stands here again, paused, where it was. Nothing when nothing was put by.
    fn bring_back(&self);
    /// It is of no use any more.
    fn forget_put_by(&self);
    /// This device's own Spotify player plays the track and has said so since `since`.
    fn plays_here(&self, track: &str, since: i64) -> bool;
    /// Spotify's playback may be another now: other Sirens started, stopped or went on. `playing`: which of them play.
    fn ask_spotify(&self, playing: &[String]);
    /// Of this device's own Spotify player, 0 to 100.
    fn volume(&self, pct: i32);
    /// This device's own Spotify player is what plays here, and what [`Here::press`] works.
    fn on_own_spotify(&self) -> bool;
    /// Songs a remote puts into what plays here: right after its song (`next`), or after those put there before. False:
    /// nothing plays here that they could go into.
    fn add(&self, songs: Vec<Entry>, next: bool) -> bool;
}

/// The app's players.
pub struct Players {
    pub player: Arc<Player>,
    pub spotify: Arc<Spotify>,
    pub store: Arc<Store>,
}

impl Here for Players {
    fn press(&self, b: Press) {
        self.player.run(move |p| match b {
            Press::Toggle => p.toggle(),
            Press::Next => p.next(),
            Press::Previous => p.previous(),
            Press::PreviousSong => p.previous_song(),
            Press::Seek(ms) => p.seek(ms),
            Press::Shuffle => p.toggle_shuffle(),
            Press::Repeat => p.cycle_repeat(),
            Press::Jump(row) => p.jump(row),
        });
    }

    fn play(&self, what: Play) {
        if let Play::Shared { .. } | Play::List { .. } = what {
            self.spotify.play_next_here();
        }
        self.player.run(move |p| {
            p.from_afar(|p| match what {
                Play::Context {
                    context,
                    offset,
                    uris,
                    index,
                    ms,
                } => p.play_context(&context, Some(offset), uris, index, ms, true),
                Play::Uris { uris, index, ms } => p.play_uris(uris, index, ms, true),
                Play::Phone {
                    list,
                    index,
                    key,
                    title,
                    order,
                } => p.phone_came(list, index, key, title, &order),
                Play::Radio { seed, name } => p.play_radio(seed, name),
                Play::Shared {
                    playlist,
                    index,
                    ms,
                    order,
                } => p.shared_came(&playlist, index, &order, ms),
                Play::List {
                    songs,
                    at,
                    index,
                    ms,
                    order,
                } => p.list_came(songs, at, index, &order, ms),
            })
        });
    }

    fn spotify_list(&self) -> SpotifyList {
        self.player.spotify_list()
    }

    fn queue(&self) -> Queue {
        let shared = self.player.shared();
        if shared.active {
            return Queue::Shared {
                queue: shared.queue(),
                index: shared.index,
                picked: shared.picked().to_vec(),
                playlist: shared.playlist,
                stand_in: shared.stand_in,
            };
        }
        if !self.player.phone_owns() {
            return Queue::Spotify;
        }
        let list = self.player.phone_list();
        let radio = |u: &String| u.starts_with(RADIO_PREFIX);
        Queue::Phone {
            queue: list.songs,
            index: list.index,
            picked: list.picked,
            radio: self.store.with(|s| s.context.uri.as_ref().is_some_and(radio)),
        }
    }

    fn starts(&self) -> u64 {
        self.player.starts()
    }

    fn lists(&self) -> u64 {
        self.player.lists()
    }

    fn pauses(&self) -> u64 {
        self.player.pauses()
    }

    fn replace(&self, songs: Vec<(String, PhoneSong)>) {
        self.player.run(move |p| p.queue_replace(&songs));
    }

    fn more(&self, songs: More, stands: Vec<Stand>) {
        self.player.run(move |p| p.queue_more(songs, &stands));
    }

    fn empty(&self) {
        self.player.run(|p| p.phone_given_away());
        self.spotify.pause_own();
        self.player.run(|p| {
            p.shared_clear();
            p.clear_stand_in();
        });
    }

    fn spotify_takes(&self) {
        self.player.run(|p| p.spotify_came());
    }

    fn stay_silent(&self) {
        self.player.run(|p| p.phone_stays_silent());
    }

    fn put_by(&self) {
        self.player.run(|p| p.put_by());
    }

    fn bring_back(&self) {
        self.player.run(|p| {
            p.bring_back();
        });
    }

    fn forget_put_by(&self) {
        self.player.run(|p| p.forget_put_by());
    }

    fn plays_here(&self, track: &str, since: i64) -> bool {
        self.spotify.plays_here(track, since)
    }

    fn ask_spotify(&self, playing: &[String]) {
        self.spotify.others_moved(playing);
    }

    fn volume(&self, pct: i32) {
        self.spotify.set_own_volume(pct);
    }

    fn on_own_spotify(&self) -> bool {
        !self.player.phone_owns() && self.spotify.in_app_active()
    }

    fn add(&self, songs: Vec<Entry>, next: bool) -> bool {
        let uris: Vec<String> = songs.iter().map(|e| e.uri.clone()).collect();
        let came = Arc::new(Mutex::new(None));
        let tell = came.clone();
        self.player.run(move |p| {
            *tell.lock().unwrap_or_else(PoisonError::into_inner) = Some(p.enqueue_all(songs, next));
        });
        // (None: the player is at work and takes them in a moment)
        let came = *came.lock().unwrap_or_else(PoisonError::into_inner);
        match came {
            Some(Added::BySpotify) => {
                self.spotify.queue_add(uris);
                true
            }
            Some(Added::No | Added::There) => false,
            Some(Added::Yes) | None => true,
        }
    }
}

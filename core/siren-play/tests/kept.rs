//! Cases that were Kotlin's (LocalPlaybackTest, NetMusicTest) and look inside.

use siren_play::song::{Kept, PhoneSong, id_list, tokens};
use siren_play::{Focus, FocusAction, focus_action};

fn file(id: i64) -> PhoneSong {
    PhoneSong {
        id,
        title: format!("Song {id}"),
        ..PhoneSong::default()
    }
}

#[test]
fn focus_decisions() {
    assert_eq!(focus_action(Focus::Loss, true, false, true), Some(FocusAction::Pause));
    assert_eq!(focus_action(Focus::Loss, false, false, true), None);
    assert_eq!(focus_action(Focus::Gain, false, true, true), Some(FocusAction::Resume));
    assert_eq!(focus_action(Focus::Gain, false, true, false), None);
}

#[test]
fn a_kept_queue_names_its_songs() {
    let l: Vec<_> = (1..=4).map(|i| std::sync::Arc::new(file(i))).collect();
    assert_eq!(id_list(&l, 1), "2,3,4");
    let kept = [Kept::File(2), Kept::File(99), Kept::File(4)];
    assert_eq!(tokens(Some("2,99,4")), kept);
}

#[test]
fn a_kept_queue_names_songs_of_a_music_server() {
    let net = PhoneSong {
        net: Some("0a1b2c3d.Album/01.flac".into()),
        ..PhoneSong::default()
    };
    let l = [std::sync::Arc::new(file(7)), std::sync::Arc::new(net)];
    let ids = id_list(&l, 0);
    assert_eq!(ids, "7,n:0a1b2c3d.Album/01.flac");
    let kept = [Kept::File(7), Kept::Net("0a1b2c3d.Album/01.flac".into())];
    assert_eq!(tokens(Some(&ids)), kept);
}

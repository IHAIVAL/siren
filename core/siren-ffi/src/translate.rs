//! Lyrics machine translation, and a machine's reading of Japanese for Sing (siren-lyrics, translate and reading).

use std::sync::Arc;

use siren_lyrics::Lyrics;
use siren_lyrics::reading;
use siren_lyrics::translate::engines::{self, Keys as TranslateKeys};
use siren_lyrics::translate::{self, by_line, guess_lang};

use crate::kept::TranslationFile;
use crate::net::SourceNet;

/// The user's own keys.
#[uniffi::remote(Record)]
pub struct TranslateKeys {
    pub deepl: Option<String>,
    pub google: Option<String>,
    pub papago_id: Option<String>,
    pub papago_secret: Option<String>,
}

/// The app's part of a translation: the engine it chose, asked. `all`: every line of the song. None: no answer.
#[uniffi::export(with_foreign)]
pub trait LinesAsk: Send + Sync {
    fn ask(&self, texts: Vec<String>, all: Vec<String>) -> Option<Vec<Option<String>>>;
}

/// The phone's own translator, from one language. None: it could not.
#[uniffi::export(with_foreign)]
pub trait DeviceTranslator: Send + Sync {
    fn translate(&self, texts: Vec<String>, from: String) -> Option<Vec<String>>;
}

#[uniffi::export]
impl SourceNet {
    /// One of the engines asked over the network: one entry per text.
    pub fn translate(
        &self,
        engine: String,
        keys: TranslateKeys,
        texts: Vec<String>,
        all: Vec<String>,
        target: String,
    ) -> Option<Vec<Option<String>>> {
        engines::ask(&self.0, &engine, &keys, &texts, &all, &target)
    }

    /// How the lines without a pronunciation sound, by the keyless engine; what it said before is in `kept`. Lines it
    /// could not read, or that got no answer, are not among them.
    pub fn sounds(&self, lyrics: Lyrics, kept: Arc<TranslationFile>) -> Vec<Sounded> {
        let said = reading::sounds(&lyrics, &kept.0, |t| engines::sound(&self.0, t));
        said.into_iter().map(|(text, sound)| Sounded { text, sound }).collect()
    }
}

/// A line and how it sounds in Hangul.
#[derive(uniffi::Record)]
pub struct Sounded {
    pub text: String,
    pub sound: String,
}

/// Japanese lyrics with a line whose pronunciation no source gave.
#[uniffi::export]
pub fn lyrics_wants_sound(lyrics: Lyrics) -> bool {
    reading::wants(&lyrics)
}

/// The lyrics with those on the lines that still have none, apart from the sources' own. None: nothing changed.
#[uniffi::export]
pub fn lyrics_lay_sound(lyrics: Lyrics, said: Vec<Sounded>) -> Option<Lyrics> {
    let said: Vec<(String, String)> = said.into_iter().map(|s| (s.text, s.sound)).collect();
    reading::lay(&lyrics, &said)
}

/// The lines of `texts` into `target`, each from its own language, a language at a time. `song`: the song's language.
#[uniffi::export]
pub fn translate_by_line(
    texts: Vec<String>,
    song: String,
    target: String,
    by: Arc<dyn DeviceTranslator>,
) -> Vec<Option<String>> {
    by_line(&texts, &song, &target, &|t, from| by.translate(t.to_vec(), from.into()))
}

/// The language of a song by its script.
#[uniffi::export]
pub fn translate_guess_lang(lines: Vec<String>) -> String {
    guess_lang(&lines).into()
}

/// The lyrics with `engine`'s lines where they had none. None: nothing changed.
#[uniffi::export]
pub fn translate_fill(
    lyrics: Lyrics,
    engine: String,
    target: String,
    name: String,
    kept: Arc<TranslationFile>,
    ask: Arc<dyn LinesAsk>,
) -> Option<Lyrics> {
    translate::fill(&lyrics, &engine, &target, &name, &kept.0, |texts, all| {
        ask.ask(texts.to_vec(), all.to_vec())
    })
}

/// Every line that could be translated is.
#[uniffi::export]
pub fn translate_all_done(lyrics: Lyrics, target: String) -> bool {
    translate::all_translated(&lyrics, &target)
}

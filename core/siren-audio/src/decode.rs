//! A song's bytes to samples: every frame has its own place, counted from the first one that is heard, and a seek goes
//! to exactly the frame asked for.

use crate::mp4::{self, Extra};
use crate::source::{Reader, Source, Splice};
use std::io;
use std::sync::{Arc, LazyLock};
use symphonia::core::codecs::CodecParameters;
use symphonia::core::codecs::audio::well_known::{CODEC_ID_AAC, CODEC_ID_MP3, CODEC_ID_OPUS, CODEC_ID_VORBIS};
use symphonia::core::codecs::audio::{AudioCodecParameters, AudioDecoder, AudioDecoderOptions};
use symphonia::core::codecs::registry::CodecRegistry;
use symphonia::core::errors::{Error, SeekErrorKind};
use symphonia::core::formats::probe::Hint;
use symphonia::core::formats::well_known::FORMAT_ID_OGG;
use symphonia::core::formats::{FormatOptions, FormatReader, SeekMode, SeekTo, TrackType};
use symphonia::core::io::{MediaSourceStream, ReadBytes};
use symphonia::core::meta::MetadataOptions;
use symphonia::core::units::{TimeBase, Timestamp};
use symphonia::default::formats::{IsoMp4Reader, MkvReader};

#[derive(Debug)]
pub enum OpenError {
    /// Not a format read here (the phone's own player may know it).
    Unsupported(String),
    /// The bytes did not come.
    Read(io::Error),
}

/// What the file says of itself.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Info {
    pub rate: u32,
    /// Of the file; the decoder always gives two.
    pub channels: u32,
    /// Its length, when the file says it.
    pub frames: Option<u64>,
}

pub struct Decoder {
    src: Arc<dyn Source>,
    mp4: bool,
    mkv: bool,
    extra: Extra,
    format: Box<dyn FormatReader>,
    track: u32,
    base: TimeBase,
    params: AudioCodecParameters,
    decoder: Box<dyn AudioDecoder>,
    info: Info,
    /// Frames of the track before the song's first one.
    delay: u64,
    /// The track's place of the next frame out of `decoder`; None: what the next packet says.
    at: Option<i64>,
    /// Added to what packets say (a fragment opened by itself counts from 0).
    shift: i64,
    /// Frames before the song in an Opus stream, 0 in all others.
    opus_skip: i64,
    /// The next frame wanted, from the song's start.
    next: u64,
    raw: Vec<f32>,
    out: Vec<f32>,
}

static CODECS: LazyLock<CodecRegistry> = LazyLock::new(|| {
    let mut r = CodecRegistry::new();
    symphonia::default::register_enabled_codecs(&mut r);
    r.register_audio_decoder::<symphonia_adapter_libopus::OpusDecoder>();
    r
});

/// Packets that can't be decoded one after another before the file counts as one that can't be read here.
const BAD_MAX: u32 = 50;

impl Decoder {
    /// Opens the song and decodes its first packet: what can be opened can be played.
    pub fn open(src: Arc<dyn Source>) -> Result<Self, OpenError> {
        let mut magic = [0; 12];
        let n = src.read_at(0, &mut magic).map_err(OpenError::Read)?;
        let mp4 = n >= 8 && &magic[4..8] == b"ftyp";
        let extra = if mp4 {
            mp4::read(&*src).map_err(OpenError::Read)?
        } else {
            Extra::default()
        };
        let mkv = magic.starts_with(&[0x1a, 0x45, 0xdf, 0xa3]);
        let format = demuxer(&src, Splice::default(), mp4, mkv)?;
        let track = format
            .default_track(TrackType::Audio)
            .ok_or_else(|| unsupported("no sound in it"))?;
        let Some(CodecParameters::Audio(params)) = &track.codec_params else {
            return Err(unsupported("no codec"));
        };
        let mut params = params.clone();
        let mut opus_skip = 0;
        if params.codec == CODEC_ID_OPUS {
            // (the silence before an Opus song is left out by its place, as everything else is, not by the decoder)
            opus_skip = params
                .extra_data
                .take()
                .and_then(|d| Some(u16::from_le_bytes([*d.get(10)?, *d.get(11)?])))
                .unwrap_or(0);
            params.sample_rate.get_or_insert(48_000);
        }
        let rate = params
            .sample_rate
            .filter(|r| (4_000..=192_000).contains(r))
            .ok_or_else(|| unsupported("no sample rate an output takes"))?;
        if params.codec == CODEC_ID_AAC && rate <= 24_000 {
            // (it may hold the high half apart, HE-AAC, which would be played without it)
            return Err(unsupported("AAC at half its rate"));
        }
        let base = track
            .time_base
            .or_else(|| TimeBase::try_from_recip(rate))
            .ok_or_else(|| unsupported("no time base"))?;
        let trim = extra.trim;
        let delay = trim.map_or(0, |t| t.delay);
        let whole = track.num_frames.or_else(|| {
            let d = track.duration?.get();
            Some(
                (u128::from(d) * u128::from(base.numer.get()) * u128::from(rate) / u128::from(base.denom.get())) as u64,
            )
        });
        let whole = whole.or_else(|| {
            // (Matroska says it for the file, not for the track)
            let m = format.media_info();
            let (d, b) = (m.duration?.get(), m.time_base?);
            Some((u128::from(d) * u128::from(b.numer.get()) * u128::from(rate) / u128::from(b.denom.get())) as u64)
        });
        // (Ogg counts an Opus song from the start of its silence, on every page but the only one of a short file)
        let ogg_skip = if format.format_info().format == FORMAT_ID_OGG {
            opus_skip
        } else {
            0
        };
        let whole = whole.map(|w| w.saturating_sub(ogg_skip.into())).filter(|w| *w > 0);
        let frames = match (trim.and_then(|t| t.frames), whole) {
            // (an index's length is the song's)
            (f, w) if !extra.fragments.is_empty() => f.or(w),
            (Some(f), Some(w)) => Some(f.min(w.saturating_sub(delay))),
            (f, w) => f.or(w.map(|w| w.saturating_sub(delay))),
        };
        let decoder = decoder(&params)?;
        let channels = params.channels.as_ref().map_or(0, |c| c.count() as u32);
        let track = track.id;
        let mut d = Self {
            src,
            mp4,
            mkv,
            extra,
            format,
            track,
            base,
            params,
            decoder,
            info: Info { rate, channels, frames },
            delay,
            at: (opus_skip > 0).then_some(-i64::from(opus_skip)),
            shift: -i64::from(ogg_skip),
            opus_skip: opus_skip.into(),
            next: 0,
            raw: Vec::new(),
            out: Vec::new(),
        };
        d.decode().map_err(|e| match e {
            Error::IoError(e) => OpenError::Read(e),
            e => unsupported(&e.to_string()),
        })?;
        Ok(d)
    }

    pub fn info(&self) -> &Info {
        &self.info
    }

    /// The next frame [`Decoder::read`] gives, from the song's start.
    pub fn position(&self) -> u64 {
        self.next
    }

    /// The next frames, left and right in turn; empty at the song's end.
    pub fn read(&mut self) -> io::Result<&[f32]> {
        if self.out.is_empty() {
            self.decode().map_err(to_io)?;
        }
        self.next += self.out.len() as u64 / 2;
        std::mem::swap(&mut self.out, &mut self.raw);
        self.out.clear();
        Ok(&self.raw)
    }

    /// The next frame read is `frame` (or the song's end).
    pub fn seek(&mut self, frame: u64) -> io::Result<()> {
        self.out.clear();
        self.next = frame.min(self.info.frames.unwrap_or(u64::MAX));
        // (what a decoder needs before it is itself again)
        let before = match self.params.codec {
            CODEC_ID_OPUS => 3_840,
            CODEC_ID_AAC => 2_048,
            CODEC_ID_MP3 => 2_304,
            CODEC_ID_VORBIS => 8_192,
            _ => 0,
        };
        let from = (self.next + self.delay).saturating_sub(before);
        self.decoder = decoder(&self.params).map_err(|_| io::Error::from(io::ErrorKind::Unsupported))?;
        self.at = None;
        if from == 0 {
            // (the packets before the song's first frame have no place a reader could go to)
            self.format = demuxer(&self.src, Splice::default(), self.mp4, self.mkv).map_err(|e| match e {
                OpenError::Read(e) => e,
                OpenError::Unsupported(e) => io::Error::other(e),
            })?;
            self.at = (self.opus_skip > 0).then_some(-self.opus_skip);
            if !self.extra.fragments.is_empty() {
                self.shift = 0;
            }
            return Ok(());
        }
        let mut to = if let Some(at) = self.open_fragment(from).map_err(to_io)? {
            from.saturating_sub(at)
        } else {
            from
        };
        loop {
            let ticks = u128::from(to) * u128::from(self.base.denom.get())
                / u128::from(self.base.numer.get())
                / u128::from(self.info.rate);
            let ts = Timestamp::new(ticks as i64);
            match self.format.seek(
                SeekMode::Accurate,
                SeekTo::Timestamp {
                    ts,
                    track_id: self.track,
                },
            ) {
                Ok(_) => return Ok(()),
                // (a reader that looks for the packet after the last one: from a second before, what is too early is
                // left out)
                Err(Error::SeekError(SeekErrorKind::OutOfRange)) if to > 0 => {}
                Err(Error::IoError(e)) if to > 0 && e.kind() == io::ErrorKind::UnexpectedEof => {}
                Err(e) => return Err(to_io(e)),
            }
            to = to.saturating_sub(self.info.rate.into());
        }
    }

    /// Of a stream with an index: opens the file at the fragment `frame` is in, and says the first frame of it. (On its
    /// own the reader would load every fragment before it.)
    fn open_fragment(&mut self, frame: u64) -> Result<Option<u64>, Error> {
        let Some(first) = self.extra.fragments.first() else {
            return Ok(None);
        };
        let (rate, scale) = (u128::from(self.info.rate), u128::from(self.extra.timescale));
        let ticks = u128::from(frame) * scale / rate;
        let mut i = self
            .extra
            .fragments
            .partition_point(|f| u128::from(f.at - first.at) <= ticks)
            .max(1)
            - 1;
        let at = loop {
            let f = self.extra.fragments[i];
            // (where every fragment says its own time that is what counts, a track's frames)
            let at = match mp4::decode_time(&*self.src, f.pos)? {
                Some(t) => u128::from(t) * u128::from(self.base.numer.get()) * rate / u128::from(self.base.denom.get()),
                None => u128::from(f.at - first.at) * rate / scale,
            } as u64;
            if at <= frame || i == 0 {
                break at;
            }
            i -= 1;
        };
        let splice = Splice {
            init: self.extra.init,
            from: self.extra.fragments[i].pos,
        };
        self.format = demuxer(&self.src, splice, true, false).map_err(|e| match e {
            OpenError::Read(e) => Error::IoError(e),
            OpenError::Unsupported(_) => Error::DecodeError("a fragment that can't be opened"),
        })?;
        self.shift = at as i64;
        Ok(Some(at))
    }

    /// Fills `out` with the frames of the next packet that has any from `next` on; leaves it empty at the end.
    fn decode(&mut self) -> Result<(), Error> {
        let end = self.info.frames.unwrap_or(u64::MAX);
        let mut bad = 0;
        while self.out.is_empty() && self.next < end {
            let Some(p) = self.format.next_packet()? else {
                self.info.frames = Some(self.next);
                return Ok(());
            };
            if p.track_id != self.track {
                continue;
            }
            let at = self.at.unwrap_or_else(|| {
                let start = i128::from(p.pts.get()) + i128::from(p.trim_start.get());
                (start * i128::from(self.base.numer.get()) * i128::from(self.info.rate))
                    .div_euclid(i128::from(self.base.denom.get())) as i64
                    + self.shift
            });
            let buf = match self.decoder.decode(&p) {
                Ok(b) => b,
                // (one bad packet in a file is passed over, its place kept by the next one)
                Err(Error::DecodeError(_) | Error::ResetRequired) if bad < BAD_MAX => {
                    bad += 1;
                    self.at = None;
                    continue;
                }
                Err(e) => return Err(e),
            };
            let (channels, n) = (buf.spec().channels().count(), buf.frames());
            if !(1..=2).contains(&channels) {
                return Err(Error::Unsupported("more than two channels"));
            }
            if buf.spec().rate() != self.info.rate {
                return Err(Error::Unsupported("the rate changes on the way"));
            }
            self.info.channels = channels as u32;
            if n == 0 {
                // (Vorbis' first packet after a seek only readies the decoder: the next one says where it is)
                self.at = None;
                continue;
            }
            let mut at = at;
            if self.at.is_none() && self.mkv && self.opus_skip > 0 {
                // (Matroska rounds to a millisecond; the packets are all of one length)
                let exact = (at + self.opus_skip + n as i64 / 2).div_euclid(n as i64) * n as i64 - self.opus_skip;
                if (exact - at).abs() <= 240 {
                    at = exact;
                }
            }
            self.at = Some(at + n as i64);
            // where these frames are in the song
            let at = at - self.delay as i64;
            let from = (self.next as i64 - at).clamp(0, n as i64) as usize;
            let to = (end.min(i64::MAX as u64) as i64 - at).clamp(from as i64, n as i64) as usize;
            if from == to {
                if at + n as i64 > self.next as i64 {
                    return Ok(());
                }
                continue;
            }
            // (a hole in the file: the song goes on after it)
            self.next = self.next.max(at.max(0) as u64);
            buf.copy_to_vec_interleaved(&mut self.raw);
            let raw = &self.raw[from * channels..to * channels];
            if channels == 2 {
                self.out.extend_from_slice(raw);
            } else {
                self.out.extend(raw.iter().flat_map(|s| [*s, *s]));
            }
        }
        Ok(())
    }
}

fn unsupported(why: &str) -> OpenError {
    OpenError::Unsupported(why.to_owned())
}

fn to_io(e: Error) -> io::Error {
    match e {
        Error::IoError(e) => e,
        e => io::Error::other(e.to_string()),
    }
}

fn decoder(params: &AudioCodecParameters) -> Result<Box<dyn AudioDecoder>, OpenError> {
    CODECS
        .make_audio_decoder(params, &AudioDecoderOptions::default())
        .map_err(|e| unsupported(&e.to_string()))
}

fn demuxer(src: &Arc<dyn Source>, splice: Splice, mp4: bool, mkv: bool) -> Result<Box<dyn FormatReader>, OpenError> {
    let mut s = MediaSourceStream::new(Box::new(Reader::new(src.clone(), splice)), Default::default());
    let opts = FormatOptions::default();
    // (these two are opened as what they are: looking for what a file is reads its end too, a stream's far one)
    let f: Result<Box<dyn FormatReader>, Error> = if mp4 {
        // (the reader steps back over the four bytes before "ftyp")
        s.read_quad_bytes()
            .map_err(Error::from)
            .and_then(|_| Ok(Box::new(IsoMp4Reader::try_new(s, opts)?) as _))
    } else if mkv {
        MkvReader::try_new(s, opts).map(|r| Box::new(r) as _)
    } else {
        symphonia::default::get_probe().probe(&Hint::new(), s, opts, MetadataOptions::default())
    };
    f.map_err(|e| match e {
        Error::IoError(e) if e.kind() != io::ErrorKind::UnexpectedEof => OpenError::Read(e),
        e => unsupported(&e.to_string()),
    })
}

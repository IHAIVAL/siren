//! A film written from pictures the app draws (a few lyric lines being sung, a song's moving cover): Windows' own H.264
//! encoder and MP4 writer (Media Foundation's Sink Writer), without the graphics card. It has a sound track only where the app
//! hands sound over, which it does of the user's own files alone (docs/SHARE_SOUND_PLAN.md): Windows' AAC encoder. Everything
//! waits for its result: one thread of the app's own for each film.

use crate::DesktopError;
use std::sync::{Arc, Mutex, PoisonError};

/// How a film is written.
#[derive(Clone, Copy, Debug, PartialEq, uniffi::Record)]
pub struct FilmShape {
    /// Both even.
    pub width: u32,
    pub height: u32,
    /// Pictures a second.
    pub rate: u32,
    /// Bits a second.
    pub bits: u32,
    /// From one picture that needs no other to the next, in seconds.
    pub whole_every: u32,
}

/// What a film sounds with, from its beginning on.
#[derive(Clone, Debug, uniffi::Record)]
pub struct FilmSound {
    /// Frames a second: 44,100 or 48,000, what the encoder takes.
    pub rate: u32,
    /// Samples of 16 bits, the low byte first, left and right in turn.
    pub pcm: Vec<u8>,
    /// Bits a second: 96, 128, 160 or 192 thousand.
    pub bits: u32,
}

/// One film being written. Let go of before [`Film::finish`], what is in the file is no film.
#[derive(uniffi::Object)]
pub struct Film(Mutex<Option<os::Writer>>);

/// Bytes of sound shown at once: 16 bits at the left, 16 at the right.
const FRAME: usize = 4;

fn told(reason: String) -> DesktopError {
    DesktopError::Refused { reason }
}

#[uniffi::export]
impl Film {
    /// Missing: this Windows has no such encoder (an N edition without its media pack). Without `sound` the film has no sound
    /// track.
    #[uniffi::constructor]
    pub fn start(path: String, shape: FilmShape, sound: Option<FilmSound>) -> Result<Arc<Self>, DesktopError> {
        let FilmShape { width, height, .. } = shape;
        let even = |v: u32| v.is_multiple_of(2) && (64..=4096).contains(&v);
        if !even(width) || !even(height) || !(1..=60).contains(&shape.rate) {
            return Err(told(format!("no film of {width}x{height}, {} a second", shape.rate)));
        }
        if let Some(s) = &sound
            && (!matches!(s.rate, 44_100 | 48_000) || s.pcm.is_empty() || !s.pcm.len().is_multiple_of(FRAME))
        {
            return Err(told(format!("no sound of {} bytes at {}", s.pcm.len(), s.rate)));
        }
        os::Writer::start(&path, shape, sound).map(|w| Arc::new(Self(Mutex::new(Some(w)))))
    }

    /// The next picture, shown from `at_us` on for `for_us`, in microseconds from the beginning; its points are blue, green, red
    /// and a fourth nobody reads. `from`: where in memory, `pitch` bytes from one line to the next and `pitch` times the
    /// film's height in all, which are the caller's and stay as they are until this returns.
    pub fn add(&self, from: i64, pitch: u32, at_us: u64, for_us: u64) -> Result<(), DesktopError> {
        let mut writer = self.0.lock().unwrap_or_else(PoisonError::into_inner);
        let writer = writer.as_mut().ok_or_else(|| told("the film is over".to_owned()))?;
        let FilmShape { width, height, .. } = writer.shape();
        if from == 0 || (pitch as usize) < width as usize * 4 {
            return Err(told(format!("no picture of {width}x{height}, {pitch} a line")));
        }
        // SAFETY: the caller's memory of that many bytes, which nobody writes during the call (see above).
        let bytes = unsafe { std::slice::from_raw_parts(from as usize as *const u8, pitch as usize * height as usize) };
        writer.add(bytes, pitch as usize, at_us, for_us)
    }

    /// Writes what is left, the sound's end with it, and the file's index.
    pub fn finish(&self) -> Result<(), DesktopError> {
        let writer = self.0.lock().unwrap_or_else(PoisonError::into_inner).take();
        writer.ok_or_else(|| told("the film is over".to_owned()))?.finish()
    }
}

#[cfg(windows)]
mod os {
    use super::{FRAME, FilmShape, FilmSound};
    use crate::DesktopError;
    use crate::clip::os::{Foundation, Out, door, made, refused};
    use crate::nv12::planes;
    use std::sync::OnceLock;
    use windows::Win32::Media::MediaFoundation::{
        CODECAPI_AVEncMPVDefaultBPictureCount, IMFMediaBuffer, IMFMediaType, IMFSample, IMFSinkWriter,
        MF_MT_AUDIO_AVG_BYTES_PER_SECOND, MF_MT_AUDIO_BITS_PER_SAMPLE, MF_MT_AUDIO_BLOCK_ALIGNMENT,
        MF_MT_AUDIO_NUM_CHANNELS, MF_MT_AUDIO_SAMPLES_PER_SECOND, MF_MT_AVG_BITRATE, MF_MT_DEFAULT_STRIDE,
        MF_MT_FRAME_RATE, MF_MT_FRAME_SIZE, MF_MT_INTERLACE_MODE, MF_MT_MAX_KEYFRAME_SPACING, MF_MT_MPEG2_PROFILE,
        MF_MT_PIXEL_ASPECT_RATIO, MF_MT_TRANSFER_FUNCTION, MF_MT_VIDEO_NOMINAL_RANGE, MF_MT_VIDEO_PRIMARIES,
        MF_MT_YUV_MATRIX, MF_READWRITE_ENABLE_HARDWARE_TRANSFORMS, MF_TRANSCODE_CONTAINERTYPE, MFAudioFormat_AAC,
        MFAudioFormat_PCM, MFNominalRange_16_235, MFTranscodeContainerType_MPEG4, MFVideoFormat_H264,
        MFVideoFormat_NV12, MFVideoInterlace_Progressive, MFVideoPrimaries_BT709, MFVideoTransFunc_709,
        MFVideoTransferMatrix_BT709, eAVEncH264VProfile_High,
    };
    use windows_core::{HRESULT, HSTRING, Interface, PCWSTR, s, w};

    /// The doors a film needs beside those of a video being read.
    struct Making {
        writer: unsafe extern "system" fn(PCWSTR, *mut std::ffi::c_void, *mut std::ffi::c_void, Out) -> HRESULT,
        sample: unsafe extern "system" fn(Out) -> HRESULT,
        memory: unsafe extern "system" fn(u32, Out) -> HRESULT,
    }

    impl Making {
        fn get() -> Result<&'static Self, DesktopError> {
            static ONE: OnceLock<Result<Making, String>> = OnceLock::new();
            let (platform, writing) = (w!("mfplat.dll"), w!("mfreadwrite.dll"));
            // SAFETY: each is the function of that name, as mfapi.h and mfreadwrite.h declare it.
            ONE.get_or_init(|| unsafe {
                Ok(Self {
                    writer: door(writing, s!("MFCreateSinkWriterFromURL"))?,
                    sample: door(platform, s!("MFCreateSample"))?,
                    memory: door(platform, s!("MFCreateMemoryBuffer"))?,
                })
            })
            .as_ref()
            .map_err(|why| DesktopError::Missing { reason: why.clone() })
        }
    }

    pub struct Writer {
        writer: IMFSinkWriter,
        making: &'static Making,
        track: u32,
        shape: FilmShape,
        voice: Option<Voice>,
    }

    /// The film's sound and how much of it is in the file.
    struct Voice {
        track: u32,
        sound: FilmSound,
        /// Bytes.
        written: usize,
    }

    /// Frames of sound handed on at once: one packet of the encoder's.
    const PACKET: usize = 1024;

    // SAFETY: made and used in the multithreaded apartment (see `Foundation::start`), where every thread may use it, and by one
    // thread at a time (the caller's lock).
    unsafe impl Send for Writer {}

    impl Writer {
        pub fn shape(&self) -> FilmShape {
            self.shape
        }

        pub fn start(path: &str, shape: FilmShape, sound: Option<FilmSound>) -> Result<Self, DesktopError> {
            let windows = Foundation::get()?;
            let making = Making::get()?;
            let name = HSTRING::from(path);
            let how = windows.attributes().map_err(|e| refused("attributes", e))?;
            // SAFETY: the path outlives the call; each is what the next one asks for.
            unsafe {
                how.SetUINT32(&MF_READWRITE_ENABLE_HARDWARE_TRANSFORMS, 0)
                    // (what it is does not hang on how it is named)
                    .and_then(|()| how.SetGUID(&MF_TRANSCODE_CONTAINERTYPE, &MFTranscodeContainerType_MPEG4))
                    .map_err(|e| refused("attributes", e))?;
                let writer: IMFSinkWriter =
                    made(|out| (making.writer)(PCWSTR(name.as_ptr()), std::ptr::null_mut(), how.as_raw(), out))
                        .map_err(|e| refused("the file", e))?;
                let written = windows
                    .video(&MFVideoFormat_H264)
                    .and_then(|t| {
                        said(&t, shape)?;
                        t.SetUINT32(&MF_MT_AVG_BITRATE, shape.bits)?;
                        t.SetUINT32(&MF_MT_MPEG2_PROFILE, eAVEncH264VProfile_High.0 as u32)?;
                        t.SetUINT32(&MF_MT_MAX_KEYFRAME_SPACING, shape.rate * shape.whole_every.max(1))?;
                        Ok(t)
                    })
                    .map_err(|e| refused("its kind", e))?;
                let drawn = windows
                    .video(&MFVideoFormat_NV12)
                    .and_then(|t| {
                        said(&t, shape)?;
                        t.SetUINT32(&MF_MT_DEFAULT_STRIDE, shape.width)?;
                        Ok(t)
                    })
                    .map_err(|e| refused("its kind", e))?;
                let track = writer
                    .AddStream(&written)
                    .map_err(|e| refused("no film of that kind", e))?;
                // (no picture made of a later one: with those the first is shown a picture's time late, a gap where a film is
                // played over and over)
                let order = windows.attributes().map_err(|e| refused("attributes", e))?;
                order
                    .SetUINT32(&CODECAPI_AVEncMPVDefaultBPictureCount, 0)
                    .and_then(|()| writer.SetInputMediaType(track, &drawn, &order))
                    .map_err(|e| refused("no encoder", e))?;
                let voice = match sound {
                    None => None,
                    Some(sound) => {
                        let kind = |k, bytes_a_second: u32, frame: Option<u32>| {
                            windows
                                .sound(k)
                                .and_then(|t| {
                                    t.SetUINT32(&MF_MT_AUDIO_BITS_PER_SAMPLE, 16)?;
                                    t.SetUINT32(&MF_MT_AUDIO_NUM_CHANNELS, 2)?;
                                    t.SetUINT32(&MF_MT_AUDIO_SAMPLES_PER_SECOND, sound.rate)?;
                                    t.SetUINT32(&MF_MT_AUDIO_AVG_BYTES_PER_SECOND, bytes_a_second)?;
                                    if let Some(n) = frame {
                                        t.SetUINT32(&MF_MT_AUDIO_BLOCK_ALIGNMENT, n)?;
                                    }
                                    Ok(t)
                                })
                                .map_err(|e| refused("the sound's kind", e))
                        };
                        let written = kind(&MFAudioFormat_AAC, sound.bits / 8, None)?;
                        let heard = kind(&MFAudioFormat_PCM, sound.rate * FRAME as u32, Some(FRAME as u32))?;
                        let track = writer
                            .AddStream(&written)
                            .and_then(|n| writer.SetInputMediaType(n, &heard, None).map(|()| n))
                            .map_err(|e| refused("no encoder for the sound", e))?;
                        Some(Voice {
                            track,
                            sound,
                            written: 0,
                        })
                    }
                };
                writer.BeginWriting().map_err(|e| refused("the beginning", e))?;
                Ok(Self {
                    writer,
                    making,
                    track,
                    shape,
                    voice,
                })
            }
        }

        /// Windows' own memory, `size` bytes of it filled by `fill`, `at` hundreds of nanoseconds from the beginning on for `long`.
        fn sample<T>(
            &self,
            size: usize,
            at: i64,
            long: i64,
            fill: impl FnOnce(&mut [u8]) -> T,
        ) -> windows_core::Result<(IMFSample, T)> {
            // SAFETY: the memory is Windows' own and as large as was asked for, written only while it is locked.
            unsafe {
                let memory: IMFMediaBuffer = made(|out| (self.making.memory)(size as u32, out))?;
                let mut first = std::ptr::null_mut();
                memory.Lock(&mut first, None, None)?;
                first.write_bytes(0, size);
                let said = fill(std::slice::from_raw_parts_mut(first, size));
                memory.Unlock()?;
                memory.SetCurrentLength(size as u32)?;
                let sample: IMFSample = made(|out| (self.making.sample)(out))?;
                sample.AddBuffer(&memory)?;
                sample.SetSampleTime(at)?;
                sample.SetSampleDuration(long)?;
                Ok((sample, said))
            }
        }

        /// The sound up to `until_us`, or all that is left of it. It goes beside the pictures: a track far ahead of the other
        /// would be held up until that has come.
        fn hear(&mut self, until_us: Option<u64>) -> Result<(), DesktopError> {
            let Some(mut voice) = self.voice.take() else {
                return Ok(());
            };
            let rate = u64::from(voice.sound.rate);
            let time = |bytes: usize| ((bytes / FRAME) as u64 * 10_000_000 / rate) as i64;
            let mut went = Ok(());
            while went.is_ok()
                && voice.written < voice.sound.pcm.len()
                && until_us.is_none_or(|us| time(voice.written) < us as i64 * 10)
            {
                let from = voice.written;
                let to = (from + PACKET * FRAME).min(voice.sound.pcm.len());
                let piece = &voice.sound.pcm[from..to];
                went = self
                    .sample(piece.len(), time(from), time(to) - time(from), |m| {
                        m.copy_from_slice(piece)
                    })
                    // SAFETY: the writer keeps the sample itself.
                    .and_then(|(s, ())| unsafe { self.writer.WriteSample(voice.track, &s) })
                    .map_err(|e| refused("the sound's encoder", e));
                voice.written = to;
            }
            self.voice = Some(voice);
            went
        }

        pub fn add(&mut self, picture: &[u8], pitch: usize, at_us: u64, for_us: u64) -> Result<(), DesktopError> {
            let (width, height) = (self.shape.width as usize, self.shape.height as usize);
            // (in hundreds of nanoseconds)
            let made = self.sample(width * height / 2 * 3, at_us as i64 * 10, for_us as i64 * 10, |m| {
                planes(picture, pitch, width, height, m)
            });
            let (sample, whole) = made.map_err(|e| refused("a picture", e))?;
            if !whole {
                return Err(super::told(format!("a picture of another shape than {width}x{height}")));
            }
            // SAFETY: the writer keeps the sample itself. (It waits here while the encoder is behind.)
            unsafe { self.writer.WriteSample(self.track, &sample) }.map_err(|e| refused("the encoder", e))?;
            self.hear(Some(at_us + for_us))
        }

        pub fn finish(mut self) -> Result<(), DesktopError> {
            self.hear(None)?;
            // SAFETY: the last call on it.
            unsafe { self.writer.Finalize() }.map_err(|e| refused("the end", e))
        }
    }

    /// What is the same of the film as it is drawn and as it is written: its size, its speed and what its colours mean.
    fn said(t: &IMFMediaType, shape: FilmShape) -> windows_core::Result<()> {
        let both = |a: u32, b: u32| u64::from(a) << 32 | u64::from(b);
        // SAFETY: only sets numbers.
        unsafe {
            t.SetUINT64(&MF_MT_FRAME_SIZE, both(shape.width, shape.height))?;
            t.SetUINT64(&MF_MT_FRAME_RATE, both(shape.rate, 1))?;
            t.SetUINT64(&MF_MT_PIXEL_ASPECT_RATIO, both(1, 1))?;
            t.SetUINT32(&MF_MT_INTERLACE_MODE, MFVideoInterlace_Progressive.0 as u32)?;
            t.SetUINT32(&MF_MT_YUV_MATRIX, MFVideoTransferMatrix_BT709.0 as u32)?;
            t.SetUINT32(&MF_MT_VIDEO_PRIMARIES, MFVideoPrimaries_BT709.0 as u32)?;
            t.SetUINT32(&MF_MT_TRANSFER_FUNCTION, MFVideoTransFunc_709.0 as u32)?;
            t.SetUINT32(&MF_MT_VIDEO_NOMINAL_RANGE, MFNominalRange_16_235.0 as u32)
        }
    }
}

#[cfg(not(windows))]
mod os {
    use super::{FilmShape, FilmSound};
    use crate::DesktopError;

    /// There is none.
    pub enum Writer {}

    impl Writer {
        pub fn start(_: &str, _: FilmShape, _: Option<FilmSound>) -> Result<Self, DesktopError> {
            Err(DesktopError::Missing {
                reason: "no Windows".to_owned(),
            })
        }

        pub fn shape(&self) -> FilmShape {
            match *self {}
        }

        pub fn add(&mut self, _: &[u8], _: usize, _: u64, _: u64) -> Result<(), DesktopError> {
            match *self {}
        }

        pub fn finish(self) -> Result<(), DesktopError> {
            match self {}
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    const SHAPE: FilmShape = FilmShape {
        width: 1080,
        height: 1350,
        rate: 30,
        bits: 4_000_000,
        whole_every: 5,
    };

    #[test]
    fn a_film_has_a_shape_a_video_can_have() {
        for bad in [
            FilmShape { width: 1079, ..SHAPE },
            FilmShape { height: 1351, ..SHAPE },
            FilmShape { height: 0, ..SHAPE },
            FilmShape { rate: 0, ..SHAPE },
        ] {
            assert!(matches!(
                Film::start("nowhere".to_owned(), bad, None),
                Err(DesktopError::Refused { .. })
            ));
        }
        let sound = |rate: u32, bytes: usize| FilmSound {
            rate,
            pcm: vec![0; bytes],
            bits: 192_000,
        };
        for bad in [
            sound(22_050, 400),
            sound(96_000, 400),
            sound(48_000, 0),
            sound(48_000, 401),
        ] {
            assert!(matches!(
                Film::start("nowhere".to_owned(), SHAPE, Some(bad)),
                Err(DesktopError::Refused { .. })
            ));
        }
    }

    #[cfg(not(windows))]
    #[test]
    fn elsewhere_there_is_no_encoder() {
        assert!(matches!(
            Film::start("nowhere".to_owned(), SHAPE, None),
            Err(DesktopError::Missing { .. })
        ));
    }

    /// Written and read back: every picture, at its time, in its colours, and no sound.
    #[cfg(windows)]
    #[test]
    fn what_is_written_can_be_seen() {
        let dir = std::env::temp_dir().join(format!("siren-film-{}", std::process::id()));
        std::fs::create_dir_all(&dir).unwrap();
        let to = dir.join("한글 노래.part").to_str().unwrap().to_owned();
        let (w, h, pitch) = (SHAPE.width as usize, SHAPE.height as usize, 1080 * 4 + 64);
        let film = Film::start(to.clone(), SHAPE, None).unwrap();
        let mut picture = vec![255_u8; pitch * h];
        // (a grey of its number at the left, red over blue at the right)
        let grey = |n: usize| (20 + n * 5) as u8;
        for n in 0..40 {
            for y in 0..h {
                for x in 0..w {
                    let ink = match (x < w / 2, y < h / 2) {
                        (true, _) => [grey(n); 3],
                        (_, true) => [0, 0, 255],
                        _ => [255, 0, 0],
                    };
                    picture[y * pitch + x * 4..][..3].copy_from_slice(&ink);
                }
            }
            film.add(picture.as_ptr() as i64, pitch as u32, n as u64 * 1_000_000 / 30, 33_333)
                .unwrap();
        }
        film.finish().unwrap();
        assert!(film.finish().is_err());
        let facts = crate::clip::clip_facts(to.clone()).unwrap();
        assert_eq!(
            (
                facts.kind.as_str(),
                facts.width,
                facts.height,
                facts.pictures,
                facts.sound,
                facts.hdr
            ),
            ("avc1", 1080, 1350, 40, false, false)
        );
        assert!(facts.length_ms.abs_diff(1333) < 40, "{} ms", facts.length_ms);
        let seen = crate::clip::Clip::open(to).unwrap();
        for n in 0..40 {
            let at = seen.next().unwrap().unwrap_or_else(|| panic!("only {n}"));
            assert!(at.abs_diff(n as u64 * 1000 / 30) <= 1, "{n} at {at}");
            seen.draw(picture.as_mut_ptr() as i64, pitch as u32, 1080, 1350)
                .unwrap();
            let ink = |x: usize, y: usize| -> [u8; 3] { picture[y * pitch + x * 4..][..3].try_into().unwrap() };
            let near = |a: [u8; 3], b: [u8; 3]| a.iter().zip(b).all(|(a, b)| a.abs_diff(b) <= 6);
            assert!(near(ink(200, 700), [grey(n); 3]), "{n}: {:?}", ink(200, 700));
            assert!(near(ink(800, 200), [0, 0, 255]), "{n}: {:?}", ink(800, 200));
            assert!(near(ink(800, 1100), [255, 0, 0]), "{n}: {:?}", ink(800, 1100));
        }
        assert_eq!(seen.next().unwrap(), None);
        drop(seen);
        std::fs::remove_dir_all(&dir).unwrap();
    }

    /// A film with sound: as long as was asked for, and heard when it is to be.
    #[cfg(windows)]
    #[test]
    fn what_is_written_can_be_heard() {
        let dir = std::env::temp_dir().join(format!("siren-heard-{}", std::process::id()));
        std::fs::create_dir_all(&dir).unwrap();
        for rate in [44_100_u32, 48_000] {
            let to = dir.join(format!("{rate}.mp4")).to_str().unwrap().to_owned();
            // (3 s, a loud second in their middle)
            let pcm = (0..rate as usize * 3)
                .flat_map(|i| {
                    let loud = i / rate as usize == 1;
                    let s = (i as f64 * 1000.0 * std::f64::consts::TAU / f64::from(rate)).sin()
                        * if loud { 20_000.0 } else { 0.0 };
                    [(s as i16).to_le_bytes(); 2].concat()
                })
                .collect();
            let film = Film::start(
                to.clone(),
                SHAPE,
                Some(FilmSound {
                    rate,
                    pcm,
                    bits: 192_000,
                }),
            )
            .unwrap();
            let picture = vec![90_u8; 1080 * 4 * 1350];
            for n in 0..90 {
                film.add(picture.as_ptr() as i64, 1080 * 4, n * 1_000_000 / 30, 33_333)
                    .unwrap();
            }
            film.finish().unwrap();
            let facts = crate::clip::clip_facts(to.clone()).unwrap();
            assert!(facts.sound);
            assert_eq!(facts.pictures, 90);
            let (from, heard) = crate::clip::os::heard(&to).unwrap();
            let ms = |frame: usize| from as f64 / 10_000.0 + frame as f64 * 1000.0 / f64::from(rate);
            let loud = |s: &[i16]| s[0].unsigned_abs() > 5_000;
            let frames = heard.as_chunks::<2>().0;
            let on = ms(frames.iter().position(|s| loud(s)).unwrap());
            let off = ms(frames.iter().rposition(|s| loud(s)).unwrap());
            println!(
                "{rate}: from {from}, {} frames, loud from {on:.1} to {off:.1} ms of {:.1}",
                frames.len(),
                ms(frames.len())
            );
            assert!(
                (on - 1000.0).abs() < 30.0 && (off - 2000.0).abs() < 30.0,
                "{on} to {off}"
            );
            assert!((ms(frames.len()) - 3000.0).abs() < 60.0);
        }
        std::fs::remove_dir_all(&dir).unwrap();
    }
}

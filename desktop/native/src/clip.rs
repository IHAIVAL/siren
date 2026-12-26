//! Moving covers: a video's pictures, one after another, as the app draws them. Windows' own decoder reads them (Media
//! Foundation's Source Reader), without the graphics card, so a card that Windows takes away (card.rs) stops nothing here. The
//! sound of a file is never opened. Everything waits for its result: one thread of the app's own for each video.

use crate::DesktopError;
use crate::mp4::{Movie, Trouble};
use crate::music::SongBytes;
use std::path::Path;
use std::sync::{Arc, Mutex, PoisonError};

/// What a file holds, read without Windows.
#[derive(Clone, Debug, PartialEq, uniffi::Record)]
pub struct ClipFacts {
    /// How its pictures are packed: "avc1" is H.264, "hvc1" or "hev1" H.265.
    pub kind: String,
    /// As shown: a video taken on its side is already turned.
    pub width: u32,
    pub height: u32,
    pub length_ms: u64,
    pub pictures: u32,
    /// Brighter than an ordinary screen can show.
    pub hdr: bool,
    pub sound: bool,
}

#[uniffi::export]
pub fn clip_facts(path: String) -> Result<ClipFacts, DesktopError> {
    Movie::read(Path::new(&path)).map(|m| facts(&m)).map_err(told)
}

/// Writes the video of `from`, without its sound, to `to`: the same pictures, in a file every player can read and begin
/// again. A protected file is refused.
#[uniffi::export]
pub fn clip_bare(from: String, to: String) -> Result<ClipFacts, DesktopError> {
    let m = Movie::read(Path::new(&from)).map_err(told)?;
    m.copy(Path::new(&from), Path::new(&to)).map_err(told)?;
    Ok(ClipFacts {
        sound: false,
        ..facts(&m)
    })
}

fn facts(m: &Movie) -> ClipFacts {
    ClipFacts {
        kind: String::from_utf8_lossy(&m.kind).into_owned(),
        width: m.width,
        height: m.height,
        length_ms: m.length_ms(),
        pictures: m.pictures() as u32,
        hdr: m.hdr,
        sound: m.sound,
    }
}

fn told(t: Trouble) -> DesktopError {
    DesktopError::Refused {
        reason: match t {
            Trouble::File(why) => why,
            Trouble::Broken(what) => format!("not a video this can read: {what}"),
            Trouble::Locked => "protected".to_owned(),
        },
    }
}

/// How large a video's pictures are shown, in points of the video.
#[derive(Clone, Copy, Debug, PartialEq, uniffi::Record)]
pub struct ClipSize {
    pub width: u32,
    pub height: u32,
}

/// One open video.
#[derive(uniffi::Object)]
pub struct Clip(Mutex<os::Reader>);

#[uniffi::export]
impl Clip {
    /// Missing: this Windows has no such decoder (an N edition without its media pack).
    #[uniffi::constructor]
    pub fn open(path: String) -> Result<Arc<Self>, DesktopError> {
        os::Reader::open(&path).map(|r| Arc::new(Self(Mutex::new(r))))
    }

    /// A video that is no file: read from `bytes` as it is needed, on a thread of its own, and nothing of it is kept.
    #[uniffi::constructor]
    pub fn open_bytes(bytes: Arc<dyn SongBytes>) -> Result<Arc<Self>, DesktopError> {
        os::Reader::open_bytes(bytes).map(|r| Arc::new(Self(Mutex::new(r))))
    }

    pub fn size(&self) -> ClipSize {
        self.at_work().size()
    }

    /// Goes on to the next picture and says when it is shown, in milliseconds from the beginning; None after the last one,
    /// and then the first one is next again.
    pub fn next(&self) -> Result<Option<u64>, DesktopError> {
        self.at_work().next()
    }

    /// The next picture is the last one before `ms` that can be shown without others.
    pub fn seek(&self, ms: u64) -> Result<(), DesktopError> {
        self.at_work().seek(ms)
    }

    /// Draws the picture [`Clip::next`] went to, as large as `width` times `height`, blue, green, red and a full fourth.
    /// `at`: where in memory, `pitch` bytes from one line to the next and `pitch` times `height` in all, which are the
    /// caller's and stay so until this returns.
    pub fn draw(&self, at: i64, pitch: u32, width: u32, height: u32) -> Result<(), DesktopError> {
        let bytes = pitch as usize * height as usize;
        if at == 0 || width == 0 || height == 0 || (pitch as usize) < width as usize * 4 {
            return Err(DesktopError::Refused {
                reason: format!("nowhere to draw {width}x{height}, {pitch} a line"),
            });
        }
        // SAFETY: the caller's memory of that many bytes, and nobody else's during the call (see above).
        let to = unsafe { std::slice::from_raw_parts_mut(at as usize as *mut u8, bytes) };
        self.at_work().draw(crate::nv12::Paper {
            to,
            pitch: pitch as usize,
            width: width as usize,
            height: height as usize,
        })
    }
}

impl Clip {
    fn at_work(&self) -> std::sync::MutexGuard<'_, os::Reader> {
        self.0.lock().unwrap_or_else(PoisonError::into_inner)
    }
}

#[cfg(windows)]
pub(crate) mod os {
    use super::ClipSize;
    use crate::DesktopError;
    use crate::film::{Answers, Film};
    use crate::music::SongBytes;
    use crate::nv12::{Drawer, Look, Matrix, Paper, Planes};
    use std::ffi::c_void;
    use std::sync::{Arc, OnceLock};
    use windows::Win32::Media::MediaFoundation::{
        IMF2DBuffer2, IMFAttributes, IMFByteStream, IMFMediaBuffer, IMFMediaType, IMFSample, IMFSourceReader,
        MF_ACCESSMODE_READ, MF_BYTESTREAM_CONTENT_TYPE, MF_FILE_ACCESSMODE, MF_FILE_FLAGS, MF_FILE_OPENMODE,
        MF_FILEFLAGS_NONE, MF_MT_DEFAULT_STRIDE, MF_MT_FRAME_SIZE, MF_MT_GEOMETRIC_APERTURE, MF_MT_MAJOR_TYPE,
        MF_MT_MINIMUM_DISPLAY_APERTURE, MF_MT_SUBTYPE, MF_MT_VIDEO_NOMINAL_RANGE, MF_MT_VIDEO_ROTATION,
        MF_MT_YUV_MATRIX, MF_OPENMODE_FAIL_IF_NOT_EXIST, MF_SOURCE_READER_ALL_STREAMS, MF_SOURCE_READER_DISABLE_DXVA,
        MF_SOURCE_READER_FIRST_VIDEO_STREAM, MF_SOURCE_READERF_CURRENTMEDIATYPECHANGED, MF_SOURCE_READERF_ENDOFSTREAM,
        MF_SOURCE_READERF_ERROR, MF_VERSION, MF2DBuffer_LockFlags_Read, MFMediaType_Audio, MFMediaType_Video,
        MFNominalRange_0_255, MFSTARTUP_LITE, MFVideoArea, MFVideoFormat_NV12, MFVideoTransferMatrix_BT601,
        MFVideoTransferMatrix_BT709, MFVideoTransferMatrix_BT2020_10, MFVideoTransferMatrix_BT2020_12,
        MFVideoTransferMatrix_SMPTE240M,
    };
    use windows::Win32::System::Com::CoIncrementMTAUsage;
    use windows::Win32::System::Com::StructuredStorage::PROPVARIANT;
    use windows::Win32::System::LibraryLoader::{GetProcAddress, LOAD_LIBRARY_SEARCH_SYSTEM32, LoadLibraryExW};
    use windows_core::{GUID, HRESULT, HSTRING, Interface, PCSTR, PCWSTR, Type, s, w};

    const VIDEO: u32 = MF_SOURCE_READER_FIRST_VIDEO_STREAM.0 as u32;

    pub(crate) fn refused(what: &str, e: windows_core::Error) -> DesktopError {
        DesktopError::Refused {
            reason: format!("{what}: {e}"),
        }
    }

    pub(crate) type Out = *mut *mut c_void;

    /// The doors into Media Foundation, looked for when the first video is opened: an N edition of Windows has none of its
    /// files, and a program that names them does not start there.
    pub(crate) struct Foundation {
        attributes: unsafe extern "system" fn(Out, u32) -> HRESULT,
        media_type: unsafe extern "system" fn(Out) -> HRESULT,
        file: unsafe extern "system" fn(MF_FILE_ACCESSMODE, MF_FILE_OPENMODE, MF_FILE_FLAGS, PCWSTR, Out) -> HRESULT,
        reader: unsafe extern "system" fn(*mut c_void, *mut c_void, Out) -> HRESULT,
        answers: Answers,
    }

    /// Where a video's bytes are.
    enum From {
        File(String),
        Memory(Arc<Film>),
    }

    impl From {
        /// `e`, or why there were no more bytes, which Media Foundation does not know.
        fn why(&self, e: DesktopError) -> DesktopError {
            match self {
                From::Memory(film) => film.broke().map_or(e, |reason| DesktopError::Refused { reason }),
                From::File(_) => e,
            }
        }
    }

    impl Foundation {
        pub(crate) fn get() -> Result<&'static Self, DesktopError> {
            static ONE: OnceLock<Result<Foundation, String>> = OnceLock::new();
            ONE.get_or_init(Self::start)
                .as_ref()
                .map_err(|why| DesktopError::Missing { reason: why.clone() })
        }

        fn start() -> Result<Self, String> {
            let (platform, reading) = (w!("mfplat.dll"), w!("mfreadwrite.dll"));
            // SAFETY: each is the function of that name, as mfapi.h and mfreadwrite.h declare it. The first call is made once for
            // the whole program and never taken back: every thread that has not said otherwise can then use what is made here;
            // the second starts Media Foundation without its network part.
            unsafe {
                let all = Self {
                    attributes: door(platform, s!("MFCreateAttributes"))?,
                    media_type: door(platform, s!("MFCreateMediaType"))?,
                    file: door(platform, s!("MFCreateFile"))?,
                    reader: door(reading, s!("MFCreateSourceReaderFromByteStream"))?,
                    answers: Answers {
                        result: door(platform, s!("MFCreateAsyncResult"))?,
                        told: door(platform, s!("MFInvokeCallback"))?,
                    },
                };
                let startup: unsafe extern "system" fn(u32, u32) -> HRESULT = door(platform, s!("MFStartup"))?;
                CoIncrementMTAUsage().map_err(|e| e.to_string())?;
                startup(MF_VERSION, MFSTARTUP_LITE)
                    .ok()
                    .map_err(|e| format!("media foundation does not start: {e}"))?;
                Ok(all)
            }
        }

        pub(crate) fn attributes(&self) -> windows_core::Result<IMFAttributes> {
            // SAFETY: hands out one of what is asked for, or an error.
            made(|out| unsafe { (self.attributes)(out, 2) })
        }

        fn nv12(&self) -> windows_core::Result<IMFMediaType> {
            self.video(&MFVideoFormat_NV12)
        }

        /// A video of `kind`, of which nothing else is said yet.
        pub(crate) fn video(&self, kind: &GUID) -> windows_core::Result<IMFMediaType> {
            self.media(&MFMediaType_Video, kind)
        }

        /// Sound of `kind`, as above.
        pub(crate) fn sound(&self, kind: &GUID) -> windows_core::Result<IMFMediaType> {
            self.media(&MFMediaType_Audio, kind)
        }

        fn media(&self, of: &GUID, kind: &GUID) -> windows_core::Result<IMFMediaType> {
            // SAFETY: as above; the two are what makes it one of that kind.
            unsafe {
                let t: IMFMediaType = made(|out| (self.media_type)(out))?;
                t.SetGUID(&MF_MT_MAJOR_TYPE, of)?;
                t.SetGUID(&MF_MT_SUBTYPE, kind)?;
                Ok(t)
            }
        }

        fn file(&self, path: &str) -> Result<IMFByteStream, DesktopError> {
            let name = HSTRING::from(path);
            // SAFETY: the path outlives the call.
            let file: IMFByteStream = made(|out| unsafe {
                (self.file)(
                    MF_ACCESSMODE_READ,
                    MF_OPENMODE_FAIL_IF_NOT_EXIST,
                    MF_FILEFLAGS_NONE,
                    PCWSTR(name.as_ptr()),
                    out,
                )
            })
            .map_err(|e| refused("the file", e))?;
            // (what it is does not hang on how it is named)
            if let Ok(a) = file.cast::<IMFAttributes>() {
                // SAFETY: a name and a text of its own.
                let _ = unsafe { a.SetString(&MF_BYTESTREAM_CONTENT_TYPE, w!("video/mp4")) };
            }
            Ok(file)
        }

        fn reader(&self, from: &From) -> Result<IMFSourceReader, DesktopError> {
            let bytes = match from {
                From::File(path) => self.file(path)?,
                From::Memory(film) => film.stream(self.answers),
            };
            // SAFETY: each is what the next one asks for.
            unsafe {
                let how = self.attributes().map_err(|e| refused("attributes", e))?;
                let _ = how.SetUINT32(&MF_SOURCE_READER_DISABLE_DXVA, 1);
                let reader: IMFSourceReader =
                    made(|out| (self.reader)(bytes.as_raw(), how.as_raw(), out)).map_err(|e| refused("reading", e))?;
                reader
                    .SetStreamSelection(MF_SOURCE_READER_ALL_STREAMS.0 as u32, false)
                    .and_then(|()| reader.SetStreamSelection(VIDEO, true))
                    .map_err(|e| refused("no video", e))?;
                let nv12 = self.nv12().map_err(|e| refused("its kind", e))?;
                reader
                    .SetCurrentMediaType(VIDEO, None, &nv12)
                    .map_err(|e| refused("no decoder", e))?;
                Ok(reader)
            }
        }
    }

    /// What Windows' own decoder hears of the film at `path`, for the tests: 16 bits left and right in turn, from how many
    /// hundreds of nanoseconds on.
    #[cfg(test)]
    pub(crate) fn heard(path: &str) -> Result<(i64, Vec<i16>), DesktopError> {
        use windows::Win32::Media::MediaFoundation::{MF_SOURCE_READER_FIRST_AUDIO_STREAM, MFAudioFormat_PCM};
        const SOUND: u32 = MF_SOURCE_READER_FIRST_AUDIO_STREAM.0 as u32;
        let windows = Foundation::get()?;
        let reader = windows.reader(&From::File(path.to_owned()))?;
        let read = || -> windows_core::Result<(i64, Vec<i16>)> {
            let (mut from, mut all) = (None, Vec::new());
            // SAFETY: as in `reader` and `Reader::next`.
            unsafe {
                reader.SetStreamSelection(MF_SOURCE_READER_ALL_STREAMS.0 as u32, false)?;
                reader.SetStreamSelection(SOUND, true)?;
                reader.SetCurrentMediaType(SOUND, None, &windows.sound(&MFAudioFormat_PCM)?)?;
                loop {
                    let (mut flags, mut at, mut sample) = (0, 0, None);
                    reader.ReadSample(SOUND, 0, None, Some(&mut flags), Some(&mut at), Some(&mut sample))?;
                    if let Some(s) = sample {
                        from.get_or_insert(at);
                        with_bytes(&s.ConvertToContiguousBuffer()?, |b, _| {
                            all.extend(b.as_chunks().0.iter().map(|c| i16::from_le_bytes(*c)));
                        })?;
                    }
                    if flags & MF_SOURCE_READERF_ENDOFSTREAM.0 as u32 != 0 {
                        return Ok((from.unwrap_or_default(), all));
                    }
                }
            }
        };
        read().map_err(|e| refused("the sound", e))
    }

    /// The function `name` of Windows' own `file`.
    ///
    /// # Safety
    /// `F` is that function's type, a pointer to it.
    pub(crate) unsafe fn door<F: Copy>(file: PCWSTR, name: PCSTR) -> Result<F, String> {
        const { assert!(size_of::<F>() == size_of::<usize>()) };
        // SAFETY: from Windows' own folder, and it stays loaded; both names end in a zero. The rest is the caller's word.
        unsafe {
            let library = LoadLibraryExW(file, None, LOAD_LIBRARY_SEARCH_SYSTEM32)
                .map_err(|e| format!("no media foundation: {e}"))?;
            let at = GetProcAddress(library, name).ok_or("media foundation without a door")?;
            Ok(std::mem::transmute_copy(&at))
        }
    }

    pub(crate) fn made<T: Interface>(make: impl FnOnce(Out) -> HRESULT) -> windows_core::Result<T> {
        let mut out = std::ptr::null_mut();
        make(&mut out).ok()?;
        // SAFETY: on success it is one of what was asked for, handed over; none is an error.
        unsafe { T::from_abi(out) }
    }

    /// How the decoder lays its pictures out.
    #[derive(Clone, Copy)]
    struct Shape {
        /// Lines and points of the whole plane, the ones nobody shows with them.
        lines: usize,
        pitch: usize,
        left: usize,
        top: usize,
        width: usize,
        height: usize,
        look: Look,
    }

    impl Shape {
        fn of(reader: &IMFSourceReader) -> windows_core::Result<Self> {
            // SAFETY: only asks; every answer is checked before it is used.
            unsafe {
                let is = reader.GetCurrentMediaType(VIDEO)?;
                let size = is.GetUINT64(&MF_MT_FRAME_SIZE)?;
                let (across, lines) = ((size >> 32) as usize, (size & 0xffff_ffff) as usize);
                let shown = [MF_MT_MINIMUM_DISPLAY_APERTURE, MF_MT_GEOMETRIC_APERTURE]
                    .iter()
                    .find_map(|part| {
                        let mut a = [0; size_of::<MFVideoArea>()];
                        let mut n = 0;
                        is.GetBlob(part, &mut a, Some(&mut n)).ok()?;
                        (n as usize == a.len()).then_some(())?;
                        let a = std::ptr::read_unaligned(a.as_ptr().cast::<MFVideoArea>());
                        let (l, t) = (
                            usize::try_from(a.OffsetX.value).ok()?,
                            usize::try_from(a.OffsetY.value).ok()?,
                        );
                        let (w, h) = (usize::try_from(a.Area.cx).ok()?, usize::try_from(a.Area.cy).ok()?);
                        (w > 0 && h > 0 && l + w <= across && t + h <= lines).then_some((l, t, w, h))
                    });
                let (left, top, width, height) = shown.unwrap_or((0, 0, across, lines));
                let turned = |t: &IMFMediaType| t.GetUINT32(&MF_MT_VIDEO_ROTATION).ok();
                // (what is not said is as players take it: a large video in HD's colours, a small one in the old ones)
                let matrix = match is.GetUINT32(&MF_MT_YUV_MATRIX).map_or(0, |m| m as i32) {
                    m if m == MFVideoTransferMatrix_BT709.0 || m == MFVideoTransferMatrix_SMPTE240M.0 => Matrix::Bt709,
                    m if m == MFVideoTransferMatrix_BT601.0 => Matrix::Bt601,
                    m if m == MFVideoTransferMatrix_BT2020_10.0 || m == MFVideoTransferMatrix_BT2020_12.0 => {
                        Matrix::Bt2020
                    }
                    _ if width.max(height) >= 1280 || width.min(height) >= 720 => Matrix::Bt709,
                    _ => Matrix::Bt601,
                };
                let full = is
                    .GetUINT32(&MF_MT_VIDEO_NOMINAL_RANGE)
                    .is_ok_and(|r| r as i32 == MFNominalRange_0_255.0);
                let stride = is.GetUINT32(&MF_MT_DEFAULT_STRIDE).map_or(0, |s| s as i32);
                let turns = turned(&is)
                    .or_else(|| turned(&reader.GetNativeMediaType(VIDEO, 0).ok()?))
                    .unwrap_or(0)
                    / 90
                    % 4;
                Ok(Self {
                    lines,
                    pitch: usize::try_from(stride).ok().filter(|s| *s >= across).unwrap_or(across),
                    left,
                    top,
                    width,
                    height,
                    look: Look {
                        matrix,
                        full,
                        turns: turns as u8,
                    },
                })
            }
        }
    }

    pub struct Reader {
        reader: IMFSourceReader,
        from: From,
        shape: Shape,
        picture: Option<IMFSample>,
        ended: bool,
        drawer: Drawer,
    }

    // SAFETY: made and used in the multithreaded apartment (see [`Foundation::start`]), where every thread may use them, and
    // by one thread at a time (the caller's lock).
    unsafe impl Send for Reader {}

    impl Reader {
        pub fn open(path: &str) -> Result<Self, DesktopError> {
            Self::begin(From::File(path.to_owned()))
        }

        pub fn open_bytes(bytes: Arc<dyn SongBytes>) -> Result<Self, DesktopError> {
            Self::begin(From::Memory(Film::new(bytes)))
        }

        fn begin(from: From) -> Result<Self, DesktopError> {
            let reader = Foundation::get()?.reader(&from).map_err(|e| from.why(e))?;
            Ok(Self {
                shape: Shape::of(&reader).map_err(|e| refused("its shape", e))?,
                reader,
                from,
                picture: None,
                ended: false,
                drawer: Drawer::default(),
            })
        }

        pub fn size(&self) -> ClipSize {
            let (w, h) = (self.shape.width as u32, self.shape.height as u32);
            if self.shape.look.turns.is_multiple_of(2) {
                ClipSize { width: w, height: h }
            } else {
                ClipSize { width: h, height: w }
            }
        }

        pub fn seek(&mut self, ms: u64) -> Result<(), DesktopError> {
            self.picture = None;
            self.ended = false;
            let to = PROPVARIANT::from(ms as i64 * 10_000);
            // SAFETY: the time is read during the call. (No format named: hundreds of nanoseconds.)
            if unsafe { self.reader.SetCurrentPosition(&GUID::zeroed(), &to) }.is_ok() {
                return Ok(());
            }
            // (a file that cannot be gone back in: opened again, it stands at its beginning)
            self.reader = Foundation::get()?.reader(&self.from).map_err(|e| self.from.why(e))?;
            Ok(())
        }

        pub fn next(&mut self) -> Result<Option<u64>, DesktopError> {
            if self.ended {
                self.seek(0)?;
            }
            // (the picture before is given back first: the decoder has only so many)
            self.picture = None;
            loop {
                let (mut flags, mut at, mut sample) = (0, 0, None);
                // SAFETY: the three are written during the call.
                unsafe {
                    self.reader
                        .ReadSample(VIDEO, 0, None, Some(&mut flags), Some(&mut at), Some(&mut sample))
                }
                .map_err(|e| self.from.why(refused("the next picture", e)))?;
                let said = |f: i32| flags & f as u32 != 0;
                if said(MF_SOURCE_READERF_ERROR.0) {
                    return Err(self.from.why(DesktopError::Refused {
                        reason: "the decoder broke".to_owned(),
                    }));
                }
                if said(MF_SOURCE_READERF_CURRENTMEDIATYPECHANGED.0) {
                    self.shape = Shape::of(&self.reader).map_err(|e| refused("its shape", e))?;
                }
                self.ended |= said(MF_SOURCE_READERF_ENDOFSTREAM.0);
                if sample.is_some() {
                    self.picture = sample;
                    return Ok(Some((at.max(0) / 10_000) as u64));
                }
                if self.ended {
                    return Ok(None);
                }
            }
        }

        pub fn draw(&mut self, mut paper: Paper) -> Result<(), DesktopError> {
            let nothing = || DesktopError::Refused {
                reason: "no picture".to_owned(),
            };
            let sample = self.picture.as_ref().ok_or_else(nothing)?;
            // SAFETY: only asks for the picture's memory.
            let buffer = unsafe { sample.ConvertToContiguousBuffer() }.map_err(|e| refused("the picture", e))?;
            let (shape, drawer) = (self.shape, &mut self.drawer);
            let drawn = with_bytes(&buffer, |bytes, pitch| {
                let pitch = pitch.unwrap_or(shape.pitch);
                // (some decoders have more lines than they say, up to a whole block of 16)
                let blocks = shape.lines.next_multiple_of(16);
                let lines = if bytes.len() == pitch * blocks / 2 * 3 {
                    blocks
                } else {
                    shape.lines
                };
                let (light, colour) = bytes.split_at_checked(pitch * lines)?;
                let planes = Planes {
                    light,
                    colour,
                    pitch,
                    left: shape.left,
                    top: shape.top,
                    width: shape.width,
                    height: shape.height,
                };
                drawer.draw(&planes, shape.look, &mut paper).then_some(())
            })
            .map_err(|e| refused("the picture", e))?;
            drawn.ok_or_else(|| DesktopError::Refused {
                reason: format!("a picture of another shape than {}x{}", shape.width, shape.height),
            })
        }
    }

    /// `look` at the buffer's bytes, from its first line on, and how far apart its lines are where it says so.
    fn with_bytes<T>(buffer: &IMFMediaBuffer, look: impl FnOnce(&[u8], Option<usize>) -> T) -> windows_core::Result<T> {
        // SAFETY: what is locked is read only until it is unlocked, within the bytes Windows says there are.
        unsafe {
            if let Ok(flat) = buffer.cast::<IMF2DBuffer2>() {
                let (mut first, mut pitch, mut start, mut length) = (std::ptr::null_mut(), 0, std::ptr::null_mut(), 0);
                flat.Lock2DSize(
                    MF2DBuffer_LockFlags_Read,
                    &mut first,
                    &mut pitch,
                    &mut start,
                    &mut length,
                )?;
                let skipped = (first as usize).wrapping_sub(start as usize);
                let r = usize::try_from(pitch)
                    .ok()
                    .filter(|_| skipped <= length as usize)
                    .map(|pitch| {
                        look(
                            std::slice::from_raw_parts(first, length as usize - skipped),
                            Some(pitch),
                        )
                    });
                flat.Unlock2D()?;
                return r.ok_or_else(|| windows_core::Error::from_hresult(HRESULT(0x8000_ffff_u32 as i32)));
            }
            let (mut first, mut length) = (std::ptr::null_mut(), 0);
            buffer.Lock(&mut first, None, Some(&mut length))?;
            let r = look(std::slice::from_raw_parts(first, length as usize), None);
            buffer.Unlock()?;
            Ok(r)
        }
    }
}

#[cfg(not(windows))]
mod os {
    use super::ClipSize;
    use crate::DesktopError;
    use crate::music::SongBytes;
    use crate::nv12::Paper;
    use std::sync::Arc;

    /// There is none.
    pub enum Reader {}

    impl Reader {
        pub fn open(_: &str) -> Result<Self, DesktopError> {
            Err(DesktopError::Missing {
                reason: "no Windows".to_owned(),
            })
        }

        pub fn open_bytes(_: Arc<dyn SongBytes>) -> Result<Self, DesktopError> {
            Self::open("")
        }

        pub fn size(&self) -> ClipSize {
            match *self {}
        }

        pub fn next(&mut self) -> Result<Option<u64>, DesktopError> {
            match *self {}
        }

        pub fn seek(&mut self, _: u64) -> Result<(), DesktopError> {
            match *self {}
        }

        pub fn draw(&mut self, _: Paper) -> Result<(), DesktopError> {
            match *self {}
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    /// Made by us with ffmpeg: desktop/src/test/resources/clips/README.md.
    fn clip(name: &str) -> String {
        format!("{}/../src/test/resources/clips/{name}", env!("CARGO_MANIFEST_DIR"))
    }

    #[test]
    fn what_a_file_holds_and_its_video_alone() {
        let was = clip_facts(clip("tall_with_sound.mp4")).unwrap();
        assert_eq!(
            (
                was.kind.as_str(),
                was.width,
                was.height,
                was.length_ms,
                was.pictures,
                was.hdr,
                was.sound
            ),
            ("avc1", 270, 480, 1000, 24, false, true)
        );
        let to = std::env::temp_dir().join(format!("siren-bare-{}.mp4", std::process::id()));
        let to = to.to_str().unwrap().to_owned();
        let bare = clip_bare(clip("tall_with_sound.mp4"), to.clone()).unwrap();
        assert_eq!(bare, ClipFacts { sound: false, ..was });
        assert_eq!(clip_facts(to.clone()).unwrap(), bare);
        std::fs::remove_file(&to).unwrap();
        assert!(clip_facts(to).is_err());
        assert!(clip_facts(clip("README.md")).is_err());
    }

    #[cfg(not(windows))]
    #[test]
    fn elsewhere_there_is_no_decoder() {
        assert!(matches!(
            Clip::open(clip("square_parts.mp4")),
            Err(DesktopError::Missing { .. })
        ));
    }

    /// Every picture's left half is a grey of its number, its right half red over blue.
    #[cfg(windows)]
    mod seen {
        use super::*;
        use crate::music::SongReadError;
        use std::sync::Condvar;
        use std::sync::atomic::{AtomicBool, Ordering};
        use std::time::Duration;

        fn number(c: &Clip, w: u32, h: u32) -> u32 {
            let pitch = w * 4 + 16;
            let mut b = vec![0_u8; (pitch * h) as usize];
            c.draw(b.as_mut_ptr() as i64, pitch, w, h).unwrap();
            let at = |x: u32, y: u32| {
                let i = (y * pitch + x * 4) as usize;
                [b[i], b[i + 1], b[i + 2]]
            };
            let [blue, green, red] = at(w * 3 / 4, h / 4);
            assert!(red > 225 && green < 30 && blue < 30, "red is {blue} {green} {red}");
            let [blue, green, red] = at(w * 3 / 4, h * 3 / 4);
            assert!(blue > 225 && green < 30 && red < 30, "blue is {blue} {green} {red}");
            let [blue, green, red] = at(w / 4, h / 2);
            assert!(blue.abs_diff(red) < 6 && green.abs_diff(red) < 6);
            let light = f64::from(green) * 219.0 / 255.0 + 16.0;
            ((light - 40.0) / 6.0).round() as u32
        }

        /// All pictures in order, twice round.
        fn through(path: String, size: (u32, u32), count: u32, step: u64) {
            let c = Clip::open(path).unwrap();
            assert_eq!((c.size().width, c.size().height), size);
            for round in 0..2 {
                let mut first = None;
                for n in 0..count {
                    let at = c.next().unwrap().unwrap_or_else(|| panic!("only {n} in round {round}"));
                    let first = *first.get_or_insert(at);
                    assert!((at - first).abs_diff(u64::from(n) * step / 1000) <= 1, "{n} at {at}");
                    let (w, h) = if n % 2 == 0 { size } else { (size.0 / 3, size.1 / 3) };
                    assert_eq!(number(&c, w, h), n, "round {round}");
                }
                assert_eq!(c.next().unwrap(), None);
            }
        }

        #[test]
        fn the_pictures_come_in_order_and_begin_again() {
            // (as the app keeps them)
            for (name, size, count, step) in [
                ("square_parts.mp4", (360, 360), 30, 33_333),
                ("tall_with_sound.mp4", (270, 480), 24, 41_667),
            ] {
                let to = std::env::temp_dir().join(format!("siren-seen-{}-{name}", std::process::id()));
                let to = to.to_str().unwrap().to_owned();
                clip_bare(clip(name), to.clone()).unwrap();
                through(to.clone(), size, count, step);
                std::fs::remove_file(to).unwrap();
            }
            // (and the one with sound as it came: its sound stays shut)
            through(clip("tall_with_sound.mp4"), (270, 480), 24, 41_667);
        }

        #[test]
        fn a_place_in_the_middle() {
            let c = Clip::open(clip("tall_with_sound.mp4")).unwrap();
            // (whole pictures: the first and the sixteenth)
            c.seek(700).unwrap();
            assert!(c.next().unwrap().unwrap() <= 700);
            assert_eq!(number(&c, 90, 160), 15);
            c.seek(0).unwrap();
            c.next().unwrap();
            assert_eq!(number(&c, 90, 160), 0);
        }

        /// A video the app has in memory; [`Memory::hold`]: from this byte on they come only when it is let go, or never.
        struct Memory {
            bytes: Vec<u8>,
            asked: Mutex<Vec<(u64, u32)>>,
            from: Mutex<u64>,
            free: Condvar,
            stopped: AtomicBool,
        }

        /// The video in pieces as heavy as a real one: [`PIECE`] more bytes, which are nothing, behind the pictures of each.
        fn heavy() -> Vec<u8> {
            let was = std::fs::read(clip("wide_pieces.mp4")).unwrap();
            let word = |b: &[u8], at: usize| u32::from_be_bytes(b[at..at + 4].try_into().unwrap()) as usize;
            let (mut now, mut at) = (Vec::new(), 0);
            while at < was.len() {
                let size = word(&was, at);
                let mut part = was[at..at + size].to_vec();
                let mut more = |i: usize| {
                    let n = (word(&part, i) + PIECE) as u32;
                    part[i..i + 4].copy_from_slice(&n.to_be_bytes());
                };
                match &was[at + 4..at + 8] {
                    b"sidx" => {
                        let first = if was[at + 8] == 0 { 32 } else { 40 };
                        (first..size).step_by(12).for_each(more);
                    }
                    b"mdat" => {
                        more(0);
                        part.resize(size + PIECE, 0);
                    }
                    _ => {}
                }
                now.extend(part);
                at += size;
            }
            now
        }

        const PIECE: usize = 1 << 20;

        impl Memory {
            fn new() -> Arc<Self> {
                Arc::new(Self {
                    bytes: heavy(),
                    asked: Mutex::default(),
                    from: Mutex::new(u64::MAX),
                    free: Condvar::new(),
                    stopped: AtomicBool::new(false),
                })
            }

            fn hold(&self, from: u64) {
                *self.from.lock().unwrap() = from;
                self.free.notify_all();
            }

            fn stop(&self) {
                self.stopped.store(true, Ordering::SeqCst);
                self.hold(u64::MAX);
            }

            /// What was asked for since the last time.
            fn asked(&self) -> Vec<(u64, u32)> {
                std::mem::take(&mut *self.asked.lock().unwrap())
            }
        }

        impl SongBytes for Memory {
            fn size(&self) -> u64 {
                self.bytes.len() as u64
            }

            fn read(&self, at: u64, len: u32) -> Result<Vec<u8>, SongReadError> {
                self.asked.lock().unwrap().push((at, len));
                let mut from = self.from.lock().unwrap();
                while at + u64::from(len) > *from {
                    from = self.free.wait(from).unwrap();
                }
                if self.stopped.load(Ordering::SeqCst) {
                    return Err(SongReadError::Failed { why: "stopped".into() });
                }
                let from = (at as usize).min(self.bytes.len());
                Ok(self.bytes[from..(from + len as usize).min(self.bytes.len())].to_vec())
            }
        }

        fn step(at: u64) -> u32 {
            (at * 24 + 500).div_euclid(1000) as u32
        }

        /// What `f` gives; it does not stand still for good.
        fn within<T: Send + 'static>(what: &str, f: impl FnOnce() -> T + Send + 'static) -> T {
            let (to, done) = std::sync::mpsc::channel();
            std::thread::spawn(move || to.send(f()));
            done.recv_timeout(Duration::from_secs(30))
                .unwrap_or_else(|e| panic!("{what}: {e}"))
        }

        /// Goes on until there is no next one: how many there were, and why it ended.
        fn run_out(c: &Clip) -> (u32, Result<Option<u64>, DesktopError>) {
            let mut n = 0;
            loop {
                match c.next() {
                    Ok(Some(_)) => n += 1,
                    r => return (n, r),
                }
            }
        }

        #[test]
        fn a_video_out_of_memory() {
            let m = Memory::new();
            // (what begins it is all that it takes to open it)
            m.hold(PIECE as u64);
            let of = m.clone();
            let c = within("opening", move || Clip::open_bytes(of)).unwrap();
            assert_eq!((c.size().width, c.size().height), (320, 180));
            let first = c.next().unwrap().unwrap();
            assert_eq!(number(&c, 320, 180), 0);
            m.hold(u64::MAX);
            for n in 1..1440 {
                let at = c.next().unwrap().unwrap_or_else(|| panic!("only {n}"));
                assert_eq!((step(at - first), number(&c, 160, 90)), (n, n % 32), "at {at}");
            }
            assert_eq!(c.next().unwrap(), None);
        }

        #[test]
        fn another_place_without_all_that_lies_before_it() {
            let m = Memory::new();
            let c = Clip::open_bytes(m.clone()).unwrap();
            c.next().unwrap();
            m.asked();
            for (to, whole) in [(41_700, 40_000), (3_000, 0), (59_000, 55_000), (27_000, 25_000), (0, 0)] {
                c.seek(to).unwrap();
                let mut at = c.next().unwrap().unwrap();
                let asked = m.asked();
                assert_eq!((at, number(&c, 160, 90)), (whole, step(whole) % 32));
                while at < to {
                    at = c.next().unwrap().unwrap();
                }
                assert_eq!(number(&c, 160, 90), step(at) % 32);
                assert!(asked.len() <= 3, "to {to}: {asked:?}");
            }
        }

        #[test]
        fn bytes_that_come_late_hold_nobody_else_up() {
            let m = Memory::new();
            m.hold(3 << 20);
            let of = m.clone();
            let c = within("opening", move || Clip::open_bytes(of)).unwrap();
            let waits = std::thread::spawn(move || run_out(&c));
            std::thread::sleep(Duration::from_millis(500));
            within("another", || {
                through(clip("tall_with_sound.mp4"), (270, 480), 24, 41_667)
            });
            assert!(!waits.is_finished());
            m.hold(u64::MAX);
            assert_eq!(within("the end", || waits.join().unwrap()), (1440, Ok(None)));
        }

        #[test]
        fn bytes_that_stop() {
            let m = Memory::new();
            m.hold(3 << 20);
            let c = Clip::open_bytes(m.clone()).unwrap();
            let d = c.clone();
            let waits = std::thread::spawn(move || run_out(&d));
            std::thread::sleep(Duration::from_millis(500));
            assert!(!waits.is_finished());
            m.stop();
            let (n, why) = within("the end", || waits.join().unwrap());
            assert!(n >= 120, "{n}");
            assert!(format!("{why:?}").contains("stopped"), "{why:?}");
            assert!(c.next().is_err());
            within("letting go", move || drop(c));
        }

        /// `SIREN_CLIP=a.mp4 cargo test --release -- --ignored --nocapture how_long`: what a picture costs on this PC.
        #[test]
        #[ignore = "only measures"]
        fn how_long_a_picture_takes() {
            let c = Clip::open(std::env::var("SIREN_CLIP").unwrap()).unwrap();
            let ClipSize { width, height } = c.size();
            for part in [1, 2, 4] {
                let (w, h) = (width / part, height / part);
                let mut b = vec![0_u8; (w * h * 4) as usize];
                let (mut read, mut drawn, mut most, mut n) = (0.0, 0.0, 0.0_f64, 0);
                let mut round = Vec::new();
                for _ in 0..2 {
                    loop {
                        let t = std::time::Instant::now();
                        let next = c.next().unwrap();
                        let took = t.elapsed().as_secs_f64() * 1000.0;
                        if next.is_none() {
                            break;
                        }
                        if n > 0 && next == Some(0) {
                            round.push(took);
                        }
                        let t = std::time::Instant::now();
                        c.draw(b.as_mut_ptr() as i64, w * 4, w, h).unwrap();
                        drawn += t.elapsed().as_secs_f64() * 1000.0;
                        read += took;
                        most = most.max(took);
                        n += 1;
                    }
                }
                let n = f64::from(n);
                println!(
                    "{width}x{height} at {w}x{h}: read {:.2} ms (at most {most:.1}, going back {round:.1?}), drawn {:.2} ms",
                    read / n,
                    drawn / n
                );
            }
        }

        #[test]
        fn what_is_no_video_is_refused() {
            assert!(Clip::open(clip("README.md")).is_err());
            assert!(Clip::open(clip("none.mp4")).is_err());
        }
    }
}

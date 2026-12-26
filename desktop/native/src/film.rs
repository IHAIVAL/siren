//! A video that is no file (a YouTube song's own picture, docs/VIDEO_PLAN.md): its bytes are asked of the app and held in
//! memory only, and Media Foundation reads them through this as it reads a file's.

use crate::mp4::{BLOCK, places};
use crate::music::SongBytes;
use std::borrow::Cow;
use std::ptr;
use std::sync::mpsc::{Receiver, Sender, channel};
use std::sync::{Arc, Mutex, MutexGuard, PoisonError};
use std::thread;
use windows::Win32::Foundation::{E_FAIL, E_INVALIDARG, E_NOTIMPL, S_OK};
use windows::Win32::Media::MediaFoundation::{
    IMFAsyncCallback, IMFAsyncResult, IMFByteStream, IMFByteStream_Impl, MFBYTESTREAM_IS_READABLE,
    MFBYTESTREAM_IS_SEEKABLE, MFBYTESTREAM_SEEK_ORIGIN, msoCurrent,
};
use windows_core::{BOOL, HRESULT, IUnknown, Interface, Ref, Result, implement};

/// What Media Foundation answers a read with, looked for where the rest of it is (clip.rs).
#[derive(Clone, Copy)]
pub struct Answers {
    pub result: unsafe extern "system" fn(
        *mut std::ffi::c_void,
        *mut std::ffi::c_void,
        *mut std::ffi::c_void,
        *mut *mut std::ffi::c_void,
    ) -> HRESULT,
    pub told: unsafe extern "system" fn(*mut std::ffi::c_void) -> HRESULT,
}

/// The bytes, and why they ended before the video did.
pub struct Film {
    bytes: Arc<dyn SongBytes>,
    /// How many there are of them, and what stands behind them for Windows alone ([`places`]).
    own: u64,
    behind: Vec<u8>,
    broke: Mutex<Option<String>>,
}

impl Film {
    pub fn new(bytes: Arc<dyn SongBytes>) -> Arc<Self> {
        let own = bytes.size();
        // (bytes that do not come are asked for again by the one who reads them, and told then)
        let behind = bytes.read(0, BLOCK as u32).ok().and_then(|head| places(&head, own));
        Arc::new(Self {
            bytes,
            own,
            behind: behind.unwrap_or_default(),
            broke: Mutex::default(),
        })
    }

    fn size(&self) -> u64 {
        self.own + self.behind.len() as u64
    }

    pub fn broke(&self) -> Option<String> {
        hold(&self.broke).clone()
    }

    /// From `at` on into `to`, all of it but for what lies past the end; how many bytes that were. Waits for them.
    ///
    /// # Safety
    /// `to` has room for `len` bytes, and nobody else uses them meanwhile.
    unsafe fn read(&self, at: u64, to: *mut u8, len: usize) -> Result<u32> {
        let mut n = 0;
        while n < len {
            let at = at + n as u64;
            let got = if let Some(over) = at.checked_sub(self.own) {
                let from = usize::try_from(over).map_or(self.behind.len(), |o| o.min(self.behind.len()));
                Cow::Borrowed(&self.behind[from..])
            } else {
                let left = (len - n).min((self.own - at) as usize);
                let got = self.bytes.read(at, u32::try_from(left).unwrap_or(u32::MAX));
                Cow::Owned(got.map_err(|e| {
                    *hold(&self.broke) = Some(e.to_string());
                    windows_core::Error::from_hresult(E_FAIL)
                })?)
            };
            let more = got.len().min(len - n);
            if more == 0 {
                break;
            }
            // SAFETY: `more` bytes, no more than there are and than there is room for behind the first `n` (the caller's word).
            unsafe { ptr::copy_nonoverlapping(got.as_ptr(), to.add(n), more) };
            n += more;
        }
        Ok(n as u32)
    }

    pub fn stream(self: &Arc<Self>, answers: Answers) -> IMFByteStream {
        Stream {
            film: self.clone(),
            answers,
            at: Mutex::default(),
            reads: Mutex::default(),
            done: Arc::default(),
        }
        .into()
    }
}

fn hold<T>(m: &Mutex<T>) -> MutexGuard<'_, T> {
    m.lock().unwrap_or_else(PoisonError::into_inner)
}

/// How many bytes each answered read brought, until it is asked: by where its answer lies, which stays there so long.
type Done = Arc<Mutex<Vec<(usize, u32)>>>;

/// One read that is waited for.
struct Read {
    answer: IMFAsyncResult,
    to: *mut u8,
    len: usize,
    at: u64,
}

// SAFETY: the answer may be used on any thread (Media Foundation's own), and the memory is this read's alone until it is
// answered.
unsafe impl Send for Read {}

#[implement(IMFByteStream)]
struct Stream {
    film: Arc<Film>,
    answers: Answers,
    at: Mutex<u64>,
    /// The thread that waits for the bytes, from the first read that is not waited for on: Media Foundation's own threads,
    /// which every video shares, are never held up.
    reads: Mutex<Option<Sender<Read>>>,
    done: Done,
}

impl Stream {
    fn worker(&self) -> Sender<Read> {
        hold(&self.reads)
            .get_or_insert_with(|| {
                let (to, reads) = channel();
                let (film, done, told) = (self.film.clone(), self.done.clone(), self.answers.told);
                thread::spawn(move || work(&reads, &film, &done, told));
                to
            })
            .clone()
    }

    /// Where the next `len` bytes begin; those after them are next then.
    fn on(&self, len: u32) -> u64 {
        let mut at = hold(&self.at);
        let from = *at;
        *at = (from + u64::from(len)).min(self.film.size().max(from));
        from
    }
}

fn work(
    reads: &Receiver<Read>,
    film: &Film,
    done: &Done,
    told: unsafe extern "system" fn(*mut std::ffi::c_void) -> HRESULT,
) {
    for r in reads {
        // SAFETY: who asked keeps this much memory for it until it is answered.
        let (status, n) = match unsafe { film.read(r.at, r.to, r.len) } {
            Ok(n) => (S_OK, n),
            Err(e) => (e.code(), 0),
        };
        hold(done).push((r.answer.as_raw() as usize, n));
        // SAFETY: the answer to this read, told once.
        unsafe {
            let _ = r.answer.SetStatus(status);
            let _ = told(r.answer.as_raw());
        }
    }
}

#[allow(non_snake_case)]
impl IMFByteStream_Impl for Stream_Impl {
    fn GetCapabilities(&self) -> Result<u32> {
        Ok(MFBYTESTREAM_IS_READABLE | MFBYTESTREAM_IS_SEEKABLE)
    }

    fn GetLength(&self) -> Result<u64> {
        Ok(self.film.size())
    }

    fn SetLength(&self, _: u64) -> Result<()> {
        Err(E_NOTIMPL.into())
    }

    fn GetCurrentPosition(&self) -> Result<u64> {
        Ok(*hold(&self.at))
    }

    fn SetCurrentPosition(&self, to: u64) -> Result<()> {
        *hold(&self.at) = to;
        Ok(())
    }

    fn IsEndOfStream(&self) -> Result<BOOL> {
        Ok((*hold(&self.at) >= self.film.size()).into())
    }

    fn Read(&self, to: *mut u8, len: u32, came: *mut u32) -> Result<()> {
        // SAFETY: the caller's memory during the call, as much as it says; `came` is one number of its own, or none.
        unsafe {
            let n = self.film.read(self.on(len), to, len as usize)?;
            if !came.is_null() {
                *came = n;
            }
        }
        Ok(())
    }

    fn BeginRead(&self, to: *mut u8, len: u32, whom: Ref<IMFAsyncCallback>, state: Ref<IUnknown>) -> Result<()> {
        let raw = |i: Option<*mut std::ffi::c_void>| i.unwrap_or(ptr::null_mut());
        let mut answer = ptr::null_mut();
        // SAFETY: makes one answer that holds the two itself; it is handed over.
        let answer = unsafe {
            (self.answers.result)(
                ptr::null_mut(),
                raw(whom.as_ref().map(Interface::as_raw)),
                raw(state.as_ref().map(Interface::as_raw)),
                &mut answer,
            )
            .ok()?;
            IMFAsyncResult::from_raw(answer)
        };
        let read = Read {
            answer,
            to,
            len: len as usize,
            at: self.on(len),
        };
        self.worker().send(read).map_err(|_| E_FAIL.into())
    }

    fn EndRead(&self, answer: Ref<IMFAsyncResult>) -> Result<u32> {
        let answer = answer.ok()?;
        let mut done = hold(&self.done);
        let i = done.iter().position(|(a, _)| *a == answer.as_raw() as usize);
        let (_, n) = done.swap_remove(i.ok_or(E_INVALIDARG)?);
        // SAFETY: only asks.
        unsafe { answer.GetStatus() }.map(|()| n)
    }

    fn Write(&self, _: *const u8, _: u32) -> Result<u32> {
        Err(E_NOTIMPL.into())
    }

    fn BeginWrite(&self, _: *const u8, _: u32, _: Ref<IMFAsyncCallback>, _: Ref<IUnknown>) -> Result<()> {
        Err(E_NOTIMPL.into())
    }

    fn EndWrite(&self, _: Ref<IMFAsyncResult>) -> Result<u32> {
        Err(E_NOTIMPL.into())
    }

    fn Seek(&self, from: MFBYTESTREAM_SEEK_ORIGIN, by: i64, _: u32) -> Result<u64> {
        let mut at = hold(&self.at);
        let base = if from == msoCurrent { *at } else { 0 };
        *at = base.checked_add_signed(by).ok_or(E_INVALIDARG)?;
        Ok(*at)
    }

    fn Flush(&self) -> Result<()> {
        Ok(())
    }

    fn Close(&self) -> Result<()> {
        Ok(())
    }
}

//! Windows' own media controls (the picture and buttons beside the volume, on the lock screen) and the keyboard's media keys:
//! what plays is told to Windows, and Windows says which button was pressed. One of these for the app's window.

use crate::DesktopError;
use std::sync::Arc;

#[derive(Clone, Copy, Debug, PartialEq, uniffi::Enum)]
pub enum MediaButton {
    Play,
    Pause,
    Next,
    Previous,
}

/// Called on a thread of Windows'.
#[uniffi::export(with_foreign)]
pub trait MediaListener: Send + Sync {
    fn pressed(&self, button: MediaButton);
    /// The bar in Windows' controls was moved to here.
    fn moved(&self, ms: u64);
}

#[derive(uniffi::Object)]
pub struct MediaControls(os::Controls);

/// Not on the window's thread: the picture is waited for.
#[uniffi::export]
impl MediaControls {
    /// `window`: the app's window, as Windows numbers it.
    #[uniffi::constructor]
    pub fn open(window: i64, listener: Arc<dyn MediaListener>) -> Result<Arc<Self>, DesktopError> {
        os::Controls::open(window, listener).map(|c| Arc::new(Self(c)))
    }

    /// The song. `cover`: a picture file's bytes (PNG or JPEG), when it is there already.
    pub fn show(
        &self,
        title: String,
        artist: String,
        album: String,
        cover: Option<Vec<u8>>,
    ) -> Result<(), DesktopError> {
        self.0.show(&title, &artist, &album, cover.as_deref())
    }

    pub fn state(&self, playing: bool, position_ms: u64, duration_ms: u64) -> Result<(), DesktopError> {
        self.0.state(playing, position_ms, duration_ms)
    }

    /// For the app's own check: what Windows shows for the song `title`, asked for as another program would, and "next"
    /// pressed there. An error: Windows shows no such song.
    pub fn press_next(&self, title: String) -> Result<String, DesktopError> {
        os::press_next(&title)
    }
}

#[cfg(windows)]
mod os {
    use super::{MediaButton, MediaListener};
    use crate::DesktopError;
    use std::sync::Arc;
    use windows::Foundation::{TimeSpan, TypedEventHandler};
    use windows::Media::Control::GlobalSystemMediaTransportControlsSessionManager;
    use windows::Media::{
        MediaPlaybackStatus, MediaPlaybackType, PlaybackPositionChangeRequestedEventArgs, SystemMediaTransportControls,
        SystemMediaTransportControlsButton, SystemMediaTransportControlsButtonPressedEventArgs,
        SystemMediaTransportControlsTimelineProperties,
    };
    use windows::Storage::Streams::{DataWriter, InMemoryRandomAccessStream, RandomAccessStreamReference};
    use windows::Win32::Foundation::HWND;
    use windows::Win32::System::WinRT::ISystemMediaTransportControlsInterop;
    use windows_core::{HSTRING, factory};

    /// Windows counts time in these.
    const PER_MS: i64 = 10_000;

    fn refused(e: windows_core::Error) -> DesktopError {
        DesktopError::Refused { reason: e.to_string() }
    }

    fn span(ms: u64) -> TimeSpan {
        TimeSpan {
            Duration: i64::try_from(ms).unwrap_or(i64::MAX).saturating_mul(PER_MS),
        }
    }

    pub struct Controls(SystemMediaTransportControls);

    impl Controls {
        pub fn open(window: i64, listener: Arc<dyn MediaListener>) -> Result<Self, DesktopError> {
            Self::made(window, listener).map(Self).map_err(refused)
        }

        fn made(window: i64, listener: Arc<dyn MediaListener>) -> windows_core::Result<SystemMediaTransportControls> {
            let of = factory::<SystemMediaTransportControls, ISystemMediaTransportControlsInterop>()?;
            // SAFETY: the number is only looked up by Windows; one that is no window of this process is an error.
            let c: SystemMediaTransportControls = unsafe { of.GetForWindow(HWND(window as *mut _))? };
            c.SetIsPlayEnabled(true)?;
            c.SetIsPauseEnabled(true)?;
            c.SetIsNextEnabled(true)?;
            c.SetIsPreviousEnabled(true)?;
            let heard = listener.clone();
            c.ButtonPressed(&TypedEventHandler::new(
                move |_, e: windows_core::Ref<'_, SystemMediaTransportControlsButtonPressedEventArgs>| {
                    let button = match e.ok()?.Button()? {
                        SystemMediaTransportControlsButton::Play => MediaButton::Play,
                        SystemMediaTransportControlsButton::Pause => MediaButton::Pause,
                        SystemMediaTransportControlsButton::Next => MediaButton::Next,
                        SystemMediaTransportControlsButton::Previous => MediaButton::Previous,
                        _ => return Ok(()),
                    };
                    heard.pressed(button);
                    Ok(())
                },
            ))?;
            c.PlaybackPositionChangeRequested(&TypedEventHandler::new(
                move |_, e: windows_core::Ref<'_, PlaybackPositionChangeRequestedEventArgs>| {
                    let to = e.ok()?.RequestedPlaybackPosition()?.Duration / PER_MS;
                    listener.moved(u64::try_from(to).unwrap_or(0));
                    Ok(())
                },
            ))?;
            Ok(c)
        }

        pub fn show(&self, title: &str, artist: &str, album: &str, cover: Option<&[u8]>) -> Result<(), DesktopError> {
            self.told(title, artist, album, cover).map_err(refused)
        }

        fn told(&self, title: &str, artist: &str, album: &str, cover: Option<&[u8]>) -> windows_core::Result<()> {
            let d = self.0.DisplayUpdater()?;
            d.ClearAll()?;
            d.SetType(MediaPlaybackType::Music)?;
            let m = d.MusicProperties()?;
            m.SetTitle(&HSTRING::from(title))?;
            m.SetArtist(&HSTRING::from(artist))?;
            m.SetAlbumTitle(&HSTRING::from(album))?;
            if let Some(bytes) = cover {
                let s = InMemoryRandomAccessStream::new()?;
                let w = DataWriter::CreateDataWriter(&s)?;
                w.WriteBytes(bytes)?;
                w.StoreAsync()?.join()?;
                // (or the stream would be closed with the writer)
                w.DetachStream()?;
                s.Seek(0)?;
                d.SetThumbnail(&RandomAccessStreamReference::CreateFromStream(&s)?)?;
            }
            d.Update()
        }

        pub fn state(&self, playing: bool, position_ms: u64, duration_ms: u64) -> Result<(), DesktopError> {
            self.stood(playing, position_ms, duration_ms).map_err(refused)
        }

        fn stood(&self, playing: bool, position_ms: u64, duration_ms: u64) -> windows_core::Result<()> {
            self.0.SetPlaybackStatus(if playing {
                MediaPlaybackStatus::Playing
            } else {
                MediaPlaybackStatus::Paused
            })?;
            let t = SystemMediaTransportControlsTimelineProperties::new()?;
            t.SetStartTime(span(0))?;
            t.SetMinSeekTime(span(0))?;
            t.SetPosition(span(position_ms.min(duration_ms)))?;
            t.SetMaxSeekTime(span(duration_ms))?;
            t.SetEndTime(span(duration_ms))?;
            self.0.UpdateTimelineProperties(&t)
        }
    }

    impl Drop for Controls {
        fn drop(&mut self) {
            // (the app is closing: nothing to tell anyone when Windows no longer listens)
            let _ = self.0.SetPlaybackStatus(MediaPlaybackStatus::Closed);
            let _ = self.0.SetIsEnabled(false);
        }
    }

    pub fn press_next(title: &str) -> Result<String, DesktopError> {
        let found = || -> windows_core::Result<Option<String>> {
            for s in GlobalSystemMediaTransportControlsSessionManager::RequestAsync()?
                .join()?
                .GetSessions()?
            {
                let p = s.TryGetMediaPropertiesAsync()?.join()?;
                if p.Title()? != title {
                    continue;
                }
                let took = s.TrySkipNextAsync()?.join()?;
                return Ok(Some(format!(
                    "{} · picture {} · next {took}",
                    p.Artist()?,
                    if p.Thumbnail().is_ok() { "yes" } else { "no" },
                )));
            }
            Ok(None)
        };
        found().map_err(refused)?.ok_or_else(|| DesktopError::Missing {
            reason: "Windows does not show the song".to_owned(),
        })
    }
}

#[cfg(not(windows))]
mod os {
    use super::MediaListener;
    use crate::DesktopError;
    use std::sync::Arc;

    fn missing() -> DesktopError {
        DesktopError::Missing {
            reason: "Windows only".to_owned(),
        }
    }

    pub struct Controls;

    impl Controls {
        pub fn open(_: i64, _: Arc<dyn MediaListener>) -> Result<Self, DesktopError> {
            Err(missing())
        }

        pub fn show(&self, _: &str, _: &str, _: &str, _: Option<&[u8]>) -> Result<(), DesktopError> {
            Err(missing())
        }

        pub fn state(&self, _: bool, _: u64, _: u64) -> Result<(), DesktopError> {
            Err(missing())
        }
    }

    pub fn press_next(_: &str) -> Result<String, DesktopError> {
        Err(missing())
    }
}

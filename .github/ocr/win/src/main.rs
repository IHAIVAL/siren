//! ocr-try <frames folder> <out.tsv> [how many]: every PNG of the folder read by every language Windows can read, at three sizes.
//! A line of the output: file, language, size, milliseconds, then the lines read, parted by " | ".
#[cfg(not(windows))]
fn main() {}

#[cfg(windows)]
fn main() -> windows::core::Result<()> {
    use std::io::Write;
    use windows::Globalization::Language;
    use windows::Graphics::Imaging::*;
    use windows::Media::Ocr::OcrEngine;
    use windows::Storage::{FileAccessMode, StorageFile};
    use windows::Win32::System::WinRT::{RO_INIT_MULTITHREADED, RoInitialize};
    use windows::core::HSTRING;

    // SAFETY: called once, first thing, on this thread.
    unsafe { RoInitialize(RO_INIT_MULTITHREADED)? };
    let langs: Vec<String> = OcrEngine::AvailableRecognizerLanguages()?
        .into_iter()
        .map(|l| l.LanguageTag().map(|t| t.to_string()))
        .collect::<Result<_, _>>()?;
    println!(
        "languages: {langs:?}, largest side {}",
        OcrEngine::MaxImageDimension()?
    );
    let args: Vec<String> = std::env::args().collect();
    if args.len() < 3 {
        return Ok(());
    }
    let mut out = std::fs::File::create(&args[2]).expect("the output file");
    let mut files: Vec<_> = std::fs::read_dir(&args[1])
        .expect("the frames")
        .filter_map(|e| Some(e.ok()?.path()))
        .filter(|p| p.extension().is_some_and(|x| x == "png"))
        .collect();
    files.sort();
    if let Some(n) = args.get(3) {
        files.truncate(n.parse().expect("how many frames"));
    }
    let mut engines = Vec::new();
    for l in &langs {
        engines.push((
            l,
            OcrEngine::TryCreateFromLanguage(&Language::CreateLanguage(&HSTRING::from(l))?)?,
        ));
    }
    for f in &files {
        // (WinRT takes whole paths with backslashes only)
        let whole = std::path::absolute(f).expect("a path");
        let file = StorageFile::GetFileFromPathAsync(&HSTRING::from(whole.as_os_str()))?.join()?;
        let pic =
            BitmapDecoder::CreateAsync(&file.OpenAsync(FileAccessMode::Read)?.join()?)?.join()?;
        for times in 1..=3u32 {
            let how = BitmapTransform::new()?;
            how.SetScaledWidth(pic.PixelWidth()? * times)?;
            how.SetScaledHeight(pic.PixelHeight()? * times)?;
            how.SetInterpolationMode(BitmapInterpolationMode::Cubic)?;
            let map = pic
                .GetSoftwareBitmapTransformedAsync(
                    BitmapPixelFormat::Bgra8,
                    BitmapAlphaMode::Ignore,
                    &how,
                    ExifOrientationMode::IgnoreExifOrientation,
                    ColorManagementMode::DoNotColorManage,
                )?
                .join()?;
            // (the decoder gives no grey by itself; the phone reads grey too)
            let map = SoftwareBitmap::ConvertWithAlpha(
                &map,
                BitmapPixelFormat::Gray8,
                BitmapAlphaMode::Ignore,
            )?;
            for (l, e) in &engines {
                let t = std::time::Instant::now();
                let read = e.RecognizeAsync(&map)?.join()?;
                let ms = t.elapsed().as_millis();
                let lines: Vec<String> = read
                    .Lines()?
                    .into_iter()
                    .map(|x| x.Text().map(|s| s.to_string()))
                    .collect::<Result<_, _>>()?;
                writeln!(
                    out,
                    "{}\t{l}\t{times}\t{ms}\t{}",
                    f.file_stem().unwrap().to_string_lossy(),
                    lines.join(" | ")
                )
                .expect("written");
            }
        }
    }
    println!("read {} frames", files.len());
    Ok(())
}

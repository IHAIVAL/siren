# lyrics-ui 2.0.0 (vendored)

Source of `com.mocharealm.accompanist:lyrics-ui:2.0.0` (Android target), from the `-sources.jar` that version
publishes on Maven Central. Upstream: https://github.com/6xingyv/accompanist-lyrics-ui (Simon Scholz).
Licensed under the Apache License, Version 2.0 (`LICENSE` here). The Siren Next app builds it from here instead of
depending on the published library.

Changes made here (Siren, 12-06):

- The common and Android source sets are merged into one: `expect` declarations removed, `actual` dropped from their
  Android bodies; the generated Compose resource accessors (unused) left out.
- Its one other dependency, `com.mocharealm.gaze:capsule-android:2.1.1-patch2` (same version), is now declared in
  `next/build.gradle.kts`.
- `androidx.compose.material3` replaced: `LocalTextStyle.current` → `TextStyle.Default` (what it gives without a
  Material theme), `Text` → `BasicText`. `androidx.tracing.Trace` → `android.os.Trace` (minSdk 31).
- `internal/rendering/PreparedLineText.kt`: a line's translation caption lights from the left as the line is sung
  (0.0.8 b49 feedback 1, "번역가사 단어추종이 미리보기에서만 작동"), the same look as the app's preview caption:
  the part not sung yet at 0.4, a 14dp soft edge between. Everything else is as published.
- `composable/lyrics/KaraokeLyricsView.kt`: optional `header` / `footer` slots (12-07, the lyrics' source line above the
  first lyric and under the last, old Siren 0.20.0), 16dp in as the lines, drawn outside the first and last items so they take no height in
  the list: its measures, focus and follow are as published.
- 2.0.0 b68 item 13 (lyrics page jank, Siren): `LyricsHooks` (new) lets the app's frame record take the library's trace
  points as named sections and switch one suspect off for a measurement (`probe`: the viewport's fade layer, the
  caption's lit-part layer). `KaraokeLyricsView` takes an optional `footEdge` / `footFade`: the lines end there, faded,
  inside the viewport's one layer (`internal/effects/LyricsEdgeFade.kt` `lyricsFoot`), where the app had drawn a second
  whole-view layer for it. Unset, all is as published.
- 2.7.0 (user 12-12 "업데이트하고 전환시 가사 리프레시?"): `internal/scene/RememberLyricsScene.kt` keeps the scene on screen
  while the same lyrics are prepared again (another line size or width: the 폴드 split ↔ full window), where it had
  returned null and the page drew nothing until the new geometry was ready, then its lines came back one a frame.
  `KaraokeLyricsView` passes `warmUp` (`warmShownLines`): the replacement's rasters for the lines it will show are made
  first, so the scenes change in one frame. Other lyrics (another song) start empty, as published.
- 3.15.0 (docs/CIDER_MOTION_PLAN.md §7 step 1, frame record of 3.13.0: each opening of the lyrics page made the pictures
  of 42–45 of a 44-line song):
  - `KaraokeLyricsView(standing)`: the page is kept but not shown. The list stands at the sung line and moves with it at
    once, no scroll, no springs, no follow (`LyricsLazyListState.standing`, `standAt`, `LyricsAutoScroll.kt`), and is
    measured by hand as the line changes, Compose not measuring what is not placed. A new list takes its first place the
    same way: as published it started at the first line and scrolled down to the sung one, making every line on the way.
    3.15.1 (the page is made hidden, before its first opening): the first measuring by hand waits a frame, so that it does
    not run while the composition the page comes with is still being put in place.
  - `LyricsLazyColumn.kt`, `LyricsScrollChainState.reach()`: while the springs move, as much is laid out beyond the view
    as they reach, where it was a whole view on either side: each line the song went on by had 17 more lines made.
  - `LyricsRenderResources.kt`: the picture cache has a limit in bytes (`RasterCachePolicy.MAX_BYTES`, 24 MB), none in
    lines (was 24 lines / 16 MB); `close()` frees a scene's pictures as it goes (`RememberLyricsScene.kt`), and
    `LyricsHooks.letGo()` all that is not on screen. `LyricsHooks.heldBytes` counts them.
- 3.15.0 (a frame record's switches, `look/Without`): `LyricsHooks.blurs`; false draws the lines without the sung words' glow
  (`PreparedLineText.kt`) and lets captions come and go unblurred (`LyricsReveal.kt`). True, all is as before.
- 3.15.0 (work that can wait rests while the player moves, the app's `look/Moving`): `LyricsHooks.rest`, called before the
  picture of a line further down than the next one below the view is made (`LyricsTexturePrefetch.kt`, with
  `LyricsLazyListState.beyond`); the lines shown and the next one never wait, nor does any while a finger scrolls the
  lyrics. Of the pages made, the nearest go up to the GPU first. Not set, nothing waits.
- 3.14.0 (user 12-23, "듀엣 좌우 가사와 배경 보컬"): background vocals (`AccompanimentKaraokeLine`) are always there under their
  line, dim until they are sung, where they had opened with their line and closed after it and moved the lines under it
  (`internal/playback/LyricsPlaybackState.kt`, `LyricsPlaybackTimeline.kt`, `preparation/PreparedLine.kt`). Those that begin
  before their line are under it too, their caption is as much smaller as they are, a caption's row on the right ends at
  its last letter (`internal/preparation/LyricsPreparation.kt`); 8dp between them and their line, none under them, at 0.7
  (`BackingAlpha`; `internal/layout/LyricsItemHeight.kt`, `internal/rendering/PreparedLineText.kt`,
  `composable/lyrics/KaraokeLyricsView.kt` for the list's height). The list goes to the next line when that starts, also
  while the background vocals of the last one sound; these stay lit.
- 3.16.0 (user 12-24, "그리고 줄바꿈 좀 손봐주면 안돼?"; docs/LYRICS_ROWS_PLAN.md §5): where a line and its captions are broken is
  the app's one rule, `ui/LineWrap` (the shared screens' source, compiled in the same module on the phone and the PC): after
  a mark, else a space, else a Japanese particle, else where the script changes, and inside a word only where it is wider
  than the row. `balancedLineBreaks` (`internal/text/LineBreakBoundaries.kt`) had evened the rows over all of ICU's places,
  which are between any two Hangul syllables or kana; its places now carry a rank where they had a penalty
  (`internal/text/BalancedTextWrapping.kt`, `profile/CjkProfile.kt`, `internal/preparation/LyricsPreparation.kt`).
- 12-25 (user, recordings of the 폴드 split ↔ full window, "전환시 가사 깜빡임, 크기 전환 어색함"): a line on its own (`KaraokeLineText`,
  the app's preview) hands `rememberLyricsScene` a `warmUp` too (`warmShownLines` for its one line): laid out anew for another
  width or size, it stays as it is until the new one's picture is made. 2.7.0 had given this to the page only; the line was
  blank for a frame or two after every way. `LyricsHooks.blanked` counts the times lines on screen give way to the same
  lyrics with none of their pictures made (0 is right; `LyricsRenderResources.pictured`). `KaraokeLineText(onPictured)`: told once the
  line's picture is made, for the app's preview, which has a line of its own for either end of that way
  (`ui/PreviewEnds.kt`) and shows the second only when there is something of it to draw.
- 3.18.x (docs/STUTTER_ROUND3_PLAN.md U1): `LyricsAnchor.Moving`: the sung line's place as a value read while the list is laid
  out. The app's plateau and with it that place move on every frame of the page's coming and going, and each of them had
  composed the whole page anew; the list's padding (`MovingPadding` in `KaraokeLyricsView.kt`) reads it in measure alone.
  The published anchors are as they were.
- 12-27 (docs/STUTTER_ROUND5_PLAN.md §10-4): `KaraokeLyricsView(strength)`: how strongly the view is shown, read as it is drawn, on the
  viewport's one layer (`lyricsViewportEffects`), or on a layer of its own where the viewport has none.
- 12-27 (docs/STUTTER_ROUND5_PLAN.md W5): `LyricsHooks.off`: what the app's own diagnosis of the lyrics' way switches off beside `probe`, several
  at a time (a bit for each number); `LyricsHooks.out(what)` is asked wherever `probe` was, and `OFF_LINES` and `OFF_LINE_CLIP` are new, in `off` alone.
  Nothing is off but while that diagnosis runs.
- 12-27: `stateForAll` (`LyricsHooks.kt`): the switches' Compose state is made so that a composition under way can read it when another thread was
  the first to ask for it (it ended the app: "Reading a state that was created after the snapshot was taken").
- 01-02: `LyricsHooks.laidOut`: how many lines were laid out (`prepareLine`), for the app's frame record.

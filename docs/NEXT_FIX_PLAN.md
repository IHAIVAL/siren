# Siren Next: fix plan for the 0.20.0 comparison list

Source list: Claude Doc "0.20.0 대 Siren Next 차이점 목록" (43 items; pictures in `/mnt/project-files/next/diff/`).
Rules for every item: port the old code's actual values (`app/src/main/java/com/oneuibook/prism/`, referred to as `A/`),
one implementation per element, delete the path it replaces, add a regression test that drives the exact reported
behaviour, and verify on the real APK with the emulator rig (`.github/next-compare/drive.py`, sections in brackets)
before anything is called fixed. Next code is `next/src/main/kotlin/com/oneuibook/siren/next/` (`N/`).
Commit one change per commit, message prefix `N8:`.

## 1. Playback stops ~1 s after starting (proven, run 3 `play_proof.txt`)

- Cause: `N/SirenApp.kt` `gate()` (line ~200) calls `focus.gain()` when the state turns playing; ~1 s later the WebView's
  own `org.chromium.content.browser.AudioFocusDelegate` requests focus for the SDK audio (same uid);
  `N/playback/AudioFocus.kt` gets `onAudioFocusChange(-1)` and its `pause` callback calls `spotify.toggle()`.
- Old: `A/SpotifyWeb.java:665` requests focus only `if (Player.playing && !wasPlaying)`, which is never true for a play
  the user started (state is set optimistically first); `A/PlaybackGuard.kt:45-92` (LOSS / LOSS_TRANSIENT pause only when
  `playing && owns`; GAIN resumes only after a transient loss).
- Fix: while the in-app (WebView) player is the output, the app holds no focus request of its own: the WebView's
  delegate is the holder. Keep the app's focus path for nothing else in Next today (no local playback yet). A real loss
  to another app reaches Chromium, which pauses the media element; the SDK state then reports paused and the store
  follows (check that `Bridge.onState` paused=true updates the store without a toggle).
- Check [playback_proof]: position rises for 30 s after seed; pause/resume three times keeps playing; no
  `toggle wasPlaying=true` line without a tap; starting another audio app pauses Next. Unit test on the gate: playing
  in-app never calls `gain()`.

## 2–7. Mirror and backgrounds

- 2–5: `N/look/MirrorCanvas.kt` (3×3 sheet, own constants `REACH 1.25`, `BLUR_MAX 0.26`, `LENGTH 0.45`, `rise`) is an
  untested rewrite: blur and darkness come in at once and go navy; blur bleeds into the cover. Keep the 3×3 single sheet
  per track (user rule), but take the curve from the old bottom mirror, the same on all four sides and corners:
  `A/NowPlaying.java:1885-1990` `mirrorStrips` (blur radius per row = `immBgBlur(40dp default, :5174) * blurShare / pxDp`
  × `blurCurve(t)`; `IMM_BOTTOM_BLUR_SHARE = 2.6` (:1873); darkening `1 - IMM_DARK_END(0.7, :1875) * curve(t)`;
  `MIRROR_STRETCH`; sharp start strip at screen resolution following the same curve; `Blur.progressive` `A/Blur.java:173`,
  `Blur.dither`). `N/look/Mirror.kt` and `N/look/Stage.kt` already hold a line-for-line port of this (commit 5ce89c8e):
  build the four sides from it (rotate/flip the same strip routine), corners = both flips with the max of the two edge
  distances as `t`. The cover cell itself is drawn from the full-resolution cover, never from the blurred sheet (item 4).
  No separate top/side constants (`IMM_TOP_*` are replaced by the bottom values, user 12-05).
- 5: landscape plateau-side background: old backdrop = `pourCover` (`A/NowPlaying.java:2110`) wash; Next's is darker.
  Use the ported `Stage` wash, same alpha.
- 6: ONE lyrics background. Old: `pourCover` wash behind the lyrics pane in every layout. Next has two: bright smeared
  stripes on split lyrics and a flat dark gradient in the full-screen two-column form (`N/ui/PlayerScreen.kt`
  `backdrop()` :262). Delete both; draw the old wash once.
- 7: ⋮ over the cover is always white in Next; old picks dark ink over a light cover top-right. Find the old rule in
  `A/NowPlaying.java` near the `more` button setup (`ciRect(sb, "more", …)` names the view) and port it.
- Check [c1, h1, h2, d4 full pairs on all 10 screens]: no dark band under the cover on the colour-bar cover; mean
  luminance of the first 24dp under the cover within 10% of 0.20.0; cover edge pixels identical to the cover bitmap;
  Robolectric shot test comparing the four sides' profiles (same curve each side).

## 8–16. Plateau, strip, bottom bar metrics

- 8: everything bottom-anchored sits 8dp low. Old: `A/Dock.java:542` `bottomY = H - max(navInset + raise(18dp), ime + 10dp)`;
  strip `A/NowPlaying.java:4991` `stripTop = H - max(navInset, min(gestureInset, STRIP_GESTURE_MAX_DP)) - (STRIP_GAP_DP + stripH)`.
  `Ui.navInset`/`gestureInset` are set in `A/MainActivity.java` from `navigationBars` / `mandatorySystemGestures`.
  Next (`N/ui/BottomBar.kt` `Dock.geometry`, `N/layout/Classic.kt`) must read the same two insets (the emulator shows
  old = 32dp gesture inset used where Next uses 24dp). Rects: phone dock old `26,2022–1054,2209` vs Next `…2043–2229`;
  plateau old `21,1410–1059,2004` vs `…1432–2025`.
- 9: split upright cover top: old 105px vs Next 133px (density 2.625): `A/NowPlaying.java` computeSlots split branch
  vs `N/layout/Classic.kt`.
- 10: seek bar width: old spans the plateau text edges (phone 42–1038px), Next is 8dp short each side
  (`N/ui/Plateau.kt` seek padding).
- 11: transport sizes: fold split upright old ⏮/⏭ 126px wide (48dp), ⏯ 190×190; Next 189px wide. Full screen and
  lyrics compact plateau: Next icons smaller than old (147 vs 190px ⏯). Port the old per-form sizes
  (`A/NowPlaying.java` layout of `prev/play/next`, see `ciRects`), `N/layout/PlateauRows.kt`.
- 12: plateau surface darker/more saturated than old; on 와이드 폴드 the cover shows through sharply. Port the old
  card paint (`infoCard` glow alpha ≈ 80%).
- 13/14: strip. Old `stripLabelFor` (`A/NowPlaying.java:9340`), `outDisp` (:9328): top line "재생 중" only; output name
  beside the output icon at the right ("이 휴대폰"), appended to the top line only when it does not fit; speaker icon for
  this phone (`:9360`). One-line strip: name left, output name right beside the icon. `N/ui/Strip.kt`.
- 15: bar surface is not frosted. Old `Glass.Surface` (`A/Dock.java:197-202` `blurDp 2.5`, `padDp 17`, tint `Ui.barTint()`).
  `N/ui/BottomBar.kt` must blur the page behind the bar (API 31+ `RenderEffect`, as old `Glass`).
- 16: quality label baseline = the two time labels' baseline.
- Check [a1, c1 rects on all screens]: every rect within 1px of the old app's in `steps.tsv`.

## 17–23. Menus and sheets: ONE glass popover/sheet

- Port `A/GlassMenu.java` (639 lines) as one Compose implementation `N/ui/GlassMenu.kt`: popover growing from the
  anchor (`show`, `sheet` :70-176; scale 0.9→1 from the anchor corner `:474/:496`, spring stiffness 520 damping 1, close
  900, card alpha `(v-0.15)/0.65`, radius 26dp, rows 46dp, 16sp, heading 13sp, width 248–340dp) and `bottomSheet` (:178,
  song header, drag down to dismiss, 220 ms). Delete `N/ui/OutputPicker.kt`'s own list sheet, the dark `LyricsMenu`
  bar (`PlayerScreen.kt:309`), and stop using the browse song menu from the player.
- 17 quality tap → `audioInfoSheet` (`A/NowPlaying.java:9533`): song quality, output kind/codec/bits, mixer, volume %,
  EQ (system EQ only, hidden when none), 출력 전환, 시스템 소리 설정, 소리 더보기.
- 18 device tap → `deviceMenuAt` (:10762): devices (checkable, never transfer unless tapped; official Spotify app
  device hidden) + "Spotify 앱 열기"; grows from the tapped button.
- 19 ＋ → `plusTap` (:9244): like at once (＋ becomes accent ✓), then bottom sheet "플레이리스트에 추가".
- 20 ⋮ → `moreMenu` (:10537): Spotify에서 열기, 곡 라디오, 공유, 다음 재생, 대기열을 재생목록으로 저장, 슬립 타이머,
  가사 직접 연결 (only without lines), 이퀄라이저 (if available). Same sheet from the lyrics header ⋮. ⋮ must not blink.
- 21 Back order: sheet/popover → queue/info → lyrics → player. `PlayerScreen.kt:110` BackHandler currently wins over
  `browse/BrowseHost.kt:59`.
- 22 Aa → `lyricsQuickMenu` (:13255): size −/+ (stays open), Korean translation toggle, sync ±0.25 s, share, start here
  (always for synced), link by hand, edit, source info.
- Check [c3–c6, d5, d8 + frame strips rec_c_quality/rec_c_device]: popover visible and growing from the anchor in the
  recording; Back closes it and nothing else; BehaviourTest entries per menu.

## 24–28. Lyrics

- 24: queue button on the lyrics page replaces the lyrics pane (old `setPanel(2)` `A/NowPlaying.java:9733`); Next draws
  the sheet over the lyrics (`PlayerMotion.openQueue`). Lyrics must not be composed under the queue.
- 25: full-screen two-column lyrics: chips row `≡ Aa Sing ⋮` in one line (Sing overlaps ⋮ now); first line starts
  below the chips.
- 26: split landscape chips: old Sing right edge 33dp inside the pane edge (2073px of 2160), Next 2128; header title y
  old 129px vs 106.
- 27: lyric font in split landscape is larger than old: port the old pane-width scale.
- 28: compact plateau: old 117dp tall with 190px ⏯; Next 150dp with 147px ⏯. Use the old size, rows evenly spaced,
  symmetric top/bottom padding (plan request).
- Check [d4, d7, h2, h3]: with the queue open no lyric text pixel in the pane; chip rects match old.

## 29–34. Queue and song info

- `loadQueue` (`A/NowPlaying.java:10319`): rows tap to play from that song (`Player.playFromActiveQueue`), drag handle
  reorders; capsules shuffle / repeat / ∞ autoplay (+ lyrics capsule on wide); header "계속 재생" + source, pill
  "현재 재생목록/앨범으로 이동"; order = app's own active queue first, then `/me/player/queue` (≤35, dedup), keep the
  shown list when Spotify errors or answers empty; quota fallback = context tracks. `N/ui/PlayerScreen.kt` `Queue`
  (:354), `N/spotify/UpNext.kt` (`asked ?: emptyList()` wipes on error).
- 33: strip tap raises the queue on the first tap (old `toggleSheet` :7115).
- 34: song info on split/wide (old swipe up ≥72dp, wide: side panel `wideInfo`); find why it does not appear on the
  split pane in Next (`PlayerMotion.info`).
- Check [e1–e6, d7]: tap on row 2 changes `track=`; `sheet=1` after the first strip tap; info visible on fold split.

## 35–43. Gestures, split, handle, fold

- 35 cover swipe left/right = next/prev (`startPaging`), 36 long-press = flip to album tracks (`toggleFlip` :6176),
  37 artist tap = artist page (`goArtist` :10715), 38 cover tap on wide toggles the side pane. Next has none
  (`PlayerScreen.kt` has only the handle's drag and `playerDrag`).
- 39/43 drag down closes when travel > 16% of height or vy > 1400dp/s (touch code around `A/NowPlaying.java:11704-11830`,
  `closeDragAllowed`); on a split window the pane follows `main.splitDrag` (`A/MainActivity.java:1347`).
- 40 closed split state: player pane gone, mini bar in the bar row's right half (`A/Dock.java` tablet row,
  `onMiniDragStart/onMiniDrag/onMiniDragEnd` :44-50, opens at vy < −400dp/s or > 35% of `OPEN_DRAG_DP 280`).
- 41 handle dragged past the minimum width closes the pane. 42 folding closes the player to pages + mini bar and it
  stays closed after unfolding (old screenshots h5/h6); full-screen handle must survive fold → unfold.
- Check [g1, h1–h8, f1–f4] on the Ally emulator (cloud emulator is too slow for the old app's drags).

## Kept on purpose (plan deltas, not bugs)

와이드 폴드 cover upright shrink + side mirrors; 와이드 폴드 cover landscape 4:6; 4-side + corner mirror; plateau
background on the raised mini block with quality between the times; collapsed bar pill 48dp.

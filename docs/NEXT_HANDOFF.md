# Siren Next — handoff (12-05 ~20:10 KST, after b30 feedback)

## Where things are
- Branch: `claude/project-thread-l26hjx` (push only there). Last tested build: 0.0.4 b30 (`cebf9670`). The commit holding
  this file also holds the b30 fixes in progress (it compiles; it has **not** gone through the unit or behaviour tests).
- Source: module `next/`, package `com.oneuibook.siren.next` (applicationId `io.github.ihaival.siren.next`), version in
  `next/VERSION`. Plan: `docs/APP_REWRITE.md`; log: `docs/PROGRESS.md` ("Siren Next 재제작"); behaviour record
  `docs/NEXT_BEHAVIOUR.md`.
- Old app (0.20.0, the reference): `app/` (Java/Kotlin views). Player = `app/.../prism/NowPlaying.java` (~14k lines),
  playback `Player.java`, in-app device `SpotifyWeb.java`, menus `GlassMenu.java`.

## Build, APK, checks
- Local (this cloud container): from `next/`: `ANDROID_HOME=/opt/android-sdk ../gradlew :next:testDebugUnitTest --offline -q`
  (~5 min; also runs `behaviourDebugUnitTest`, skip it with `-x behaviourDebugUnitTest`). Keep a Bash timeout ≤ 590 s.
- Behaviour checks (no emulator in the cloud, no KVM): `ui/BehaviourTest` drives the whole `AppShell` with real touch events
  under Robolectric on every device window (phone, 폴드 울트라 cover/inner up/side, 와이드 폴드 cover/inner, Tab S10+),
  fold/unfold and rotation. Output `next/build/outputs/behaviour/<device>.tsv` + `*_frames.png`; regenerate the doc with
  `python3 -I /tmp/beh/doc.py next/build/outputs/behaviour docs/NEXT_BEHAVIOUR.md` (script is in /tmp, not committed:
  it is a 20-line tsv→markdown table).
- APK: push the branch; `.github/workflows/next.yml` builds it and commits it to branch `u1-shots` under `next/`
  (index `next/index.tsv`). Link: `https://github.com/IHAIVAL/siren/raw/u1-shots/next/<file>`.
- 0.20.0 comparison: old test `ScreenChangeTest.nextReferenceShots` (in `app/`, uncommitted rig) → `app/build/outputs/ui-screens/ref_*`;
  Next test `ui/NextRefShotTest` → `next/build/outputs/ui-screens/next_*` (needs `/tmp/refcover.png`, a crop of the
  user's screenshot, never committed); sheets by `/tmp/rig/cmp.py`. Last sheets: `/mnt/project-files/next/compare/b28/`,
  behaviour frames `/mnt/project-files/next/behaviour/b30/`. Copies of the /tmp helpers (`cmp.py`, `doc.py`,
  `refcover.png`) are in `/mnt/project-files/next/rig/`. The rig compares rest states only (it has never compared taps,
  sheets, menus or transitions — that is why b30 regressions slipped through).

## In this commit (b30 fixes, untested)
1. Player drag moved to the pane itself (`PlayerScreen` `playerDrag`), so swipes on the plateau/strip reach it: swipe up
   = song info, swipe down closes — now also the split pane (old closeDragAllowed; old 16 % / 1400 px/s rule).
2. `spotify/UpNext.kt`: queue = GET /me/player/queue per song (700 ms settle, 12 s keep); on error/empty → rest of the
   playlist/album (`browse/ContextQueue`); also looks up the place's name for the strip. `PlayContext.uri` added.
3. `ui/Tap.kt` `Modifier.tap` = click without Compose's grey press box; used in PlayerScreen/SongInfo (lyrics preview box).
4. Mirror (`look/MirrorCanvas`): same blur/darkening on all four sides and corners (user: "블러가 아래만 더 큰것도 문제"),
   rising at once from the cover edge (`rise` = 1−(1−t)³, LENGTH 0.45, 9 blur levels); `Stage` no longer draws the sharp
   full-res edge bands. MirrorTest changed accordingly (old asserted bottom > top — user rule changed).
5. 5:5: `Classic.twoCol` right column = exactly the right half; `PlayerLayout.stage` clips cover+mirror to the left half on
   two columns; V4 (unfolded upright, expanded) with lyrics: the left half is the split pane's one-column player
   (`rest(kind, leftHalf, inSplit = true)`), lyrics/queue in the right half (user: "걍 커버랑 같은 화면을 렌더").
   ClassicTest compares against old `ref_layout.tsv` and will likely fail on the TWO_COL right column — update it as a
   user-ordered change.
6. Two columns: queue opened from the lyrics replaces them (lyrics + chips fade by the sheet).
Not started: sound sheet, device-picker enter animation (see list).

## Open feedback (all must be verified on device builds)
b30 (12-05 19:57–20:05 KST):
1. Split player can't be minimised by dragging down → fix in this commit (untested).
2. **Playback still doesn't work** (see below).
3. Song info doesn't open (user swipes up on the plateau/strip) → fix in this commit (untested). Old ⋮ menu never had it.
4. Playing from a playlist: queue empty → `UpNext` (untested).
5. Tapping the lyrics preview shows a dark grey box → `Modifier.tap` (untested).
6. Mirror looks like a sharp ink-blot copy; blur must be the same on all sides → MirrorCanvas (untested, compare on screen).
7. Lyrics open on 폴드 울트라 unfolded: not 5:5; left half must be the cover-screen player → (untested).
8. Landscape (폴드 울트라 inner side) not 5:5, mirror sharp → (untested).
9. Queue opened from lyrics overlaps the lyrics/chips → (untested).
10. Output (device) picker pops in with no animation. Old 0.20.0: GlassMenu popover from the chip (scale 0.9→1 + fade,
    spring 420/0.82); plan §4 made it one bottom list — animate it (old bottom sheets rise with that spring, scrim 32 %).
11. Tapping the quality line must open the sound sheet (old `NowPlaying.audioInfoSheet`: song quality, output kind/codec,
    phone mixer rate/buffer, media volume, hi-res tier, EQ, change output, phone sound settings, more). Strings `snd_*`
    exist in app/ res (en/ko/ja) to copy.
12. User: "아니걍 .20이랑 비교리뷰 한번 더 해봐" — do a FULL 0.20.0 vs Next review (every screen, tap, sheet, transition),
    post one written difference list with screenshots, then fix all at once.
Differences already found by reading old code (not yet in Next):
- Cover swipe left/right = next/prev with the cover paging (old `startPaging`, full-bleed only).
- Long press on the cover turns it over to the album's songs (old flip, U1 4.5).
- Plateau artist tap → artist page (old `goArtist`); ＋ = local like + add sheet (old `plusTap`).
- Player ⋮ = old `moreMenu` bottom sheet: open in Spotify, song radio, share, up next, save queue as playlist, sleep timer
  (with time left), link lyrics (only when none), EQ. Next shows the browse song menu instead.
- Aa menu (old ~13250): size, share lyrics card, start here, start guess, link lyrics by hand (LyricsPick), edit lyrics,
  lyrics source info (also a source line at the end of the lyrics, tappable). Next has size/start here/reset only.
- Queue: ∞ autoplay capsule, "go to current playlist/album" pill, lyrics capsule on two columns, save queue.
- Wide windows: old "곡 정보" handle button (`wideHandle` → showWideInfo).
- Strip shows the playlist/album name (old) — `UpNext` now looks it up.
Older still open: playback device check from b27; "known diffs" from b20 (queue ∞ + go-to-album pill, lyrics wrap width).

## Playback failure — what is known
- Logic matches old `Player.toggle/play` and `SpotifyWeb` line for line (same page, SDK, permissions, nonce, scope check,
  empty-session take-over). Recording b30: ⏯ → pause icon → back to play within ~1 s, no toast, position frozen, strip
  "재생 중 · 이 휴대폰".
- No toast means either the in-app path ran (SDK `togglePlay` on a device with nothing loaded) or a PUT succeeded and a
  refresh reverted the optimistic state, or something paused it at once.
- Strongest suspect (not proven): `SirenApp.gate()` asks for audio focus as soon as the OPTIMISTIC state says playing;
  old code asked only once the SDK state said it plays (`PlaybackGuard.requestFocus` in SpotifyWeb.onState). If the
  WebView's own audio then takes focus, `AudioFocus` gets LOSS → `pause()` → `spotify.toggle()` = instant pause. Fix
  idea: take focus only from `onSdkState` (!paused), ignore a loss within ~1.5 s of a play, never pause on LOSS unless the
  SDK is sounding.
- Other gaps: `toggle()` to play has no "no sound" check (only `startPlay` has `checkSound`); add it, and put device state
  (page running/ready/id, lastError, reportedDevice, focus losses) into the toast so the next device report says why.
  The user has no PC (no logcat), so evidence must be shown in the app.

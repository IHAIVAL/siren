# Lyrics page: controls float over the lyrics, then leave

Decision (user, 12-07, two cards). 14:30 KST the user first picked "컨트롤 없이 가사만"; 14:31 looked at the reference
video again ("가사 위에 플레이어 띄우다 완전 전체가 되는데 이게 나으려나") and 14:33 picked **"영상처럼 띄웠다가 가사만"**:
opening the lyrics leaves the controls floating over the lyrics for about 3 s (b68 item 3, was 5 s), then they go and the lines run to the
foot of the screen; a touch brings them back; while paused they stay.

This replaces the 12-03 rule "nothing hides by itself, a touch brings nothing back". What stays from 12-03: ONE
lyrics screen. There is no second mode and no second layout: the same screen with one value, `controls` (1 shown,
0 gone), and the lines are laid out the same for every value of it.

Reference video (iOS, seen in stills): the controls keep their shape and place, fade in ~0.3 s about 5 s after the
lyrics opened; the sung line does not move, lines under it appear down to the foot; the header (small cover, title,
star, ⋯) stays.

Code read at `claude/project-thread-7higg8` @ `3624c87` (0.0.14). Line numbers are from there.

## 1. What the user sees (one column: phone upright, fold cover screens, the split's player pane)

| | now | after |
|---|---|---|
| Open lyrics | plateau shrinks to the small plateau at the foot and stays | same, and it stays for 3 s after the last touch |
| Then | | small plateau and the queue · 지금 시작 · Aa · Sing row fade out (300 ms, dropping 12dp); lines appear down to the foot |
| Touch (tap anywhere, start of a scroll) | | they fade back in (200 ms); a tap on a line still seeks |
| Paused, menu or sheet open, seek bar held, TalkBack on, no lyrics for the song | | they stay |
| Header (small cover, title, ＋ ⋮) | stays | stays |
| Two columns (phone on its side, unfolded full screen, tablet) | plateau under the cover | unchanged, nothing hides |

The floating controls are the existing small plateau (the plateau without its title rows, the title being in the
header). No new form.

## 2. Layout (`layout/PlayerLayout.kt`, `oneColumn`, lines 448–500)

- C1 `Progress.controls: Float = 1f`. The effective hide is `h = l × (1 − controls) × (1 − s)` (`l` = lyrics, `s` =
  sheet): only the open lyrics page hides anything, and the queue raised from it always has its block.
- C2 New `plateauAlpha = 1 − h` and the plateau's box moved down `12dp × h`. Its form is as now
  (`lerp(plateauFull, plateauCompact, l)`, `plateauCompact = l`).
- C3 `chipsAlpha = fadeIn(l) × (1 − h)`; the row's place as now.
- C4 `lyricsBox`: foot = `bottom` (= `pane.b − insets.bottom − FLOAT`) for every value of `controls`, so the lines are
  never laid out again. New `lyricsFoot = lerp(plateauCompact.t − 8, bottom, h)`: the lines are drawn down to it with a
  soft fade of 24dp above it (a DstIn gradient on the lyrics' layer, as `PlayerScreen.kt` 708–720 does for the stage),
  so nothing shows through the floating plateau.
- C5 `anchorY` unchanged (22 % of the box down to 8dp over the small plateau): the sung line stays where it is and
  never moves when the controls come and go. `likeFull` (unfolded split) unchanged.
- C6 Split ↔ full with the lyrics open (line 280 on): `plateauAlpha`, `lyricsFoot` lerp to the two-column layout's
  (alpha 1). Two-column `content` sets `plateauAlpha = 1`.

## 3. Behaviour

- B1 `ui/ControlsClock.kt` (plain class, no Android): input = events (lyricsOpened, touchDown, touchUp, playing
  on/off, hold on/off) with their time; output = shown or not. Shown on lyricsOpened and on every touchDown; hidden
  `HIDE_MS = 2700` (+ 0.3 s fade = 3 s; b68 item 3, was 5000) after the later of lyricsOpened / last touchUp, unless a hold is on. Holds: not playing, a menu or
  sheet open (Aa, ⋮, ＋, output picker, sound sheet), the seek bar held, TalkBack / touch exploration on, no lyrics
  shown (loading, none, error).
- B2 `ui/PlayerMotion.kt`: `val controls = Animatable(1f)`, driven by the clock: to 0 in 300 ms, to 1 in 200 ms. It is
  part of the `Progress` given to `Layout.compute`. Reset to 1 whenever `lyrics` is 0.
- B3 `ui/PlayerScreen.kt`: one pointer watcher over the lyrics page (initial pass, never consumes) feeds touchDown /
  touchUp. The plateau and the buttons' row take touches only while `controls > 0.5`; under that the touch goes to the
  lines (and brings the controls back). Plateau and row are not drawn at alpha 0 (the seek bar's wave stops).
- B4 A song change does not bring them back. Pause → shown at once; resume → 3 s from then.
- B5 Back, drag down, the header's tap: as now.
- B6 Kept across rotation / fold as the lyrics state is; after such a change the clock starts again from "opened".

## 4. Tests

Existing layout and behaviour checks stay as they are (they run at `controls = 1`, the default). New:

- `ControlsClockTest`: gone 3 s after opening; a touch at 2 s moves it to 3 s after the finger lifts; never while
  paused, a hold is on, or TalkBack is on; back at once on touchDown.
- `LayoutTest`: at `lyrics = 1`, `controls = 0`: `plateauAlpha == 0`, `chipsAlpha == 0`, `lyricsFoot == bottom`;
  `lyrics` box and `lyricsAnchor` equal to those at `controls = 1`. At `lyrics = 0` the layout is equal for
  `controls` 0 and 1. With `sheet = 1` the block is there for `controls = 0`. Two-column layouts equal for 0 and 1.
- `BehaviourTest` L8 "가사 화면: 3초 뒤 컨트롤이 사라지고 가사가 아래까지, 누르면 돌아옴, 일시정지 중엔 그대로":
  open the lyrics, advance 5.3 s → "Aa" not found, a line's text found under the old plateau's top; tap → "Aa" found;
  pause, advance 10 s → still found; a tap on a line seeks in both states.

## 5. Device checks

1. Phone, 폴드 울트라 cover screen, 와이드 폴드 cover screen, 폴드 울트라 split pane: open the lyrics, hands off: after ~3 s
   the controls fade, lines reach the foot, the sung line does not move.
2. Tap an empty place, scroll, tap a line (seeks): controls back each time, gone again 3 s after letting go.
3. Pause: they stay. Play: gone after 3 s.
4. Aa menu, ⋮, output picker open for more than 5 s: they stay; close → 5 s.
5. Controls gone → Back / drag down / header tap: the player returns with its plateau, nothing jumps.
6. Controls gone → 폴드 울트라 handle to full screen and back; rotate; fold: plateau under the cover in two columns, no
   flash; back in one column the 5 s start again.
7. Phone on its side, tablet, unfolded full screen: nothing hides.

## 6. Not done

- No setting for the time, no "always shown" option (ask if the user wants one after trying it).
- No new plateau form; the full plateau is not floated over the lyrics.
- Two-column layouts untouched.

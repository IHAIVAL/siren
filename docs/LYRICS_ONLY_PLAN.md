# Lyrics page: lyrics only, no bottom controls

Decision (user, 12-07 14:30 KST, decision card "컨트롤 없이 가사만"; user's words 14:27: "하단 축소 컨트롤 자체가 필요 없고
전체 가사로만 넘어가야 하지 않을까"): on the one-column lyrics page the small plateau goes away and the lines run to the
foot of the screen. This replaces the 12-03 rule "compact plateau = the real plateau without its title rows" and diff
item 28 (small plateau's height). The 12-03 rule "one lyrics mode, nothing hides by itself, a touch brings nothing
back" stays: there is no auto-hide and no second mode.

Code read at `claude/project-thread-7higg8` @ `3624c87` (0.0.14). Line numbers are from there.

## 1. What the user sees

| | now | after |
|---|---|---|
| Open lyrics (one column) | plateau shrinks to the small plateau at the foot (~144dp phone, 117dp beside the pages) | plateau leaves through the foot of the screen in the same motion; nothing is left at the foot |
| Lines | end 8dp over the small plateau | run to the foot (8dp over the navigation inset) |
| queue · 지금 시작 · Aa · Sing | right end of the lines, foot 8dp over the small plateau | same row, same right end, foot at the lines' foot (floating over the lines as now) |
| Pause, skip, seek bar, quality, output on the lyrics page | on the small plateau | not on this page; back on the player. A tap on a line still seeks |
| Two columns (phone on its side, unfolded full screen, tablet) | plateau under the cover, lines fill the right column | unchanged |

Not added (offered to the user, not asked for yet): a play/pause button in the buttons' row.

## 2. Changes

All in the one-column path, `layout/PlayerLayout.kt` `oneColumn` (lines 448–500), every window kind that goes
through it: phone upright, the fold cover screens, the split's player pane.

- L1 `plateau`: `lerp(plateauFull, plateauGone, l)` with `plateauGone = plateauFull` moved down until its top is at
  `pane.b` (the card keeps its full form and size; it only moves). No alpha change, no reshaping. `plateauCompact`
  (the box, line 453) is deleted.
- L2 `lyricsBox`: foot = `bottom` (= `pane.b − insets.bottom − FLOAT`, line 450) instead of `plateauCompact.t − 8`.
- L3 `chips`: foot = `bottom` instead of `plateau.t − 8`. It must not follow the moving plateau any more: the row is at
  its final place for every `l` and only fades in (`chipsAlpha = fadeIn(l)` as now). `lyrics.b == chips.b` stays true.
- L4 `anchorY`: `lyricsBox.t + (bottom − lyricsBox.t) × LyricsLook.ANCHOR` (same share, of the taller box). The unfolded
  split's rule (`likeFull`) is unchanged.
- L5 The queue opened from the lyrics page (`s = p.sheet`): `plateau = lerp(plateau, mini, s)` stays, so the block
  comes up from under the screen to the raised block's place as the sheet rises. Check that the raised form's rows
  (`PlateauRows.of(…, sheet)`) start from the full form, since the compact form is gone.
- L6 Split ↔ full with the lyrics open (`lerp(a.plateau, b.plateau, e)`, line 292): the plateau now rises from under
  the split pane to its place under the cover. `plateauCompact` (the value, lines 35, 293, 490, 635) is deleted.
- L7 `PlateauRows`: delete `compact` from `of()` and `height()`, `compactForm`, `compactH`, `MINI_PLATE_TOP` and the
  small plateau's label row (quality left, output right). `MINI_H` and the raised form stay. `ui/Plateau.kt`: drop the
  `compact` parameter, `center = 1f − compact` becomes centred, the output label used only by the small plateau goes.
  `selftest/SelfTest.kt:357`: drop `compact=`.
- L8 `ui/PlayerScreen.kt`: the plateau below the screen takes no touches (it is outside the pane; confirm the pointer
  area is the box). The lines' tap-to-seek and scroll cover the new area; the buttons' row keeps priority over the lines.
  The seek bar's wave / position updates for a plateau that is fully off screen can stop (no draw when `l ≥ 1` and
  `s == 0`).

One implementation, old path deleted (regression rules): no flag, no setting.

## 3. Tests

Changed because the feature they describe is removed (report the list in PROGRESS, as CLAUDE.md asks):

- `LayoutTest.lyricsPagePutsTheCoverInTheHeaderAndCompactsThePlateau` → cover in the header, plateau's top at or
  under `pane.b`, `chips.b == pane.b − insets.bottom − FLOAT`, `lyrics.b == chips.b`.
- `BehaviourTest` L5 (small plateau's height and the buttons' place over it) → "가사 화면: 플래토 없음, 가사가 화면
  아래까지, 버튼은 오른쪽 아래" (plateau not drawn inside the pane at `lyrics = 1`; Aa found at the foot; the buttons'
  right end as before).
- `PlateauRowsTest` line 27: without `lay.plateauCompact`.

New checks:

- at `lyrics = 0.5` the plateau's box is the full card moved down (same width and height as at 0): one plateau, it
  only moves.
- the buttons' row is at the same place for `lyrics` 0.3, 0.6, 1 (does not ride the plateau).
- the queue from the lyrics page: at `sheet = 1` the raised block is where it is when opened from the player.
- two-column layouts: the layout at `lyrics = 1` is equal before and after (no change there).

## 4. Device checks

1. Phone, 폴드 울트라 cover screen, 와이드 폴드 cover screen: open and close the lyrics. The plateau leaves and returns
   in one motion with the cover; nothing jumps or flashes; the lines reach the foot.
2. 폴드 울트라 split view: same in the player pane.
3. Lyrics open → ☰: the queue rises with the block at the top as from the player; close → back to lyrics only.
4. 폴드 울트라 split, lyrics open → drag the handle to full screen and back: the plateau comes in under the cover and
   leaves again, lines stay put.
5. Lyrics open → rotate, fold, Back: same states as before the change.

## 5. Not done

- No auto-hide (the reference video's way), no touch-to-show.
- No new button unless the user asks for the play/pause one.
- Two-column layouts untouched.

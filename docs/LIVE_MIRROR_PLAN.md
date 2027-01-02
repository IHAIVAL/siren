# The moving cover's mirror follows its clip (brief for Opus)

2027-01-02, thread "Make the moving cover's mirror live". User: "음직이는 커버용 미러 말인데 실시간 되나?"
Base branch: `claude/project-thread-5xzbv3` (the stage's A2 / A2b work). Plan only; nothing of this is in a build.
The film of it: `/mnt/project-files/live-mirror/live_mirror.mp4`, its rig in `live-mirror/src/`.

## 1. What is there now (read in the code)

- A moving cover in the cover's place is a `Clip` with `onCover = true`: Apple's (`art/MotionStore.kt`) and the user's own square one (`art/MyMotionStore.kt`). It plays in a `TextureView` (`ui/CanvasLayer.kt` `CanvasClip`).
- Its mirror is a STILL. `SirenApp.motionArt` (a `TrackArtStore`, `ownOnly`) makes an `Art` from `Clip.still`, the clip's first picture: cover, palette and the 3×3 sheet (`look/MirrorCanvas.build`). `PlayerScreen` takes it as `ownArt` and crosses it in with the clip (`CrossArt(shown.art, ownArt, { ownK })`). It is made once a clip file and never renewed while the clip plays. For the user's own square clip the song's art itself is that picture (`TrackArtStore.artOf`).
- So the edge fits only while the clip shows its first picture, once a loop. The rest of the time a moving picture stands on a mirror of another moment: a hard line on all four sides (film, left half).
- `look/ClipMirror.kt` `rememberClipMirror` is the PC's only (`desktop/…/shell/WholePlayer.kt`, a tall clip in the whole window): also the first picture.
- `MediaClips.frames()` (18 px wide, one every 500 ms, at most 32) feeds the glow round a Canvas. It is not used for a moving cover (`glowLive = !onCover`) and is far too coarse and too slow for a mirror.
- **A mirror that follows a video is already in the app**: `ui/VideoMirror.kt` (3.16.0), for a song's own YouTube video. `CanvasClip(under = …)` records the `TextureView` into a `GraphicsLayer` (`live`) and `VideoMirror` draws that layer again, turned over at each edge, at a third of the size, in up to 5 copies blurred by `RenderEffect`, masked and darkened by the sheet's own rule (`MirrorFall` = `MirrorCanvas.at`). All of it on the graphics chip; no picture is read back. It is drawn again with each picture of the clip (`ClipShow.beat`, counted in `onSurfaceTextureUpdated`). Its weight on a phone was never checked (docs/PROGRESS.md, the video entry's open [실기기] line "둘레가 폰에 무거운지").

## 2. Ways compared

| Way | Work | Main thread | GPU | Same moment as the clip |
|---|---|---|---|---|
| **A. `VideoMirror` for `onCover` clips** (proposed) | about 20 lines + switch + record line | records about 9 small display lists a clip picture (section `video.mirror` measures it) | a clip picture: up to 9 layers of 1/9 of the stage + 4 blurs. 폴드 울트라 cover about 2.3 MP a picture, 70 MP/s at 30 pictures; unfolded and tablet about 4 to 5 MP, 120 to 150 MP/s. The screen itself fills 280 to 590 MP/s at 120 Hz. 9 to 20 MB of layers | same texture; by my reading of the code the mirror is redrawn one screen frame after the clip's picture (8 ms at 120 Hz, 17 ms at 60 Hz). Not measured |
| B. small pictures from the file at a modest rate into `MirrorCanvas.build` | a second decoder, a clock, uploads | a bitmap upload per picture | small | no: two decoders, the mirror a picture or more behind, and at 10 pictures a second it steps while the clip glides. The edge tears. Rejected |
| C. one decoder into hardware buffers, cover and mirror drawn from the same buffer | replaces the `TextureView` path for these clips | more | like A | exactly the same frame. Only if A's one frame shows on a device |

No new library in any of them.

## 3. What to build: stage M1

1. `PlayerScreen`: where `CanvasClip(… under = if (c !is VideoClip) null else …)` stands, a moving cover gets a mirror too. Do not grow `PlayerScreen`'s method (it is near the limit, `checkFastMethodSizes`): put it in `VideoMirror.kt` as a small composable, e.g. `MovingMirror(…)`, that calls `VideoMirror(fit, fit, stageBox, paneBox, phone, lift, k, beat, picture)`. For a moving cover the picture's box and the cover's square are the same box: `pc.pic.atRest(lay.coverLift)`.
2. Strength: `k = clipK * lay.mirror`, and on a turn to the album side as the video has it (`1 − FlipFrame.leftK(FlipFrame.shrink(fk))`). It must be what the still sheet under it has at every moment of every way, so the two never differ in strength. Check the LP판 / 액자 look: DESIGN §5 says a moving cover stands as it always did, with its mirror; nothing to add there, but test it.
3. `motionArt` stays. Its sheet lies under the live mirror and is what is seen: before the clip's first picture, on the frame a song slides in (`StillFace`), while saving power (no clip plays), and where the live mirror has melted. On the first picture both are the same picture, so the live one comes in unseen.
4. Rules that hold: player's stage only (card 12-22 01:38 KST "플레이어 화면만"): bar, widget, notification, lists keep the album cover. DESIGN §5: one mirror, the same on four sides; `MirrorFall` already follows the sheet's numbers, change none.
5. Not in M1, say so in PROGRESS as proposals: the tablet's right panel (`ui/SideNow.kt`), 미리듣기 (`preview/`), the PC's whole-window player (`rememberClipMirror`), a Canvas (it has its glow).

### When it rests (check each in a test, change only what fails)

- **Paused song**: the clip is paused with the song (`ClipShow.set … playing`), no picture comes, `beat` does not count, nothing is redrawn. The mirror shows the picture the clip stopped on.
- **Hidden** (lyrics page, whole sheet): `ClipShow.hide` pauses the clip. Nothing is drawn.
- **Power saving**: no clip at all (`clipOpen … isPowerSaveMode != true`): the still cover and its still sheet, as today.
- **Loop**: `MediaPlayer.isLooping`, the same texture: the mirror jumps with the clip.
- **Open, close, drag, handle, queue up**: the mirror is a layer that is only moved (`lift`, alpha). It is drawn again only when the clip has a new picture, 24 to 30 times a second, not with each frame of the way. Leave it live in M1 and measure (§4).
- **Turn to the album side**: the clip is paused while it turns (`FlipFrame.turning`), its picture flies as a snapshot, the mirror fades by `leftK` onto the still sheet.
- **Song change**: the leaving face is a snapshot on the still sheet, as today (its missing mirror on a dissolve is an older note, not this stage).
- **A2 / A2b** ("no blur work during player motion") are about `Stage`'s own backgrounds. This mirror makes none of those; but its blurs are blur work too. If §4's line shows more late frames on the ways with it on, stage M2: while `PlayerMotion` runs a way, the clip is held (`player.play(false)`, going on at the end), so clip and mirror stand on one picture and nothing tears. Not before it is measured: a cover that freezes on every open is seen too.
- With the plateau's face on (off by default) on one column, `Stage.drawGround` lays the still sheet's mirror on the card. See what a video does there and do the same; if it shows the first picture's colours under a moving one, report it, do not redesign the card.

## 4. The switch back and the record

- Switch: `look/Without` gets `LIVE_MIRROR` (Settings > Debug, test builds, where the others are; `FrameStats.withoutLine` names it). On: the mirror is the still sheet alone, as before M1. It is a measuring switch, not a setting: DESIGN rule 1 (no old path behind a switch) holds, and it goes when the device check is done.
- Section: the draw of this mirror counts as `cover.mirror`, apart from a video's `video.mirror`.
- One line in the frame record's summary (`ci/FrameStats`, as `lyricsLine` / `seekLine` are made), counted only on frames while a moving cover's clip shows on the open player:
  `moving cover's mirror: live 41 s, 1203 pictures (29.3/s), frames 4920, late 12 (0.2 %), gpu 2.1 / 4.8 ms (median / p95), on a way: frames 310, late 4; still 38 s, frames 4560, late 9 (0.2 %), gpu 1.6 / 3.9 ms`
  "still" is the same count while `Without.LIVE_MIRROR` is on. Pictures from `ClipShow.beat`. GPU time from `FrameMetrics` (already read). "On a way": frames inside a `moveBegan` stretch.
- No trace, no developer option is asked of the user (project rule).

## 5. Tests (none removed or weakened)

- A `CanvasEdge…` behaviour class, PixelCopy (a blur needs the GPU path; `RecordLabelTest` shows how). The rig in `live-mirror/src/CanvasEdgeLiveMirrorFilmTest.kt` sets up a moving cover with its own art; it needs a way to give the clip a picture (`ClipShow.film` in `prototype.patch` is the film's hack, make a proper test seam).
  - With a second picture of other colours on the clip: the point just outside each edge of the cover has the colour of the point just inside (the turned-over picture), not the first picture's. With `Without.LIVE_MIRROR`: the first picture's.
  - Paused: no `cover.mirror` section runs over 1 s of frames.
  - 폴드 울트라 cover, unfolded whole, split, tablet whole, phone on its side: the mirror's strength equals the sheet's at rest and halfway of open, lyrics and turn.
  - LP판 and 액자 chosen: as before M1.
- `VideoPlace` / `CanvasEdgeVideo*` stay green: the video's path is not to change.

## 6. Only a device can tell

- [실기기] Speed and heat: the blurs of `VideoMirror` were never measured on a phone. 폴드 울트라 both screens, 와이드 폴드, 탭 S10+: a song with an Apple moving cover and one with the user's own, one minute each way of the switch, then Settings > Debug > frame record: the line above.
- [실기기] Whether the one-frame delay at the edge can be seen (look at the cover's edge on a fast-moving clip, 120 Hz and 60 Hz).
- [실기기] Open, close, drag, handle between split and whole, queue up, long press: no stutter that was not there with the switch on "still".
- Battery: not measurable here. The line's GPU time, and a look at the battery after ten minutes each way.

## 7. What the film is and is not

`live_mirror.mp4`: the real `PlayerScreen` in Robolectric (hardware path, PixelCopy), `prototype.patch` applied: left as it is now, right with `VideoMirror` under the moving cover. No decoder runs there, so each picture of the clip was handed to the player as a bitmap (`ClipShow.film`), 90 pictures of a 3 s loop. The clip is not Apple's: one album cover made to move with ffmpeg (zoom, drift, colour), stronger than most Apple covers so the edge shows. The film proves the look of the edge and that the existing mirror code takes a moving cover with two changed lines. It says nothing of speed, heat, battery or the real delay between a `TextureView` picture and its mirror.

## 8. Seen in the film's frames

- All four windows (폴드 울트라 cover 391×960, unfolded whole 707×823, 와이드 폴드 unfolded 704×932, tablet 1400×876 whole): with the prototype the hard line on every side of the cover is gone; nothing else on the screen changed.
- The mirror's first copy is sharp right at the edge, so a flaw at the picture's own rim is doubled there (the test cover's light corner shows as a small diamond). Real clips have clean rims; look at it on a device anyway.
- The tablet's stage column ends in a vertical line right of the cover, now and with the prototype alike: not from this work, not touched.
- `stills.jpg`: eight moments of the film on one sheet.

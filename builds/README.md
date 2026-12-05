# Siren 빌드 목록

모든 디버그 APK의 버전 이름과 내려받기 링크입니다. 최신이 위에 있습니다. 시각은 한국 시간입니다.

- 버전 이름(2026-12-02 다시 정리): `주.부.수`, 0.1.0부터. 새 기능이 들어가면 가운데 숫자가 오르고 끝 숫자는 0으로, 고치기만 한 빌드는 끝 숫자가 오릅니다. 파일 이름은 `siren-<버전>-b<빌드>-<커밋>.apk`.
- 빌드 번호: GitHub Actions debug-apk 실행 번호(앱의 versionCode). 겹치지 않고 계속 커집니다.
- 아래 "이전 이름" 묶음은 다시 정리하기 전 이름(`0.<묶음>.<번호>`)입니다. 새 0.1.x와 다른 빌드입니다.
- 꼬리표: `design` = 디자인(D) 브랜치 빌드(중단됨), `i1` = 아이콘 브랜치 빌드, `local` = PC에서 만든 빌드, 그 밖의 꼬리표 = 그 작업 브랜치에서 따로 돌린 빌드. 꼬리표 없음 = 통합 브랜치 빌드.
- 요약은 그 빌드에 들어간 가장 최근 커밋의 제목입니다.


## 0.20

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.20.15 | 779 | 12-05 10:06 | `6d4fea04` | Docs: finalize full app rewrite plan (user approved 12-05) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.20.15-b779-6d4fea04.apk) |
| 0.20.15 | 778 | 12-04 10:51 | `7da2c712` | Docs: plan one output-device picker (Connect + local outputs) for every source | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.20.15-b778-7da2c712.apk) |
| 0.20.15 | 777 | 12-04 10:48 | `eac220ca` | Tools: add ui-ux-pro-max design skill | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.20.15-b777-eac220ca.apk) |
| 0.20.15 | 776 | 12-04 10:44 | `6e31b27b` | Docs: add the YouTube Music source to the player rewrite plan | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.20.15-b776-6e31b27b.apk) |
| 0.20.15 | 775 | 12-03 23:05 | `3415fb94` | U1-fb: the preview's room never under the status bar, even where its own place reaches it | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.20.15-b775-3415fb94.apk) |
| 0.20.14 | 774 | 12-03 22:54 | `5da2433e` | L1: the lyrics page keeps the credit lines in view, dimmed, never focused (no time span); the preview leaves them out | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.20.14-b774-5da2433e.apk) |
| 0.20.13 | 773 | 12-03 22:52 | `4890569d` | U1-fb: the preview line follows its place every frame (shown at once, after a turn too), the break's dots in the preview, a phone on its side: the preview just over a shorter card, under the status bar (user 12-03 22:41) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.20.13-b773-4890569d.apk) |
| 0.20.12 | 772 | 12-03 22:47 | `8b1867f8` | U1-fb: the lyrics' lines placed through their layout params, so the page's own layout never gives them its full size for a moment | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.20.12-b772-8b1867f8.apk) |
| 0.20.11 | 771 | 12-03 22:45 | `b30987d0` | U1-fb: the lyrics' width held from before the handle was taken (it was read back after their own layout had changed it); test: a foreign line long enough to want its Korean lines | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.20.11-b771-b30987d0.apk) |
| 0.20.10 | 770 | 12-03 22:31 | `9afc5b6f` | U1-fb: tests: the lyrics page tests turn the lyrics on (launch() has them off), so they test the lines | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.20.10-b770-9afc5b6f.apk) |
| 0.20.9 | 769 | 12-03 22:16 | `74b40ab4` | U1-fb: the preview line is drawn as the lyrics page draws its lines: the same converted lines and word timing, Accompanist's line, the same caption; the preview's own letter guess removed with its tests (user 12-03 22:12) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.20.9-b769-74b40ab4.apk) |
| 0.20.8 | 768 | 12-03 22:14 | `21178772` | U1-fb: tests: wait for the lyrics to be bound before reading the lyrics page's buttons and lines | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.20.8-b768-21178772.apk) |
| 0.20.7 | 767 | 12-03 22:07 | `bc135526` | U1-fb: the lyrics stay on screen while the split's handle is dragged with them open: the page's state set at once for the layout it goes to, no switching back and forth near that width, the lines' size kept as their width is (user 12-03 22:01, 22:04) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.20.7-b767-bc135526.apk) |
| 0.20.6 | 766 | 12-03 22:05 | `8d8667f9` | U1-fb: fix the build (an annotation moved with the new function) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.20.6-b766-8d8667f9.apk) |
| 0.20.5 | 762 | 12-03 21:59 | `7d2631fe` | U1-fb: the preview line lights its words as they are sung again, without the glow; the translation stays the bright line under it (user 12-03 21:57) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.20.5-b762-7d2631fe.apk) |
| 0.20.4 | 761 | 12-03 21:55 | `70683820` | U1-fb: the lyrics keep the split's width in the full screen, at the right: no new layout of the lines going between them (user 12-03 21:53) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.20.4-b761-70683820.apk) |
| 0.20.3 | 760 | 12-03 21:46 | `ae5df4fe` | U1-fb: the compact player over the queue sheet and the song info keeps its progress line (user 12-03 21:38, the song info's gap) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.20.3-b760-ae5df4fe.apk) |
| 0.20.2 | 759 | 12-03 21:45 | `9b75dcfd` | U1-fb: 0.20.0 device bugs: shuffle/repeat stay on the plateau's row; the seek bar option removed (wave always, flat on the small plateau); the button beside Aa opens the queue; a swipe up on the plateau raises the song info; the preview line plain text with the translation bright and pronunciation only with Sing; the lyrics page without the per-line blur (user 12-03 21:37-21:40) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.20.2-b759-9b75dcfd.apk) |
| 0.20.1 | 758 | 12-03 21:34 | `2de745b9` | U1-fb: the lyrics page's two looks removed, not kept behind a switch: no wait to hide the controls, no touch bringing them back, no timers; tests of the removed looks (lyricsPageGoesFullScreen, fullScreenLyricsReachTheTop) removed with it (user 12-03 20:50, 21:29) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.20.1-b758-2de745b9.apk) |
| 0.20.0 | 757 | 12-03 21:29 | `9b840608` | U1-fb: the preview line's title from the track's name (compile fix) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.20.0-b757-9b840608.apk) |

## 0.19

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.19.5 | 754 | 12-03 21:11 | `6ca9b606` | U1-fb: tests: the two-look lyrics tests run with the one look and Accompanist off (kept behind the switch); our own lines' swipe test with Accompanist off; the one-look test checks Aa at the foot and + beside the menu | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.19.5-b754-6ca9b606.apk) |
| 0.19.4 | 753 | 12-03 20:57 | `f913a6fd` | U1-fb: the glide keeps its offsets over the layout's own transforms (the side panel's look was cleared over them) and starts from where the controls were drawn | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.19.4-b753-f913a6fd.apk) |
| 0.19.3 | 752 | 12-03 20:55 | `914c6e8d` | U1-fb: one look for the lyrics page: the controls on a small plateau at the foot (no title, the output's name small at its bottom right), the way to the queue beside Aa and Sing at the top, the progress and the strip not shown, nothing waiting to hide or coming back on a touch (user 12-03 20:50-20:51) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.19.3-b752-914c6e8d.apk) |
| 0.19.2 | 751 | 12-03 20:53 | `3eda484d` | A10-fix: PROGRESS note for the header glide | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.19.2-b751-3eda484d.apk) |
| 0.19.1 | 750 | 12-03 20:50 | `969be6bd` | U1-fb: the split dragged wider with the lyrics open: the controls and the lyrics' buttons fade out where they were and in at the full screen's place instead of sliding over the lines (user 12-03 20:46) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.19.1-b750-969be6bd.apk) |
| 0.19.0 | 749 | 12-03 20:48 | `adbaf6ef` | U1-fb: device fixes of 12-03 20:41-20:43: the split dragged to the edge is the full screen all the way (cover and controls glide with the boundary, nothing changes at the end); the full screen's side mirrors reach the window's foot and darken like the mirror below (no box beside the plateau, no soft band over the cover's column at the top); a song's title shows as soon as its cover does; the song after next gets its mirrors ahead too | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.19.0-b749-adbaf6ef.apk) |

## 0.18

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.18.11 | 748 | 12-03 20:39 | `fc31e9c5` | U1-fb: the split dragged wider with the lyrics open: the controls, the strip and the lyrics' buttons glide from the side panel's places to the full screen's with the boundary instead of jumping (user 12-03 20:29) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.18.11-b748-fc31e9c5.apk) |
| 0.18.9 `1dp5eu` | 747 | 12-03 20:39 | `b8cbdcef` | A10-fix: a playlist's cover and titles and an artist's photo glide to their new places when the split opens or closes (no jump; a rebuild mid-glide goes on from where they are) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.18.9-1dp5eu-b747-b8cbdcef.apk) |
| 0.18.10 | 746 | 12-03 20:38 | `ff6249e8` | U1-fb: one mirror for the cover in every layout: the full screen's mirrors above and below are the split's, scaled with the cover through the change; the empty strips beside the full screen's cover hold its mirrored edge in their inner half, melting into the blurred background (user 12-03 20:31-20:33) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.18.10-b746-ff6249e8.apk) |
| 0.18.9 | 745 | 12-03 20:30 | `dfbfe1a8` | U1-fb: test: the title changes with its cover | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.18.9-b745-dfbfe1a8.apk) |
| 0.18.8 | 744 | 12-03 20:26 | `29a3acba` | A10: PROGRESS note for chunk 10 | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.18.8-b744-29a3acba.apk) |
| 0.18.7 | 742 | 12-03 20:24 | `b98bb91a` | U1-fb: emulator shots no longer run on every push, only by hand (user 12-03) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.18.7-b742-b98bb91a.apk) |
| 0.18.7 | 741 | 12-03 20:19 | `0527e1d4` | U1-fb: tests: read the cover's place after a frame is drawn; upright, the stage-3 edge test looks just past the whole cover (the cover is never faded, user 12-03) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.18.7-b741-0527e1d4.apk) |
| 0.18.7 `1dp5eu` | 740 | 12-03 20:11 | `c22ffafa` | A10: Settings > Content in Compose (same look; home sections, disc merge, home order arrows, reset) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.18.7-1dp5eu-b740-c22ffafa.apk) |
| 0.18.6 | 739 | 12-03 20:06 | `19ffc633` | U1-fb: stage 3: with no melt past the cover (upright, no pane) its own edge fades out again instead of ending hard; past it the sharp edge is whole for its first stretch, so no step at the cover's colour boundaries | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.18.6-b739-19ffc633.apk) |
| 0.18.5 | 738 | 12-03 19:49 | `fbe8dd39` | U1-fb: tests: the let-go spring; the two stage-3 cover edge tests say what is around the edge when they fail | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.18.5-b738-fbe8dd39.apk) |
| 0.18.4 | 737 | 12-03 19:30 | `f4078517` | U1-fb: drag-open test reads the activity's page host directly | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.18.4-b737-f4078517.apk) |
| 0.18.4 | 736 | 12-03 19:21 | `83b25403` | P4: the split's panel rises whole out of the bottom with the finger (no growing card, no fade), as in the user's Cider example | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.18.4-b736-83b25403.apk) |
| 0.18.3 | 735 | 12-03 19:19 | `d0913c85` | U1-fb: the songs either side get their background made ahead too, their mirror builds are never dropped as stale, and a song change waits up to 1.4s for all of it so it changes at once (user 12-03 19:16) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.18.3-b735-d0913c85.apk) |
| 0.18.2 | 734 | 12-03 19:16 | `d6045899` | U1-fb: dragging the music bar up leaves the pages as they are until let go (no relayout per move, no black strip) (user recordings 12-03 19:11) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.18.2-b734-d6045899.apk) |
| 0.18.1 | 733 | 12-03 19:14 | `bfae7482` | U1-fb: a stand-in mirror under a new cover (and the swiped-in page) until its mirror is built, then the mirror fades in (user recording 12-03 18:55) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.18.1-b733-bfae7482.apk) |
| 0.18.0 | 732 | 12-03 19:12 | `b2115697` | P1: phase 1 report (badge, progress bar, volume in Compose) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.18.0-b732-b2115697.apk) |
| 0.18.0 | 731 | 12-03 18:54 | `8e0aa3a4` | P1: volume bar drawn in Compose (PlayerVolume), View kept for place, volume and drag; pixel tests for the bar and the volume against the old Views | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.18.0-b731-8e0aa3a4.apk) |

## 0.17

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.17.0 | 730 | 12-03 18:42 | `092589f5` | P1: quality badge letters drawn in Compose (PlayerBadge), View kept for size, steps and tap; pixel test against the old View | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.17.0-b730-092589f5.apk) |

## 0.16

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.16.10 | 729 | 12-03 18:41 | `6bb1c514` | U1-fb: tests for the song info above the tablet strip and the sheet song info reaching the right edge | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.16.10-b729-6bb1c514.apk) |
| 0.16.9 | 728 | 12-03 18:37 | `b8eca714` | P0: player Compose migration, phase 0 analysis (structure, current transition, test reflection, phase scope) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.16.9-b728-b8eca714.apk) |
| 0.16.8 | 727 | 12-03 18:35 | `bf9fa520` | P0: player Compose migration, phase 0 analysis (structure, current transition, test reflection, phase scope) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.16.8-b727-bf9fa520.apk) |
| 0.16.8 | 726 | 12-03 18:33 | `32892eea` | A9: handoff guide: the player moves to Compose in parallel; settings, menu and library work leaves it alone | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.16.8-b726-32892eea.apk) |
| 0.16.8 | 725 | 12-03 18:29 | `51467bbd` | A9: a self-contained guide to the View to Compose migration for an outside agent | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.16.8-b725-51467bbd.apk) |
| 0.16.8 | 724 | 12-03 18:11 | `06a007b7` | A9: PROGRESS: the cover fills comparison numbers | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.16.8-b724-06a007b7.apk) |
| 0.16.7 | 723 | 12-03 18:06 | `de3eb33c` | U1-fb: springs run on the time that really passed (a slow frame no longer slows them; the emulator caught the queue sheet halfway) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.16.7-b723-de3eb33c.apk) |
| 0.16.6 `1dp5eu` | 722 | 12-03 17:55 | `a7368576` | A9: the cover picture's 220dp cap includes its padding, as the ImageView's maxHeight did | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.16.6-1dp5eu-b722-a7368576.apk) |
| 0.16.6 | 721 | 12-03 17:54 | `c87623c0` | U1-fb: the tablet's second pane keeps even margins | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.16.6-b721-c87623c0.apk) |
| 0.16.5 | 720 | 12-03 17:41 | `eaea4d90` | U1-fb: the two-pane test checks the halfway layout by hand (Robolectric ends animators at once) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.16.5-b720-eaea4d90.apk) |
| 0.16.6 `1dp5eu` | 719 | 12-03 17:42 | `0782a627` | A9: the extended covers' list (Settings > Storage > cover fills) moves to Compose | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.16.6-1dp5eu-b719-0782a627.apk) |
| 0.16.5 | 718 | 12-03 17:30 | `6d040324` | U1-fb: the tablet's strip keeps the preview's place with panes open; CI shot tooling left to the tracker's branch | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.16.5-b718-6d040324.apk) |
| 0.16.4 | 717 | 12-03 17:15 | `211fa534` | U1-fb: the tablet's first pane clears the cover's melt; tests expect cover 4 : pane 6 on the tablet's full window | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.16.4-b717-211fa534.apk) |
| 0.16.3 | 716 | 12-03 16:57 | `50535e4c` | U1-fb: the tablet's full window opens a second pane beside the first (cover 4 : pane 6, two panes a third each) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.16.3-b716-50535e4c.apk) |
| 0.16.2 | 715 | 12-03 16:50 | `1db477e4` | U1-fb: tablet tests expect the 2/3 panel in the fold's one-column layout | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.16.2-b715-1db477e4.apk) |
| 0.16.2 | 714 | 12-03 16:37 | `b873b580` | U1-fb: the tablet keeps pages 1/3 : player 2/3, the player beside the pages in the 폴드 울트라 split's one-column layout | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.16.2-b714-b873b580.apk) |
| 0.16.1 | 712 | 12-03 16:35 | `9975fae8` | CI: fetch u1-shots without file contents (the one-commit fetch took 16 minutes; now under a second) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.16.1-b712-9975fae8.apk) |
| 0.16.1 | 711 | 12-03 16:30 | `20640681` | U1-fb: the tablet on its side splits half and half with the one-column player, like the 폴드 울트라 on its side (no thirds) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.16.1-b711-20640681.apk) |
| 0.16.0 | 710 | 12-03 16:25 | `7d847479` | U1-fb: the lyrics frame test logs each frame's stage (how far the change is, held or not) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.16.0-b710-7d847479.apk) |
| 0.16.0 | 709 | 12-03 16:19 | `a8532d7c` | U1-fb: tests: the split's lyrics have the full screen's size; the drag test lays out each move's frame before drawing it, as a device does | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.16.0-b709-a8532d7c.apk) |
| 0.16.0 `l4tmo2` | 708 | 12-03 16:13 | `914f2a39` | F1: Send now says how long Spotify's request limit still holds | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.16.0-l4tmo2-b708-914f2a39.apk) |

## 0.15

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.15.2 `oc1jfi` | 707 | 12-03 16:19 | `40c12434` | CI: import Duration for the unit-test timeout (java resolves to the java extension in the script) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.15.2-oc1jfi-b707-40c12434.apk) |

## 0.16

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.16.0 | 706 | 12-03 16:06 | `914f2a39` | F1: Send now says how long Spotify's request limit still holds | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.16.0-b706-914f2a39.apk) |

## 0.15

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.15.3 | 705 | 12-03 16:01 | `8d19b56e` | U1-fb: a menu from a button on the pages beside the split's player stays on the pages (the account menu) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.15.3-b705-8d19b56e.apk) |
| 0.15.2 | 703 | 12-03 15:37 | `20ef19a4` | A8: note the settings list chunk in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.15.2-b703-20ef19a4.apk) |
| 0.15.1 | 702 | 12-03 15:27 | `b7d53ec8` | U1-fb: the split's lyrics beside the pages are the full screen's lyrics (same edges, size and sung line's height), held on every frame of the change; a frame-by-frame test | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.15.1-b702-b7d53ec8.apk) |
| 0.15.0 `1dp5eu` | 701 | 12-03 15:15 | `07ecbe88` | A8: the Settings tab's list moves to Compose | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.15.0-1dp5eu-b701-07ecbe88.apk) |
| 0.15.0 | 700 | 12-03 15:19 | `fb1ad165` | L1-H: ⋮-row test: the split's panel can be the one-column player | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.15.0-b700-fb1ad165.apk) |

## 0.14

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.14.3 | 697 | 12-03 15:10 | `cf1d30f0` | U1-fb: CI records and traces the lyrics frame by frame while the split's player widens and narrows | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.14.3-b697-cf1d30f0.apk) |

## 0.15

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.15.0 `l4tmo2` | 696 | 12-03 14:36 | `7fc8c824` | L1-H: Accompanist back on the trial page, lines timed by the line filling by letters as on our lyrics page | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.15.0-l4tmo2-b696-7fc8c824.apk) |

## 0.14

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.14.2 | 695 | 12-03 14:32 | `e45565ae` | L1-H: drop the lyrics animation trial (user: both worse than ours) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.14.2-b695-e45565ae.apk) |
| 0.14.1 | 689 | 12-03 14:26 | `4b79c552` | U1-fb: the lyrics stay put in the right half while the player widens to the whole window or narrows back; the parked split handle is longer, brighter and rimmed | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.14.1-b689-4b79c552.apk) |
| 0.14.0 | 688 | 12-03 14:14 | `dfad0200` | U1-fb: the rainbow test's bounds are for the saturation the tint adds | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.14.0-b688-dfad0200.apk) |
| 0.14.0 | 687 | 12-03 14:08 | `d78a6e97` | L1-H: lab test: a loop variable of its own | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.14.0-b687-d78a6e97.apk) |

## 0.13

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.13.0 `l4tmo2` | 686 | 12-03 13:56 | `57c2830e` | L1-H: lab test: a loop variable of its own | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.13.0-l4tmo2-b686-57c2830e.apk) |
| 0.13.5 | 685 | 12-03 13:50 | `04ff17c7` | U1-fb: the rainbow test measures the colour the rainbow adds to the see-through letters | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.13.5-b685-04ff17c7.apk) |
| 0.13.0 `l4tmo2` | 684 | 12-03 13:42 | `d12b3414` | L1-H: lyrics trial page: the note above the box, the box clear of the mini player, toggle readable on the light theme | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.13.0-l4tmo2-b684-d12b3414.apk) |
| 0.13.5 | 683 | 12-03 13:39 | `4f5bacad` | U1-fb: the full-screen cover has no side mirrors; the blurred album background shows beside it | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.13.5-b683-4f5bacad.apk) |
| 0.13.4 | 682 | 12-03 13:32 | `118a7780` | U1-fb: the rainbow test finds the letters by what the setting changes, dark letters over a light plateau included | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.13.4-b682-118a7780.apk) |
| 0.13.4 | 681 | 12-03 12:57 | `ee61b67c` | U1-fb: the queue shows only the songs to come, from the next one (like Cider) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.13.4-b681-ee61b67c.apk) |
| 0.13.0 `l4tmo2` | 680 | 12-03 12:55 | `c47aef33` | L1-H: lyrics window worked out from the pane's laid-out top, not the status bar of the moment | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.13.0-l4tmo2-b680-c47aef33.apk) |
| 0.13.3 | 676 | 12-03 12:48 | `6ce659d0` | U1-fb: a phone on its side keeps the full-height cover with a pane open too; the folded card's bar lies over its foot | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.13.3-b676-6ce659d0.apk) |
| 0.13.2 | 672 | 12-03 12:42 | `42dbca70` | U1-fb: the folded card's bar of a phone on its side goes away when the phone is turned upright | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.13.2-b672-42dbca70.apk) |
| 0.13.0 `l4tmo2` | 671 | 12-03 12:40 | `663fb708` | L1-H: lyrics buttons on ⋮'s row in every split, ending left of it (Sing lay over ⋮) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.13.0-l4tmo2-b671-663fb708.apk) |
| 0.13.1 | 670 | 12-03 12:36 | `01999e23` | U1-fb: the song info in the right column ends above the strip standing there (B), never under it | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.13.1-b670-01999e23.apk) |
| 0.13.0 | 667 | 12-03 12:31 | `1e457a74` | U1-fb: phone on its side: the cover takes the window's full height past the 0.4 column; the plateau's blurred backdrop is made anew at a new size | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.13.0-b667-1e457a74.apk) |

## 0.12

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.12.4 | 666 | 12-03 12:21 | `c72cac32` | U1-fb: the quality text's rainbow setting is muted, a soft tint of each hue over the letters' own colour | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.12.4-b666-c72cac32.apk) |

## 0.13

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.13.0 `l4tmo2` | 665 | 12-03 12:13 | `6f929c0a` | L1-H: lyrics animation trial page with Accompanist and amlv | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.13.0-l4tmo2-b665-6f929c0a.apk) |

## 0.12

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.12.3 | 662 | 12-03 12:15 | `9e34688d` | U1-fb: phone on its side, no pane open: the whole cover runs the window's height, flush with the column's right edge | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.12.3-b662-9e34688d.apk) |
| 0.12.2 | 661 | 12-03 12:01 | `bc25d905` | U1-fb: phone on its side: the cover's soft left edge runs the window's height; landB card rows as the right column's; folded phone bar thinner, play only, swipe to skip; split grip parked at full screen's edge again | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.12.2-b661-bc25d905.apk) |
| 0.12.1 | 660 | 12-03 11:57 | `adbd4f03` | U1-fb: split side panel's play touch box clears the times; tablet-on-its-side test follows the B-2 pick | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.12.1-b660-adbd4f03.apk) |
| 0.12.0 | 659 | 12-03 11:44 | `398f3838` | U1-fb: CI checks out only the build lists of u1-shots (the branch outgrew the runner's disk, no APK since b629) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.12.0-b659-398f3838.apk) |

## 0.11

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.11.0 `l4tmo2` | 629 | 12-03 09:49 | `0f743693` | U1-fb: pregenMirror overload without the clear stretch (PregenTest) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.11.0-l4tmo2-b629-0f743693.apk) |
| 0.11.0 | 627 | 12-03 09:37 | `3c30161d` | U1-fb: strip like Cider's bar: Next from Autoplay with the next song, playlist cover or list icon | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.11.0-b627-3c30161d.apk) |

## 0.10

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.10.1 | 624 | 12-03 09:23 | `634642e7` | U1-fb: fix refold initializer | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.10.1-b624-634642e7.apk) |
| 0.10.0 `l4tmo2` | 613 | 12-03 08:37 | `81664c0a` | L1-H: lyrics scroll glides on after a swipe | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.10.0-l4tmo2-b613-81664c0a.apk) |
| 0.10.0 | 612 | 12-03 08:35 | `e0da25af` | U1-fb: music bar and wide now-playing strip 18% taller (not on the tablet) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.10.0-b612-e0da25af.apk) |
| 0.10.0 `1dp5eu` | 610 | 12-03 08:33 | `cadf7288` | A6: the equalizer page moves to Compose (the ten-band view stays a View inside it) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.10.0-1dp5eu-b610-cadf7288.apk) |

## 0.9

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.9.4 | 603 | 12-03 08:22 | `5dd21925` | U1-fb: side mirrors of an extended cover from the 3:4 picture | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.4-b603-5dd21925.apk) |
| 0.9.3 | 599 | 12-03 08:08 | `91c17c44` | U1-fb: pulling the side panel down widens the pages at the drag's start (no edge in the middle) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.3-b599-91c17c44.apk) |

## 0.10

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.10.0 `l4tmo2` | 598 | 12-03 08:11 | `868575fc` | L1-H: lyrics start button beside Aa for another version's lyrics | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.10.0-l4tmo2-b598-868575fc.apk) |

## 0.9

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.9.3 `1dp5eu` | 597 | 12-03 08:00 | `e53a0491` | A5: One UI slider in Compose; the ReplayGain / channel balance page moves to Compose | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.3-1dp5eu-b597-e53a0491.apk) |
| 0.9.2 | 596 | 12-03 07:01 | `34486aab` | A4: note the scrobbling chunk in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.2-b596-34486aab.apk) |
| 0.9.2 `1dp5eu` | 595 | 12-03 06:38 | `e76ce3b1` | A4: SettingsComposeTest checks the About switch's new state on a reopened page (Robolectric keeps Compose's frame clock on the first test's Choreographer) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.2-1dp5eu-b595-e76ce3b1.apk) |
| 0.9.2 `1dp5eu` | 594 | 12-03 06:12 | `3aad537a` | A4: the Compose switch tells accessibility its new state after a flip (the state was read only inside the semantics block, so nothing recomposed) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.2-1dp5eu-b594-3aad537a.apk) |
| 0.9.2 `1dp5eu` | 593 | 12-03 05:46 | `3b7e2988` | A4: SettingsComposeTest waits for the next recomposition before reading the About switch's state (flaky on CI) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.2-1dp5eu-b593-3b7e2988.apk) |
| 0.9.1 | 592 | 12-03 05:33 | `3b8bc229` | CI: device-shots finishes the run it started (only the newest waiting push runs next) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.1-b592-3b8bc229.apk) |
| 0.9.0 `1dp5eu` | 591 | 12-03 05:06 | `245556cd` | A4: the scrobbling page moves to Compose (the Last.fm / ListenBrainz sign-in dialogs stay Views) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.0-1dp5eu-b591-245556cd.apk) |
| 0.9.1 | 590 | 12-03 05:18 | `dc861181` | U1-fb: BPM for streamed songs: ISRC from Spotify's track answer, looser Deezer search, old misses dropped | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.1-b590-dc861181.apk) |
| 0.9.0 | 588 | 12-03 05:04 | `746890e8` | U1-fb: test expectations for the parked handle and the 5:5 tablet row | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.0-b588-746890e8.apk) |

## 0.8

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.8.3 | 587 | 12-03 04:24 | `47432eee` | U1-fb: CI probe of Deezer's tempo answers (BPM line empty on the device) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.3-b587-47432eee.apk) |
| 0.8.2 | 585 | 12-03 04:11 | `1d215b1b` | U1-fb: fix 0.8.0 test failures: tablet row stays beside the panel, handle parked on the fold too, strip output box, vivid rainbow, B-layout test expectations | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.2-b585-1d215b1b.apk) |
| 0.8.2 `6bt3lz` | 584 | 12-03 04:10 | `9e4388ae` | U1-design: tabular digits on the player times and album track lengths | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.2-6bt3lz-b584-9e4388ae.apk) |
| 0.8.1 | 583 | 12-03 03:41 | `88ebdeb3` | U1-fb: clearing pre-made mirrors works while a run is going | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.1-b583-88ebdeb3.apk) |
| 0.8.0 | 582 | 12-03 03:29 | `db0d83e7` | U1-fb: fix duplicate variable in the dock layout listener | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.0-b582-db0d83e7.apk) |

## 0.7

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.7.2 | 581 | 12-03 03:17 | `a6fd7f4f` | U1-fb: fix duplicate variable in the dock layout listener | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.2-b581-a6fd7f4f.apk) |

## 0.8

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.8.0 `l4tmo2` | 577 | 12-03 03:01 | `eed0f379` | L1-H: lyrics providers in one table; one place asks each provider | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.0-l4tmo2-b577-eed0f379.apk) |

## 0.7

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.7.2 `1dp5eu` | 576 | 12-03 02:49 | `6fc87db0` | A3: settings switch, icons and option rows in Compose; the General page (app language) moves to Compose | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.2-1dp5eu-b576-6fc87db0.apk) |
| 0.7.1 | 575 | 12-03 02:25 | `91e18236` | U1-fb: quality badge test follows the whole card under the cover on tall windows on their side | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.1-b575-91e18236.apk) |
| 0.7.1 | 574 | 12-03 02:14 | `43dba4ec` | U1-fb: compact Wrapped card (96dp); a tap opens Wrapped in the Spotify app, its home or the web page as fallbacks | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.1-b574-43dba4ec.apk) |
| 0.7.0 | 572 | 12-03 01:57 | `f09d1350` | U1-fb: both sides follow the split handle live while it is dragged and glides (the Claude app's split); back from the whole window returns to the split first | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.0-b572-f09d1350.apk) |

## 0.6

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.6.0 | 569 | 12-03 01:41 | `ed85f82b` | U1-fb: fixes for CI f756d63: mirror blur grows from the edge without a flat stretch; tablet search field and bar width from the panel's real width; one-stop split needs a longer drag to go full; strip test names its output through a test seam | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.6.0-b569-ed85f82b.apk) |

## 0.5

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.5.4 | 567 | 12-03 01:29 | `293af537` | U1-fb: tablet bottom bar one size with or without the player; nearly square screens split pages and player 5:5 only | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.5.4-b567-293af537.apk) |

## 0.6

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.6.0 `1dp5eu` | 566 | 12-03 01:19 | `8355b01e` | A2: keep the About before/after screenshots from CI | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.6.0-1dp5eu-b566-8355b01e.apk) |

## 0.5

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.5.3 | 564 | 12-03 01:12 | `699c51d1` | U1-fb: phone strip names this phone, keeps "Playing from", output name closer to its icon | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.5.3-b564-699c51d1.apk) |

## 0.6

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.6.0 `xepb2r` | 561 | 12-03 01:05 | `5a8cce03` | U1-motion: ShelfMotion.fill is internal (Widgets.Item is package-private) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.6.0-xepb2r-b561-5a8cce03.apk) |

## 0.5

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.5.2 `l4tmo2` | 560 | 12-03 01:03 | `617c1b56` | L1-H: the web search before Namuwiki, its pages in the search's own order | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.5.2-l4tmo2-b560-617c1b56.apk) |
| 0.5.2 | 559 | 12-03 01:01 | `673c0668` | U1-fb: phone mirror stays clear down to the plateau; plateau redrawn when the player's rect changes (opened from the collapsed bar) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.5.2-b559-673c0668.apk) |

## 0.6

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.6.0 `1dp5eu` | 558 | 12-03 01:00 | `c0304e71` | A2: move the About page to Compose (SettingsCompose: settings group, row, switch row and note drawn like the Views) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.6.0-1dp5eu-b558-c0304e71.apk) |

## 0.5

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.5.1 | 555 | 12-03 00:47 | `027eb727` | U1-fb: ratio preview keyed by the controls' width; folded landscape card leaves the strip in the right column | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.5.1-b555-027eb727.apk) |
| 0.5.1 | 554 | 12-03 00:34 | `351f377b` | A1: note the size chunk in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.5.1-b554-351f377b.apk) |
| 0.5.0 | 553 | 12-03 00:21 | `51724404` | U1-fb: the folded landscape card under the cover shows the song as infoTitle in the tests | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.5.0-b553-51724404.apk) |

## 0.3

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.3.2 `1dp5eu` | 551 | 12-03 00:10 | `a48c2d7f` | A1: turn on R8 for release builds, keeping all app code as written (only unused library code is dropped) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.2-1dp5eu-b551-a48c2d7f.apk) |

## 0.4

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.4.0 | 550 | 12-03 00:11 | `addfdb08` | U1-fb: test shots of the landscape lyrics at 4:6 and 5:5 for the user's pick | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.0-b550-addfdb08.apk) |
| 0.4.0 | 549 | 12-03 00:02 | `856653cd` | P1: record the Prism 9.5 A1 port in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.0-b549-856653cd.apk) |
| 0.4.0 `xepb2r` | 548 | 12-02 23:59 | `100eab54` | U1-motion: a let-go split divider glides to its stop on a spring; a flick between stops goes to the next one | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.0-xepb2r-b548-100eab54.apk) |

## 0.3

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.3.1 | 547 | 12-02 23:48 | `b96eb6c6` | U1-fb: plateau not under the mirror blur, blurred cover behind phone lyrics, wide plateau ground, landscape plateau reversed | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.1-b547-b96eb6c6.apk) |
| 0.3.0 | 546 | 12-02 23:34 | `b5d95b13` | U1-fb: the player's ⋮ menu has Extended cover (make again / mirrors) while the cover is drawn extended | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.0-b546-b5d95b13.apk) |

## 0.2

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.2.0 | 544 | 12-02 23:22 | `fbd8584d` | F1: record the Wrapped card in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.2.0-b544-fbd8584d.apk) |

## 0.1

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.1.3 | 542 | 12-02 23:11 | `bd7041c0` | U1-fb: the quality line shows whenever play does on the wide card; lyrics page test waits LYRICS_HIDE_MS (3.5 s) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.3-b542-bd7041c0.apk) |
| 0.1.2 | 541 | 12-02 23:01 | `5faa1c4e` | U1-fb: tablet: opening the split leaves the bottom bar in place (tab width from the whole window, only the right end comes in where it must) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.2-b541-5faa1c4e.apk) |
| 0.1.1 | 540 | 12-02 22:48 | `5e60ff96` | U1-fb: version moves one step per build (feature: minor, fixes: patch, no app change: same) from the last listed build; builds 535-538 ignored | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.1-b540-5e60ff96.apk) |
| 0.1.10 | 539 | 12-02 22:38 | `886f4ed0` | U1-fb: wide strip: the output icon nearer the end and its name into the icon's padding, so the device name shows whole; the playlist's title is never cut for it | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.10-b539-886f4ed0.apk) |
| 0.1.9 | 538 | 12-02 22:34 | `5588bbe3` | U1-fb: drop a Python cache file committed by mistake | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.9-b538-5588bbe3.apk) |
| 0.1.0 | 537 | 12-02 22:27 | `d06eab01` | U1-fb: drop a Python cache file committed by mistake | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.0-b537-d06eab01.apk) |
| 0.1.0 | 536 | 12-02 22:22 | `9c95cd7f` | U1-fb: drop a Python cache file committed by mistake | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.0-b536-9c95cd7f.apk) |
| 0.1.0 | 535 | 12-02 22:22 | `906ef799` | U1-fb: version names MAJOR.MINOR.PATCH from 0.1.0 (a feature raises the minor, a fix the patch); the build number is only the versionCode; APK files siren-<ver>-b<build>-<sha>.apk | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.0-b535-906ef799.apk) |

## 이전 이름 0.9 — 영상 자막·블로그 가사, 분할 화면 다듬기, 버전 관리

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.9.283 | 534 | 12-02 22:17 | `53f3137` | U1-fb: experimental setting to extend every album cover, big lettering too (off by default) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.283-53f3137.apk) |
| 0.9.282 `l4tmo2` | 533 | 12-02 22:08 | `2ecd988` | L1-H: credit lines are never the sung line | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.282-l4tmo2-2ecd988.apk) |
| 0.9.281 | 532 | 12-02 22:07 | `5d62404` | U1-fb: tests: the album search fallback check waits for the IO thread in real time before judging | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.281-5d62404.apk) |
| 0.9.280 | 531 | 12-02 22:04 | `c3e865e` | U1-fb: a held cover rises a little before it turns over | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.280-c3e865e.apk) |
| 0.9.279 | 530 | 12-02 22:02 | `d5e32ac` | U1-fb: tests: the sweep raises the queue as its button does and says why the quality line is missing; 3.5 s lyrics wait; 4:6 and landSwap expectations | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.279-d5e32ac.apk) |
| 0.9.278 | 529 | 12-02 21:58 | `91fe575` | U1-fb: an extended cover already on disk is read on its own thread, not queued behind fills being made | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.278-91fe575.apk) |
| 0.9.277 | 528 | 12-02 21:57 | `c6ea517` | U1-fb: CI job comparing cover extension models on the same covers | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.277-c6ea517.apk) |
| 0.9.276 | 527 | 12-02 21:56 | `e65a12f` | U1-fb: cover extension for every picture cover except big lettering; liked-song covers extended ahead only while charging | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.276-e65a12f.apk) |
| 0.9.275 `l4tmo2` | 526 | 12-02 21:54 | `7895691` | L1-H: NetEase first in the built-in synced-lyrics order | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.275-l4tmo2-7895691.apk) |
| 0.9.274 | 525 | 12-02 21:51 | `91a1d78` | U1-fb: the plateau's blur takes in what is past the card's sides (no light bands at its edges) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.274-91a1d78.apk) |
| 0.9.271 | 522 | 12-02 21:46 | `2b19fbc` | M4: the tour points testers to Send feedback as well as the self test | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.271-2b19fbc.apk) |
| 0.9.270 | 521 | 12-02 21:44 | `fc0083c` | U1-fb: the wide window's lyrics side is the blurred cover with no veil, as on the phone | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.270-fc0083c.apk) |
| 0.9.269 | 520 | 12-02 21:40 | `546c62f` | U1-fb: the wide window's lyrics side is the blurred cover with no veil, as on the phone | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.269-546c62f.apk) |
| 0.9.268 | 519 | 12-02 21:40 | `c579609` | U1-fb: the panel sweep in three tests, from the mini player, song info as the swipe opens it; 4 GB test heap | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.268-c579609.apk) |
| 0.9.267 | 518 | 12-02 21:38 | `6fc17dd` | U1-fb: the lyrics page hides its controls after 3.5 s without a touch | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.267-6fc17dd.apk) |
| 0.9.266 | 517 | 12-02 21:37 | `efd30a7` | U1-fb: the lyric preview's translation takes up to two rows (four in all) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.266-efd30a7.apk) |
| 0.9.265 | 516 | 12-02 21:30 | `df692c8` | U1-fb: shuffle/repeat: faint grey and slashed when off, white and larger when on, repeat one's 1 in the accent; ＋ centred on the title's capitals | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.265-df692c8.apk) |
| 0.9.264 | 515 | 12-02 21:29 | `e955598` | U1-fb: lyrics unfold/fold: no lines over the travelling line, the copy fades in the first half, no double sung line | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.264-e955598.apk) |
| 0.9.263 | 514 | 12-02 21:27 | `a6fad35` | U1-fb: the lyric preview a step larger, 22sp (then 20, 18) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.263-a6fad35.apk) |
| 0.9.262 `l4tmo2` | 513 | 12-02 21:23 | `4b324ec` | L1-H: provider names follow the new order (Bugs under the web search); Bugs' lines go on synced lyrics as a page's do | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.262-l4tmo2-4b324ec.apk) |
| 0.9.260 | 511 | 12-02 21:21 | `f0549fd` | U1-fb: the status bar's soft layer is a true blur; tests follow the 4:6 landscape and the 1:4 top | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.260-f0549fd.apk) |
| 0.9.259 `ix3nug` | 510 | 12-02 21:22 | `d0807a2` | ST: Settings > Send feedback: testers write what went wrong, add screenshots and send it to a GitHub issue through the relay | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.259-ix3nug-d0807a2.apk) |
| 0.9.258 | 509 | 12-02 21:19 | `706adcc` | U1-fb: phone on its side: quality line comes back after the card unfolds, cutout clearance, folded card as tall as the strip | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.258-706adcc.apk) |
| 0.9.257 | 508 | 12-02 21:19 | `1209f8e` | U1-fb: a sweep opens lyrics, Sing, queue and song info on every screen, upright and on its side | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.257-1209f8e.apk) |
| 0.9.256 | 507 | 12-02 21:17 | `638ed73` | U1-fb: a sweep opens lyrics, Sing, queue and song info on every screen, upright and on its side | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.256-638ed73.apk) |
| 0.9.255 | 506 | 12-02 21:17 | `e483251` | U1: Explore album wash as bold as Samsung Music's background, text kept readable | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.255-e483251.apk) |
| 0.9.254 | 505 | 12-02 21:08 | `253953a` | F1: record the web API gaps work in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.254-253953a.apk) |
| 0.9.253 `l4tmo2` | 504 | 12-02 21:07 | `dadf5de` | L1-H: a Japanese artist Spotify names in romaji is searched and recognised on Korean pages by the name in Hangul | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.253-l4tmo2-dadf5de.apk) |
| 0.9.252 | 503 | 12-02 21:02 | `4608504` | U1-fb: the phone lyrics page's header sits 12dp under the status bar | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.252-4608504.apk) |
| 0.9.251 | 502 | 12-02 21:02 | `5773cff` | U1-fb: tests follow the landscape 4:6 split and the card under the cover; the cover's top room counts down to the card's final place | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.251-5773cff.apk) |
| 0.9.250 `l4tmo2` | 501 | 12-02 21:02 | `3418375` | L1-H: Bugs lyrics asked after the web search; synced lyrics with Korean lines in the originals' places are the last choice | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.250-l4tmo2-3418375.apk) |
| 0.9.249 | 500 | 12-02 20:58 | `b1f61d0` | U1-fb: fix the build: the top mirror's soft copy has its own field names | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.249-b1f61d0.apk) |
| 0.9.242 | 493 | 12-02 20:42 | `a207b10` | U1-fb: a song change no longer waits for a top mirror strip that is not drawn any more | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.242-a207b10.apk) |
| 0.9.241 | 492 | 12-02 20:41 | `abedc18` | U1-fb: the quality text's colour setting is a calm shimmer in the album's hue, not the bright rainbow | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.241-abedc18.apk) |
| 0.9.240 | 491 | 12-02 20:41 | `981bb4c` | U1-fb: on its side the card's progress bar and transport go with the card; a phone on its side keeps the card on the right at the preview | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.240-981bb4c.apk) |
| 0.9.239 | 490 | 12-02 20:38 | `baa10ca` | U1-fb: on its side the card's progress bar and transport go with the card; a phone on its side keeps the card on the right at the preview | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.239-baa10ca.apk) |
| 0.9.238 | 489 | 12-02 20:36 | `541bb55` | U1-fb: above the cover the mirror is the cover turned over, sharp up to the top, as Cider draws it | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.238-541bb55.apk) |
| 0.9.236 | 487 | 12-02 20:30 | `1b5f17b` | U1-fb: the phone player's bottom strip floats as far inside the sides as the plateau | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.236-1b5f17b.apk) |
| 0.9.235 | 486 | 12-02 20:28 | `f6fc4d5` | U1-fb: on the phone lyrics page the more button lines up with the small cover | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.235-f6fc4d5.apk) |
| 0.9.234 | 485 | 12-02 20:21 | `cb4c230` | U1-fb: Make again in the extended covers list makes the cover again now, keeping the old one until then | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.234-cb4c230.apk) |
| 0.9.233 | 484 | 12-02 20:18 | `c5ea11d` | U1-fb: fix the build: the side panel check in the stage layout uses isSide() | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.233-c5ea11d.apk) |
| 0.9.218 | 469 | 12-02 19:48 | `d491148` | U1-fb: with the still split the bottom bar takes its new place at once, no shrinking | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.218-d491148.apk) |
| 0.9.217 | 468 | 12-02 19:46 | `032d18a` | U1-fb: the song info pane starts under the ⋮ instead of under it | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.217-032d18a.apk) |
| 0.9.216 `l4tmo2` | 467 | 12-02 19:37 | `184319f` | F1: liked songs without synced lyrics or an exact translation are listed (Settings > Storage, end-of-run summary) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.216-l4tmo2-184319f.apk) |
| 0.9.215 | 466 | 12-02 19:45 | `ca4e53a` | U1-fb: while the stage moves inline builds keep the last mirror too | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.215-ca4e53a.apk) |
| 0.9.214 `l4tmo2` | 465 | 12-02 19:32 | `8498b30` | F1: liked-song preparation shows how far it is (percent, current song, a notification) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.214-l4tmo2-8498b30.apk) |
| 0.9.213 | 464 | 12-02 19:44 | `4fd206b` | U1-fb: the music bar's progress fill runs under its text and buttons, which keep one colour | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.213-4fd206b.apk) |
| 0.9.212 | 463 | 12-02 19:41 | `fd6c471` | U1-fb: on its side the cover's melt past its edge is half as wide and soft, no mirrored letter pieces | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.212-fd6c471.apk) |
| 0.9.211 | 462 | 12-02 19:39 | `7b33c8d` | U1-fb: tests follow the short screen's cover running up under the status bar | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.211-7b33c8d.apk) |
| 0.9.210 `l4tmo2` | 461 | 12-02 19:28 | `ef9c7bf` | L1-H: lyrics picked by hand keep the synced lyrics and the filled lines apart | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.210-l4tmo2-ef9c7bf.apk) |
| 0.9.209 | 460 | 12-02 19:38 | `6c4c952` | U1-fb: the quality line shows the song's BPM next to its codec and no Bluetooth codec | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.209-6c4c952.apk) |
| 0.9.208 | 459 | 12-02 19:36 | `11651a6` | U1-fb: the folded card hides the times and the quality line too | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.208-11651a6.apk) |
| 0.9.207 | 458 | 12-02 19:33 | `34d4de1` | U1-fb: the side panel's seam check skips a cover edge under the plateau | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.207-34d4de1.apk) |
| 0.9.206 | 457 | 12-02 19:31 | `bc056f6` | U1-fb: on its side the card in the right column is the folded one, the column's width, the strip under it | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.206-bc056f6.apk) |
| 0.9.205 | 456 | 12-02 19:30 | `0c6cfd7` | U1-fb: hold the card-stays-left layout until the pick is confirmed | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.205-0c6cfd7.apk) |
| 0.9.204 | 455 | 12-02 19:24 | `b0861c7` | U1-fb: every screen on its side splits cover 4 : 6 by default, the Tab too | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.204-b0861c7.apk) |
| 0.9.203 | 454 | 12-02 19:24 | `80e0d12` | U1-fb: on its side the card stays under the cover with the strip under it | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.203-80e0d12.apk) |
| 0.9.202 | 453 | 12-02 19:23 | `9e3f6df` | U1-fb: the music bar test checks the bar-wide progress tint | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.202-9e3f6df.apk) |
| 0.9.201 | 452 | 12-02 19:19 | `bf498b0` | U1-fb: the side panel opens and closes over pages laid out once, no per-frame squeeze | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.201-bf498b0.apk) |
| 0.9.200 | 451 | 12-02 19:19 | `0b737a2` | U1-fb: a lighter veil behind the lyrics; brighter next lines and a soft text shadow keep them readable | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.200-0b737a2.apk) |
| 0.9.199 | 450 | 12-02 19:16 | `1b3dc1f` | U1-fb: the cross-fade check says which wait holds it | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.199-1b3dc1f.apk) |
| 0.9.198 | 449 | 12-02 19:14 | `15d7ba0` | U1-fb: the cross-fade check says which wait holds it | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.198-15d7ba0.apk) |
| 0.9.197 | 448 | 12-02 19:12 | `9b8e8c5` | U1-fb: the cross-fade check says which wait holds it | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.197-9b8e8c5.apk) |
| 0.9.196 | 447 | 12-02 19:12 | `32bc055` | U1-fb: no mirror builds while the stage moves; side mirrors keep their last strips | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.196-32bc055.apk) |
| 0.9.195 | 446 | 12-02 19:07 | `8c6ac3e` | U1-fb: the top-seam check names the views over the seam | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.195-8c6ac3e.apk) |
| 0.9.194 | 445 | 12-02 19:06 | `d6f7c49` | U1-fb: the right-column strip check follows the card-wide strip on its side | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.194-d6f7c49.apk) |
| 0.9.193 | 444 | 12-02 19:05 | `6a46cf7` | U1: pages opened from Explore get the album-colour wash too | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.193-6a46cf7.apk) |
| 0.9.192 | 443 | 12-02 19:04 | `3a2bfc4` | U1-fb: cover screen upright with no room: the cover runs up under the status bar | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.192-3a2bfc4.apk) |
| 0.9.191 | 442 | 12-02 19:02 | `c217c61` | U1-fb: frames of every split move for review (shots only) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.191-c217c61.apk) |
| 0.9.190 | 441 | 12-02 18:59 | `f2d1c19` | U1-fb: dragging the split band far toward the pages opens the player full window | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.190-f2d1c19.apk) |
| 0.9.189 | 440 | 12-02 18:57 | `6ef6dcf` | U1-fb: the plateau's ground is the open lyrics' background | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.189-6ef6dcf.apk) |
| 0.9.188 | 439 | 12-02 18:56 | `13b5adb` | U1-fb: on a short wide window the lyrics' Aa / Sing sit on the row of the top ⋮ | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.188-13b5adb.apk) |
| 0.9.187 | 438 | 12-02 18:54 | `60eb27e` | U1-fb: in a split the song info opens only from a swipe on the cover, card or strip | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.187-60eb27e.apk) |
| 0.9.186 | 437 | 12-02 18:53 | `7211d25` | U1-fb: the song info pane stops above the now-playing strip | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.186-7211d25.apk) |
| 0.9.185 `daswm8` | 436 | 12-02 18:49 | `31360f0` | U1-fb: web player first only when it is up and knows the query; nameless list answers are not taken or reused (blank Home cards) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.185-daswm8-31360f0.apk) |
| 0.9.184 `l4tmo2` | 435 | 12-02 18:49 | `59ef62d` | L1-H: song tempo (BPM), borrowed lyrics start at half the extra length and spaced by tempo | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.184-l4tmo2-59ef62d.apk) |
| 0.9.183 | 434 | 12-02 18:48 | `7d529fe` | U1-fb: the music bar's progress fills the whole bar instead of a hairline | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.183-7d529fe.apk) |
| 0.9.182 | 433 | 12-02 18:47 | `8af2c09` | U1-fb: Fold on its side splits cover 4 : 6 by default; the card title keeps room for the one + only | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.182-8af2c09.apk) |
| 0.9.181 | 432 | 12-02 18:46 | `dca301c` | U1-fb: badge says SSC with a middle dot; folded controls come back after rotating; lyrics-page ⋮ stays on screen | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.181-dca301c.apk) |
| 0.9.180 | 431 | 12-02 18:44 | `8b5472f` | U1-fb: tablet strip stays put on its side; side-mirror builds skip covers no longer kept; lyrics-page tap test on next | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.180-8b5472f.apk) |
| 0.9.179 | 430 | 12-02 18:00 | `019a70b` | U1: background effect draws blur and glows as one small picture, tint undithered (mirror melt grain) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.179-019a70b.apk) |
| 0.9.178 | 429 | 12-02 17:59 | `7f12b20` | U1-fb: phone card: title 72dp over the bar so its touch area clears the artist | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.178-7f12b20.apk) |
| 0.9.177 | 428 | 12-02 17:58 | `f509f44` | U1-fb: folded card's controls gather inside it as they fade (stay in the window) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.177-f509f44.apk) |
| 0.9.176 | 427 | 12-02 17:55 | `f8505ef` | U1-fb: phone lyrics page: header higher, Aa / Sing lower, a line more of lyrics | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.176-f8505ef.apk) |
| 0.9.175 | 426 | 12-02 17:51 | `6035d0f` | U1-fb: on its side the strip is the card's width and keeps it when a pane opens | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.175-6035d0f.apk) |
| 0.9.174 | 425 | 12-02 17:47 | `ddcdaec` | U1-fb: lyrics-page test: no shuffle / repeat / + there, the header's … takes the tap | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.174-ddcdaec.apk) |
| 0.9.173 | 424 | 12-02 17:39 | `817fd06` | U1-fb: tablet tests follow the card spanning the melt / reaching over the cover on its side | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.173-817fd06.apk) |
| 0.9.172 | 423 | 12-02 17:39 | `acfd4f9` | U1-fb: thinner phone card (rows closer above and below the bar) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.172-acfd4f9.apk) |
| 0.9.171 | 422 | 12-02 17:38 | `148f472` | U1-fb: thinner wide card; folded, the card shows the song alone (Cider-like) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.171-148f472.apk) |
| 0.9.170 | 421 | 12-02 17:31 | `9658e51` | U1-fb: full-screen side mirrors are the cover's own columns, blurred outward | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.170-9658e51.apk) |
| 0.9.169 | 420 | 12-02 17:29 | `108919d` | U1-fb: the lyrics page hides + / shuffle / repeat (previous, play, next stay) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.169-108919d.apk) |
| 0.9.168 | 419 | 12-02 17:22 | `9fcbfb8` | U1-fb: the melt counts for the card on its side only; the strip and live lines stay in the right column | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.168-9fcbfb8.apk) |
| 0.9.167 | 418 | 12-02 17:10 | `adafbbc` | U1-fb: side-panel test follows the Spotify-style button layout (shuffle shown) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.167-adafbbc.apk) |
| 0.9.166 | 417 | 12-02 17:07 | `cd61bf6` | U1-fb: the lyrics' rows stay past the melt when the right-column card reaches over it | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.166-cd61bf6.apk) |
| 0.9.165 | 416 | 12-02 17:05 | `6fa143f` | U1-fb: the lyrics' rows stay past the melt when the right-column card reaches over it | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.165-6fa143f.apk) |
| 0.9.164 | 415 | 12-02 17:04 | `ef36daf` | U1-bg: a little margin in the wide black lyrics veil (vivid cover's next lines were 2.93:1) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.164-ef36daf.apk) |
| 0.9.163 | 414 | 12-02 17:02 | `8938f9f` | U1-fb: the card under the cover spans the cover as seen, its melt included | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.163-8938f9f.apk) |
| 0.9.162 | 413 | 12-02 16:59 | `846cc67` | U1-fb: full-screen Fold: no card fold, right-column card keeps the cover's width, row mirror below, lyrics over the album blur | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.162-846cc67.apk) |
| 0.9.161 | 412 | 12-02 16:54 | `4a48c19` | U1-fb: + likes and adds in the app only (no Spotify call); tests follow the button move | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.161-4a48c19.apk) |
| 0.9.160 `daswm8` | 411 | 12-02 16:53 | `e8ee7fb` | U1-fb: Web API kept for what only it does: web player first for browsing, longer library caches, a daily browsing budget, the Spotify app's media session for state and remote | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.160-daswm8-e8ee7fb.apk) |
| 0.9.159 | 410 | 12-02 16:52 | `418bed8` | U1-fb: a like during Spotify's request limit is kept and sent later, not taken back | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.159-418bed8.apk) |
| 0.9.158 | 409 | 12-02 16:50 | `510c426` | U1-fb: tests follow the Spotify-style plateau buttons; a little more blur at the mirror's end | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.158-510c426.apk) |
| 0.9.157 | 408 | 12-02 16:39 | `425fedc` | U1-fb: tests follow the Spotify-style plateau buttons; a little more blur at the mirror's end | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.157-425fedc.apk) |
| 0.9.156 | 407 | 12-02 16:35 | `53da4cc` | U1-fb: tests follow the Spotify-style plateau buttons; a little more blur at the mirror's end | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.156-53da4cc.apk) |
| 0.9.155 `h0752h` | 406 | 12-02 16:34 | `8ef08ac` | U1-bg: full lyrics veil while a panel is open; cache counters reset with the cache | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.155-h0752h-8ef08ac.apk) |
| 0.9.154 `daswm8` | 405 | 12-02 16:31 | `ba0a486` | U1-fb: Connect device list is asked on a tap even while Spotify's limit holds, shows the last list or says it is the limit | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.154-daswm8-ba0a486.apk) |
| 0.9.153 | 404 | 12-02 16:30 | `de5c0b0` | U1-fb: add, lyric-card lines and lyrics sources open as bottom sheets | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.153-de5c0b0.apk) |
| 0.9.152 | 403 | 12-02 16:25 | `cfbea68` | U1-fb: add, lyric-card lines and lyrics sources open as bottom sheets | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.152-cfbea68.apk) |
| 0.9.151 | 402 | 12-02 16:22 | `5809a4f` | U1-fb: songs', albums' and playlists' action menus are bottom sheets too | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.151-5809a4f.apk) |
| 0.9.150 | 401 | 12-02 16:20 | `9d86fe6` | U1-fb: the player's more menu is a bottom sheet with the song on top | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.150-9d86fe6.apk) |
| 0.9.149 `h0752h` | 400 | 12-02 16:20 | `c62aff8` | U1-bg: record the background effect in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.149-h0752h-c62aff8.apk) |
| 0.9.148 | 399 | 12-02 16:19 | `5f1fe82` | U1-fb: Spotify-style plateau buttons: one + (like and add) where ⋮ was, ⋮ at the top, shuffle and repeat at the transport's ends | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.148-5f1fe82.apk) |
| 0.9.147 | 398 | 12-02 16:19 | `d659ede` | F1: make liked songs' lyrics, mirrors and extended covers ahead (Pregen, JobScheduler, Settings > Storage) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.147-d659ede.apk) |
| 0.9.146 `l4tmo2` | 397 | 12-02 16:16 | `4970306` | L1-H: a lyric video's pronunciation row goes on the pronunciation line | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.146-l4tmo2-4970306.apk) |
| 0.9.145 | 396 | 12-02 16:16 | `740f1a7` | U1-fb: mirror sharp start back to 0.2, strip 160px, no blur hold | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.145-740f1a7.apk) |
| 0.9.144 | 395 | 12-02 16:08 | `78152ee` | U1-fb: mirror sharp start back to 0.2, strip 160px, no blur hold | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.144-78152ee.apk) |
| 0.9.143 `l4tmo2` | 394 | 12-02 16:07 | `c42ce35` | L1-H: a lyric video's reading shows how far it is | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.143-l4tmo2-c42ce35.apk) |
| 0.9.142 | 393 | 12-02 15:58 | `382889f` | U1-fb: menu placement test scrolls without animation | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.142-382889f.apk) |
| 0.9.141 | 392 | 12-02 15:51 | `1035d38` | U1-fb: mirror blur whole by 80% of its length; strip 200px | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.141-1035d38.apk) |
| 0.9.140 | 391 | 12-02 15:48 | `9c04efd` | U1-fb: popup menus follow Android placement, height cap and scrolling; popovers follow the theme | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.140-9c04efd.apk) |
| 0.9.139 | 390 | 12-02 15:42 | `f842a49` | U1-fb: popup menus follow Android placement, height cap and scrolling; popovers follow the theme | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.139-f842a49.apk) |
| 0.9.138 `l4tmo2` | 389 | 12-02 15:39 | `7737123` | L1-H: the lyrics info sheet no longer hides the lyrics while it is open | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.138-l4tmo2-7737123.apk) |
| 0.9.137 | 388 | 12-02 15:38 | `4db8620` | U1-fb: Settings lists the extended person covers, to make again or mirror | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.137-4db8620.apk) |
| 0.9.136 | 387 | 12-02 15:34 | `e3d7990` | U1-fb: Settings lists the extended person covers, to make again or mirror | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.136-e3d7990.apk) |
| 0.9.135 | 386 | 12-02 15:32 | `f5ef806` | U1-fb: Settings shows, downloads and deletes the person-cover model | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.135-f5ef806.apk) |
| 0.9.134 `l4tmo2` | 385 | 12-02 15:31 | `b8837a8` | L1-H: web lyrics misses kept 3 days from a fresh start, and "다시 찾기" in the lyrics info | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.134-l4tmo2-b8837a8.apk) |
| 0.9.133 | 384 | 12-02 15:28 | `08972ab` | U1-fb: mirror continues the cover (no stretch, gentler blur ramp) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.133-08972ab.apk) |
| 0.9.132 | 383 | 12-02 15:28 | `f325261` | U1-fb: plateau folds on a short window on its side (lyrics/queue) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.132-f325261.apk) |
| 0.9.131 | 382 | 12-02 15:25 | `f792821` | U1-fb: plateau folds on a short window on its side (lyrics/queue) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.131-f792821.apk) |
| 0.9.130 | 381 | 12-02 15:24 | `5677a55` | U1-fb: plateau in another column fills a wider column (user option B) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.130-5677a55.apk) |
| 0.9.129 | 380 | 12-02 15:24 | `877d9ca` | U1-fb: the folded bar's first-tab button follows the chosen tabs and the search side | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.129-877d9ca.apk) |
| 0.9.128 `nvyfdr` | 379 | 12-02 15:22 | `f26283b` | U1-fb: the folded bar's first-tab button follows the chosen tabs and the search side | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.128-nvyfdr-f26283b.apk) |
| 0.9.127 | 378 | 12-02 15:21 | `e9033a2` | U1-fb: folded bar: own name for its gap (compile fix) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.127-e9033a2.apk) |
| 0.9.126 `l4tmo2` | 377 | 12-02 15:21 | `81c7c96` | L1-H: a lyric video refused as a file is watched on YouTube's page instead | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.126-l4tmo2-81c7c96.apk) |
| 0.9.123 | 374 | 12-02 15:18 | `1886910` | U1-fb: keep the cover's size on its side for now; tests line the card's bottom up with a right-column strip | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.123-1886910.apk) |
| 0.9.120 | 371 | 12-02 15:11 | `2bc29c2` | L1-H: a Settings > Lyrics switch for reading translations in lyric videos | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.120-2bc29c2.apk) |
| 0.9.119 | 370 | 12-02 15:09 | `07bf817` | U1-fb: stronger plateau wash, strip on one line where it fits, artist page moves into its new layout, card bottom on the strip's | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.119-07bf817.apk) |
| 0.9.118 | 369 | 12-02 15:08 | `d39bfcc` | U1-fb: stronger plateau wash, strip on one line where it fits, artist page moves into its new layout, card bottom on the strip's | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.118-d39bfcc.apk) |
| 0.9.117 `nvyfdr` | 368 | 12-02 15:08 | `202f9ba` | U1-fb: bottom bar editing: choose up to 4 tabs, their order, a local/streaming switch, folding and the search side | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.117-nvyfdr-202f9ba.apk) |
| 0.9.116 | 367 | 12-02 15:06 | `12e3e4d` | U1-fb: full-screen cover at most 560dp with mirrors round it, smaller cover on its side, band after the split, shared lyric line rewraps | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.116-12e3e4d.apk) |
| 0.9.115 | 366 | 12-02 15:02 | `f36dc2b` | U1-fb: the plateau floats 8dp inside the cover's edges instead of touching the window's | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.115-f36dc2b.apk) |
| 0.9.114 | 365 | 12-02 15:00 | `06b80e4` | U1-fb: the quality badge names the Bluetooth codec (a guess marked), the web streams' rate, and a rainbow option | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.114-06b80e4.apk) |
| 0.9.113 | 364 | 12-02 14:59 | `3ecc689` | U1-fb: the quality badge names the Bluetooth codec (a guess marked), the web streams' rate, and a rainbow option | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.113-3ecc689.apk) |
| 0.9.112 | 363 | 12-02 14:54 | `19dc5b2` | U1-fb: the phone's bottom bar folds while scrolling down: tabs into a search button, the music bar down beside it | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.112-19dc5b2.apk) |
| 0.9.111 `l4tmo2` | 362 | 12-02 14:47 | `c9b7c15` | L1-H: settings backup can carry the lyrics data | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.111-l4tmo2-c9b7c15.apk) |
| 0.9.110 | 361 | 12-02 14:45 | `d97c7ac` | U1-fb: the bottom bar test resizes the window keeping its other qualifiers | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.110-d97c7ac.apk) |
| 0.9.109 `l4tmo2` | 360 | 12-02 14:39 | `744f078` | L1-H: lyrics sources in two groups (synced lyrics, then fill-ins), Musixmatch removed | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.109-l4tmo2-744f078.apk) |
| 0.9.108 | 359 | 12-02 14:38 | `b81916a` | U1-fb: the mirror under the cover melts out only at a side with a gutter beside the cover | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.108-b81916a.apk) |
| 0.9.107 | 358 | 12-02 14:32 | `863e021` | U1-fb: pages pad again for the bottom bar when its size changes, and never less than the bar covers | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.107-863e021.apk) |
| 0.9.106 | 357 | 12-02 14:23 | `a3cf9c2` | U1-selftest: check the "Playing from" strip with lyrics or the queue open against the preview's | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.106-a3cf9c2.apk) |
| 0.9.105 | 356 | 12-02 14:23 | `fbcc55b` | U1-fb: the self test's layout report carries the strip, the preview's strip and the half | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.105-fbcc55b.apk) |
| 0.9.104 | 355 | 12-02 14:23 | `2fbd471` | U1-selftest: the wide one-column full screen's plateau is checked as at most 560dp and centred under the cover | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.104-2fbd471.apk) |
| 0.9.103 | 354 | 12-02 14:21 | `f8683dc` | U1-fb: the wide one-column full screen keeps the cover across the window and the card at most 560dp | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.103-f8683dc.apk) |
| 0.9.102 | 353 | 12-02 14:20 | `b4e2a40` | U1-fb: a whole-window preview strip goes to the right column when a pane opens; matrix pictures carry the mirrors | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.102-b4e2a40.apk) |
| 0.9.101 | 352 | 12-02 14:13 | `9f240a3` | U1-fb: the 1280x600 melt check looks above the card | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.101-9f240a3.apk) |
| 0.9.100 | 351 | 12-02 14:12 | `3373902` | U1-fb: the 1280x600 melt check looks above the card | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.100-3373902.apk) |
| 0.9.99 | 350 | 12-02 14:07 | `0c449bf` | ST: every screenshot in the report page and issue starts with its file name | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.99-0c449bf.apk) |
| 0.9.98 | 349 | 12-02 14:06 | `81cb0f4` | ST: every screenshot in the report page and issue starts with its file name | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.98-81cb0f4.apk) |
| 0.9.97 | 348 | 12-02 14:04 | `4d151aa` | U1-selftest: progress note for the per-ratio device checks | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.97-4d151aa.apk) |
| 0.9.96 | 347 | 12-02 14:04 | `e443328` | U1-selftest: the device run goes through the same states as the CI's screen-ratio pictures, plus Android split screen | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.96-e443328.apk) |
| 0.9.95 | 346 | 12-02 14:02 | `6f332ce` | ST: each report folder gets a README page with the summary, the FAIL/WARN rows and every screenshot under the check that took it; the issue shows them too | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.95-6f332ce.apk) |
| 0.9.94 `daswm8` | 345 | 12-02 14:00 | `23373fd` | U1-fb: while Spotify waits, read playlists (and, signed in to the web player, the library) from the web player | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.94-daswm8-23373fd.apk) |
| 0.9.93 | 344 | 12-02 13:57 | `3f6ad22` | U1-fb: numbered pictures of every device window and player state for the user's review | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.93-3f6ad22.apk) |
| 0.9.92 | 343 | 12-02 13:55 | `b08e19c` | U1-fb: a tall upright inner screen has the phone's full-screen player again, lyrics across the width | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.92-b08e19c.apk) |
| 0.9.91 `l4tmo2` | 342 | 12-02 13:52 | `e5d9ee4` | L1-H: a song without lyrics shows "link lyrics by hand" under the notice | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.91-l4tmo2-e5d9ee4.apk) |
| 0.9.90 `daswm8` | 341 | 12-02 13:52 | `21a6681` | U1-fb: clear the removed extra developer apps' saved settings once | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.90-daswm8-21a6681.apk) |
| 0.9.89 `l4tmo2` | 340 | 12-02 13:51 | `f218c2d` | L1-H: Google's hidden search drawn in the app window, Bing reads more result shapes, YouTube caption failures explained, paste a link (YouTube too) in manual linking | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.89-l4tmo2-f218c2d.apk) |
| 0.9.88 | 339 | 12-02 13:46 | `da31a21` | U1-fb: the card's title starts from the big title's place and goes with the card; wide covers cross-fade in place | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.88-da31a21.apk) |
| 0.9.87 | 338 | 12-02 13:45 | `064e74c` | U1-selftest: measure the cover against its own column in two columns; the lyrics header thumbnail is not a shrunken cover | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.87-064e74c.apk) |
| 0.9.86 | 337 | 12-02 13:44 | `d7f2441` | U1-fb: split keeps the tabs in place and the music bar fills the row; tablet 4:6; a tall inner screen keeps the full-window player, only the split goes | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.86-d7f2441.apk) |
| 0.9.85 | 336 | 12-02 12:16 | `2d2eb12` | U1-fb: only a tall upright inner screen (Fold8-like, 1.25 to 1.45) drops the split; the Fold6 keeps it | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.85-2d2eb12.apk) |
| 0.9.84 | 335 | 12-02 12:14 | `de1d0b3` | U1-fb: tests look at the mirror only where the card does not cover it; the sharp start's period ripple | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.84-de1d0b3.apk) |
| 0.9.83 | 334 | 12-02 12:02 | `26594cd` | ST: the send row shows the relay's budget or credit notice; record the alerts in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.83-26594cd.apk) |
| 0.9.82 | 333 | 12-02 11:59 | `74800c8` | U1-fb: landscape lyrics plateau is the cover's width; tests follow the header that stays, the cover under the card and the fold-upright rule | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.82-74800c8.apk) |
| 0.9.81 | 332 | 12-02 11:55 | `feb42b9` | ST: the relay's end-to-end marker counts every pushed commit, not only the merge on top [relay-e2e] | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.81-feb42b9.apk) |
| 0.9.80 | 331 | 12-02 11:53 | `9143a2f` | ST: the relay's end-to-end marker counts every pushed commit, not only the merge on top [relay-e2e] | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.80-9143a2f.apk) |
| 0.9.79 | 330 | 12-02 11:50 | `e0f7dc3` | ST: the relay's end-to-end marker counts every pushed commit, not only the merge on top [relay-e2e] | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.79-e0f7dc3.apk) |
| 0.9.78 | 329 | 12-02 11:50 | `7a25581` | ST: check the live relay after each deploy, end to end on request [relay-e2e]; keep its address out of the log | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.78-7a25581.apk) |
| 0.9.77 | 328 | 12-02 11:50 | `bfd0678` | U1-fb: phone strip as wide as the plateau again (no 12dp inset) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.77-bfd0678.apk) |
| 0.9.76 | 327 | 12-02 11:47 | `507e3d7` | U1-fb: phone plateau spans the cover's (window's) width, no 12dp margins | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.76-507e3d7.apk) |
| 0.9.75 `l4tmo2` | 326 | 12-02 11:46 | `41fb6dd` | L1-H: remove the SimpMusic lyrics provider (its API now answers only its own app) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.75-l4tmo2-41fb6dd.apk) |
| 0.9.74 `l4tmo2` | 325 | 12-02 11:45 | `734833f` | L1-H: fix the self test's web lyrics findings: Daum/Bing asked as Siren, Google reads phone results, Namuwiki article must name the song, YouTube without m.youtube.com | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.74-l4tmo2-734833f.apk) |
| 0.9.73 | 324 | 12-02 11:44 | `1ee9c90` | U1-fb: self test's plateau check is strict again (no 16dp margin exception) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.73-1ee9c90.apk) |
| 0.9.72 | 323 | 12-02 11:43 | `fdc1c83` | ST: the plateau test allows the 16dp margins at the window's edge, as the self test now does | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.72-fdc1c83.apk) |
| 0.9.71 `daswm8` | 322 | 12-02 11:42 | `132b683` | U1-fb: SpotifyApps declares what it throws (Java callers catch ApiError) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.71-daswm8-132b683.apk) |
| 0.9.70 | 321 | 12-02 11:40 | `d2c2753` | U1-fb: lyrics page keeps its header and shows the source line; plateau exactly the cover's width; tests move split checks off the fold-upright size and shoot the Fold6 device sizes | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.70-d2c2753.apk) |
| 0.9.68 | 319 | 12-02 11:32 | `f302207` | ST: the Namuwiki check fails on another song's article; the window-change log is information, the guided steps judge | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.68-f302207.apk) |
| 0.9.67 | 318 | 12-02 11:30 | `eb1d05e` | U1-fb: self test reads the song's quality as the player does, accepts the plateau's 16dp margins at the window's edge; np.bg timed in parts | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.67-eb1d05e.apk) |
| 0.9.66 | 317 | 12-02 11:27 | `58cbc0c` | U1-fb: tests check the cover's corners at its top and no gutters on the 16:10 phone | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.66-58cbc0c.apk) |
| 0.9.65 | 316 | 12-02 11:26 | `adb2da0` | ST: record the self-test relay in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.65-adb2da0.apk) |
| 0.9.64 | 315 | 12-02 11:25 | `210e7da` | U1-fb: drag the music bar up to open the split with the finger; let go, it runs on as a tap's open | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.64-210e7da.apk) |
| 0.9.63 | 314 | 12-02 11:24 | `42896c8` | ST: note the guided rotation and fold steps in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.63-42896c8.apk) |
| 0.9.62 | 313 | 12-02 11:19 | `b05a06a` | U1-fb: lyrics close never stalls or jumps (one-frame wait, glide when the copy fails or is late); unfold slide 12dp so lines do not cross | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.62-b05a06a.apk) |
| 0.9.61 | 312 | 12-02 11:16 | `5f6850b` | U1-fb: unfolded inner screen upright gets the cover screen's player, no split | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.61-5f6850b.apk) |
| 0.9.60 | 311 | 12-02 11:14 | `c5d8d90` | U1-fb: tests follow the no-gutter cover and the faster mirror blur | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.60-c5d8d90.apk) |
| 0.9.59 | 310 | 12-02 11:14 | `631b57f` | U1-fb: short windows cut the bar-to-transport gap first, thinner strip; phone lyrics page lifts … to the header | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.59-631b57f.apk) |
| 0.9.58 | 309 | 12-02 11:12 | `3b4bfa4` | U1-fb: short two-column windows cap the lyric preview rows and close up the card; badge stays on the lyrics page | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.58-3b4bfa4.apk) |
| 0.9.57 | 308 | 12-02 11:11 | `17f65eb` | U1-fb: clearer frost: about half the tint over a 1.5x saturated, lifted blur; wash colours held bright; no moving blur on Android 12/13 | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.57-17f65eb.apk) |
| 0.9.56 | 307 | 12-02 11:10 | `ea1e074` | U1-fb: cover fills the width with no mirror reserve, cover screen and inner upright | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.56-ea1e074.apk) |
| 0.9.55 | 306 | 12-02 11:06 | `602556e` | U1-fb: title stops short of the ⋮ button; tests follow + at the transport row's end | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.55-602556e.apk) |
| 0.9.54 | 305 | 12-02 11:01 | `09486ca` | U1-fb: the now-playing strip follows the light theme; the plateau's cover wash is stronger | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.54-09486ca.apk) |
| 0.9.53 | 304 | 12-02 11:00 | `ac44fdd` | U1-fb: the preview lyric line is left-aligned and a step smaller (20sp) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.53-ac44fdd.apk) |
| 0.9.52 | 303 | 12-02 10:59 | `8313570` | U1-fb: the preview lyric line is left-aligned and a step smaller (20sp) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.52-8313570.apk) |
| 0.9.51 | 302 | 12-02 10:58 | `bebb072` | U1-fb: the phone cover always spans its column (no smaller square between gutters on short screens) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.51-bebb072.apk) |
| 0.9.50 | 301 | 12-02 10:58 | `d049105` | U1-fb: a tall phone's cover sits lower (the share above it follows the free height for the width); mirror frame test measures the mirror without the lyric line | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.50-d049105.apk) |
| 0.9.49 | 300 | 12-02 10:57 | `16f3119` | U1-fb: a tall phone's cover sits lower (the share above it follows the free height for the width); mirror frame test measures the mirror without the lyric line | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.49-16f3119.apk) |
| 0.9.48 | 299 | 12-02 10:54 | `0f833fb` | U1-fb: the strip keeps the preview's place when a pane opens; only the card moves | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.48-0f833fb.apk) |
| 0.9.47 | 298 | 12-02 10:52 | `d4c6451` | U1-fb: the artist page fades through its rebuild when the split opens or closes | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.47-d4c6451.apk) |
| 0.9.46 | 297 | 12-02 10:51 | `a3e6675` | U1-fb: quality badge shows the song's own codec and quality; a fuller sound sheet; add gets its own button, more becomes a vertical ⋮ on the title row | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.46-a3e6675.apk) |
| 0.9.45 | 296 | 12-02 10:51 | `5d6d7d0` | U1-fb: quality badge shows the song's own codec and quality; a fuller sound sheet; add gets its own button, more becomes a vertical ⋮ on the title row | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.45-5d6d7d0.apk) |
| 0.9.44 | 295 | 12-02 10:47 | `ec2ffc8` | U1-fb: search's genre tiles get a tilted cover from the genre's songs (same search as Explore's genre row) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.44-ec2ffc8.apk) |
| 0.9.43 `l4tmo2` | 294 | 12-02 10:47 | `37dac45` | L1-H: per-engine LyricsWeb.probe for the self test, pages named by their site (og:site_name) instead of the address, Lyrics.sourceLine for the line above the lyrics | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.43-l4tmo2-37dac45.apk) |
| 0.9.42 | 293 | 12-02 10:45 | `b9b6ad4` | U1-fb: wide mirrors go on in the cover's edge colour, the side ones melt over a longer run | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.42-b9b6ad4.apk) |
| 0.9.40 | 291 | 12-02 10:40 | `79b43d3` | U1-fb: no grain on any glass (blur, tint and the cover's wash only) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.40-79b43d3.apk) |
| 0.9.39 | 290 | 12-02 10:32 | `5aca89e` | U1-fb: test that the mirror carries a framed cover's edge on (Fold unfolded, preview and lyrics) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.39-5aca89e.apk) |
| 0.9.38 | 289 | 12-02 10:30 | `c76d2b3` | U1-fb: side panel title row keeps clear of the progress bar | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.38-c76d2b3.apk) |
| 0.9.37 | 288 | 12-02 10:30 | `3dfed63` | U1-fb: side panel title row keeps clear of the progress bar | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.37-3dfed63.apk) |
| 0.9.36 | 287 | 12-02 10:22 | `2725cc8` | U1-fb: the plateau follows the theme: light frost with dark controls in the light theme | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.36-2725cc8.apk) |
| 0.9.35 | 286 | 12-02 10:19 | `0c982ff` | U1-fb: in the side panel the lyrics grow within the panel; the pages beside it stay still | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.35-0c982ff.apk) |
| 0.9.34 | 285 | 12-02 10:18 | `0ed1699` | U1: build list says from which build the app shows its milestone version | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.34-0ed1699.apk) |
| 0.9.33 | 284 | 12-02 10:17 | `fae8b01` | U1-fb: the bottom bar keeps its height in search (it dropped from 66 to 58dp) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.33-fae8b01.apk) |
| 0.9.32 | 283 | 12-02 10:17 | `932c5ce` | U1: debug APK versions by milestone (0.<minor>.<patch>, .github/versions.tsv), build list grouped by milestone | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.32-932c5ce.apk) |
| 0.9.31 | 282 | 12-02 10:16 | `b389797` | U1-fb: explore covers keep their size when the player's side panel opens, as home's | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.31-b389797.apk) |
| 0.9.30 | 281 | 12-02 10:14 | `282d68b` | U1-fb: side panel lyrics full screen test ends above the transport too | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.30-282d68b.apk) |
| 0.9.29 | 280 | 12-02 10:14 | `a170ae6` | U1: record the strip change's final shape in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.29-a170ae6.apk) |
| 0.9.28 | 279 | 12-02 10:13 | `e24e2b8` | U1-fb: tablet row's search sits in the tab pill as its last slot, not a circle beside it | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.28-e24e2b8.apk) |
| 0.9.27 | 278 | 12-02 10:10 | `691b7cf` | U1-fb: test that the side panel's cover spans the panel | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.27-691b7cf.apk) |
| 0.9.26 | 277 | 12-02 10:11 | `5fcbb8f` | U1-fb: test that the side panel's cover spans the panel | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.26-5fcbb8f.apk) |
| 0.9.23 | 274 | 12-02 10:08 | `1957d6c` | U1-fb: glass grain is a faint film grain at screen resolution, the blur lifts saturation | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.23-1957d6c.apk) |
| 0.9.22 | 273 | 12-02 10:06 | `d303e2e` | U1-fb: dragging the side panel down widens the pages with the finger; the close runs on from there | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.22-d303e2e.apk) |
| 0.9.21 | 272 | 12-02 10:05 | `ac32cda` | U1: version every debug APK as 0.1.0-dev.<run> and keep a build list on u1-shots | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.21-ac32cda.apk) |
| 0.9.20 | 271 | 12-02 10:05 | `e9d0107` | U1: strip lines scroll only on the cover page; cover screen keeps the 64dp strip | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.20-e9d0107.apk) |
| 0.9.19 | 270 | 12-02 10:04 | `da3c717` | U1-fb: a sung line lets go of its focus over a moment while the next one takes it | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.19-da3c717.apk) |
| 0.9.18 `daswm8` | 269 | 12-02 10:04 | `715e352` | U1-fb: own Client ID per friend (switching signs in again and drops the old app's wait, 5-minute guide), web player as a stand-in for catalog answers while Spotify asks the app to wait | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.18-daswm8-715e352.apk) |
| 0.9.17 | 268 | 12-02 09:59 | `4ca8c37` | U1-fb: album colour wash covers the whole screen behind home and explore, fixed while scrolling, no edge | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.17-4ca8c37.apk) |
| 0.9.16 | 267 | 12-02 09:58 | `6456b72` | U1-fb: in the split, back goes back in the explorer before closing the player | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.16-6456b72.apk) |
| 0.9.15 | 266 | 12-02 09:56 | `f3f48f4` | U1: the taller strip grows into the room under the transport | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.15-f3f48f4.apk) |
| 0.9.14 | 265 | 12-02 09:56 | `e46f110` | L1-H: lyrics info names the web page's site (blog id) instead of "Web", in the short list too; its line opens the page | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.14-e46f110.apk) |
| 0.9.13 | 264 | 12-02 09:55 | `1cae31a` | U1-fb: SongInfoPanel compiles again (idOf's doc and @JvmStatic back on idOf) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.13-1cae31a.apk) |
| 0.9.8 | 259 | 12-02 09:48 | `1ae5951` | U1: phone strip names the output on its top line, lines scroll, strip 72dp | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.8-1ae5951.apk) |
| 0.9.7 | 258 | 12-02 09:37 | `527ce30` | U1-fb: test: catalog TTL checked on top tracks (30 min) and release lists (12 h, since 0c2395f) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.7-527ce30.apk) |
| 0.9.6 | 257 | 12-02 09:27 | `76e31f0` | L1-H: wip: compact lyrics info sheet, Bugs, yure.me folded into the web search | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.6-76e31f0.apk) |
| 0.9.5 | 256 | 12-02 09:22 | `ca751e6` | U1-fb: test: catalog TTL checked on top tracks (30 min) and release lists (12 h, since 0c2395f) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.5-ca751e6.apk) |
| 0.9.4 | 255 | 12-02 09:20 | `14180cd` | L1-H: yure.me lyrics read from the page's Next.js data stream, not its script strings ($L9 and the menu were shown) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.4-14180cd.apk) |
| 0.9.3 | 254 | 12-02 09:19 | `4f13bbe` | U1-fb: home gets the playing album's colour wash, same as Explore (one Settings switch) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.3-4f13bbe.apk) |
| 0.9.2 | 253 | 12-02 09:18 | `c921001` | U1-fb: home gets the playing album's colour wash, same as Explore (one Settings switch) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.2-c921001.apk) |
| 0.9.1 | 252 | 12-02 09:15 | `fdedf56` | L1-H: Korean lines burned into a fan lyric video, read on the phone (PaddleOCR via ONNX Runtime) and put on synced lyrics by time | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.1-fdedf56.apk) |

## 이전 이름 0.8 — D 빌드 중단, 유리 카드·반사 상시, 거울 배경

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.8.52 | 251 | 12-02 09:12 | `0c2395f` | U1-fb: artist discography starts from albums already saved (no requests), release lists kept two weeks, no raw quota text, retry keeps Spotify's wait | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.52-0c2395f.apk) |
| 0.8.51 | 250 | 12-02 08:55 | `2a6ab1a` | U1-fb: test: the kept tablet row beside a wide panel is checked clear of it, as assertBottomRowBesidePanel | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.51-2a6ab1a.apk) |
| 0.8.50 | 249 | 12-02 08:48 | `1759757` | U1-fb: the side panel opening resizes explore's covers in place instead of building the rows again; tablet row test follows the kept tablet row | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.50-1759757.apk) |
| 0.8.49 | 248 | 12-02 02:16 | `115dd8c` | U1-fb: test: singles are looked for in the merged discography rail | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.49-115dd8c.apk) |
| 0.8.48 | 247 | 12-02 02:15 | `a1d1578` | U1-fb: the moving split is back: pages narrow and widen with the panel, tiles glide; every page rebuilt at the start | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.48-a1d1578.apk) |
| 0.8.47 | 246 | 12-02 02:16 | `cf6d683` | U1-fb: split opening: the pages take their new layout at once; only the area the panel comes over keeps the old still | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.47-cf6d683.apk) |
| 0.8.46 | 245 | 12-02 02:11 | `9f1cb4f` | U1-fb: where the melt runs on past the cover, the cover ends on a whole pixel | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.46-9f1cb4f.apk) |
| 0.8.45 | 244 | 12-02 02:09 | `ab35f61` | U1-fb: a narrow player gives play back some of its new size so like / more keep 8dp | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.45-ab35f61.apk) |
| 0.8.44 | 243 | 12-02 02:08 | `16b4271` | L1-H: &sim; reads as ~ (how lyrics use it) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.44-16b4271.apk) |
| 0.8.43 | 242 | 12-02 02:06 | `72c7537` | U1-fb: the artist's releases are one Discography rail, newest first, with kind chips; a short list is topped up by search | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.43-72c7537.apk) |
| 0.8.42 | 241 | 12-02 02:04 | `83c9fa7` | U1-fb: artist singles and EPs go to their own rail by each release's type; the artist's releases are paged to the end | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.42-83c9fa7.apk) |
| 0.8.41 | 240 | 12-02 02:01 | `acfce38` | U1-fb: the mirror's melt past the cover samples inside its half-covered last column | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.41-acfce38.apk) |
| 0.8.40 | 239 | 12-02 02:00 | `4f6027c` | U1-fb: cover screen lyrics: transport comes down to the foot; bigger phone transport; lyrics actions move from More to the Aa menu | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.40-4f6027c.apk) |
| 0.8.39 | 238 | 12-02 01:59 | `e450804` | L1-H: yure.me translations as a lyrics source (after Namuwiki) and every entity in a source's lines decoded | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.39-e450804.apk) |
| 0.8.38 | 237 | 12-02 01:56 | `3fa494b` | U1-fb: lyric lines end above the foot's Aa / Sing row; translations decode named HTML entities | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.38-3fa494b.apk) |
| 0.8.37 | 236 | 12-02 01:53 | `5a3bf27` | U1-fb: no thin line where the cover meets its mirrored melt on a half that is not a whole pixel | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.37-5a3bf27.apk) |
| 0.8.36 | 235 | 12-02 01:43 | `8ddb88f` | U1-fb: album accent on a dark theme stays at or above 75% brightness after 8-bit rounding (AccentTest: 0.749) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.36-8ddb88f.apk) |
| 0.8.35 | 234 | 12-02 01:40 | `c46c0d9` | U1-fb: split open/close swaps the still for the rebuilt pages in one frame, no black (looked like a reload) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.35-c46c0d9.apk) |
| 0.8.34 | 233 | 12-02 01:36 | `5a84206` | U1-fb: the lyrics buttons test reads them after a frame is drawn | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.34-5a84206.apk) |
| 0.8.33 | 232 | 12-02 01:35 | `3c0399a` | U1-fb: tablet bottom row stays the same size: as tall as the phone's tab bar (66dp, wider tabs) and kept beside the player's side panel instead of turning into the phone bar (user 2026-12-01, "태블릿 모드 하단바 크기변경하지 말고 큰채로 고정") | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.33-3c0399a.apk) |
| 0.8.32 | 231 | 12-02 01:31 | `1b065e8` | U1-fb: tablet music bar fixed at the bottom row's right end | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.32-1b065e8.apk) |
| 0.8.31 | 230 | 12-02 01:29 | `61bebe4` | U1-fb: album accent on a light theme stays at or under 78% brightness after 8-bit rounding (AccentTest failed at 0.7804) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.31-61bebe4.apk) |
| 0.8.30 | 229 | 12-02 01:28 | `cf043e9` | U1-fb: bottom bar follows the One UI 9.5 recording: the selection jumps to the tapped tab in one frame (no fade, no press mark) and the search morph takes 280 ms (user 2026-12-01, "우측 9.5 하단바 참고") | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.30-cf043e9.apk) |
| 0.8.29 | 228 | 12-02 01:27 | `3a33492` | U1-fb: cover screen lyrics: Sing and the lyrics buttons sit in a row just above the kept transport | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.29-3a33492.apk) |
| 0.8.28 | 227 | 12-02 01:22 | `f2b574d` | U1-fb: melt tests look where the melt now ends, past the cover | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.28-f2b574d.apk) |
| 0.8.27 | 226 | 12-02 01:22 | `e22a208` | U1-fb: bottom bar tabs behave like One UI's: a tap switches at once (no lens sliding across the bar) with a short fade, a soft press highlight under the finger, sliding off a tab chooses nothing (user 2026-12-01) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.27-e22a208.apk) |
| 0.8.26 | 225 | 12-02 01:17 | `f7cec16` | U1-fb: tests follow unfold-to-whole-window and the cover screen's kept transport | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.26-f7cec16.apk) |
| 0.8.25 | 224 | 12-02 01:16 | `75770dd` | U1-fb: tests follow unfold-to-whole-window and the cover screen's kept transport | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.25-75770dd.apk) |
| 0.8.24 | 223 | 12-02 01:15 | `5e6f9eb` | U1-fb: no line between settings rows with icons, like One UI; lists without icons keep their lines (user 2026-12-01 picked B) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.24-5e6f9eb.apk) |
| 0.8.23 | 222 | 12-02 01:14 | `f2f9efe` | U1-fb: the cover's melt goes over the lyrics' side; the cover keeps its whole half | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.23-f2f9efe.apk) |
| 0.8.22 | 221 | 12-02 01:14 | `0c54987` | U1-fb: settings icons are One UI's: a full circle in the item's own colour with a white icon (user 2026-12-01 picked B) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.22-0c54987.apk) |
| 0.8.21 | 220 | 12-02 01:11 | `3eb4240` | U1-fb: card transport never closer than the buttons' halves | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.21-3eb4240.apk) |
| 0.8.20 | 219 | 12-02 01:10 | `9ecde1b` | U1-fb: settings rows show their current value under the title in the accent colour, no chevron (One UI; user 2026-12-01 picked B); a slider's number stays at the right | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.20-9ecde1b.apk) |
| 0.8.19 | 218 | 12-02 01:10 | `f4b8067` | L1-H: web search diagnostic line compiles (nullable log) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.19-f4b8067.apk) |
| 0.8.18 | 217 | 12-02 01:07 | `cbd2d0b` | U1-fb: kept transport on the phone-size lyrics page; unfold restore decided by the screen's width | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.18-cbd2d0b.apk) |
| 0.8.17 | 216 | 12-02 01:06 | `343bd23` | U1-fb: the settings switch is One UI's: 32x20dp capsule track, plain 16dp thumb 2dp inside, no ring or shadow (user 2026-12-01, "원ui 실제 토글 사용") | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.17-343bd23.apk) |
| 0.8.15 | 214 | 12-02 01:04 | `3b9fe4d` | U1-fb: CI fixes after the feedback batch: lyrics buttons only with lyrics, compact sheet transport keeps its size, landscape card spacing, unfold restore only after a rotation; tests follow | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.15-3b9fe4d.apk) |
| 0.8.14 | 213 | 12-02 01:05 | `edd2418` | U1-fb: lyrics providers in a list dragged by the handle into the order they are asked, each with its switch (user 2026-12-01) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.14-edd2418.apk) |
| 0.8.12 | 211 | 12-02 00:59 | `ad97686` | U1-fb: the lyrics page's full screen keeps previous / play / next at its foot | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.12-ad97686.apk) |
| 0.8.11 | 210 | 12-02 00:58 | `2c54dd7` | U1-fb: Settings > Content lists every home row with a switch (recap, recently played, today's picks, new music, playlists, heard, liked, saved albums, artists, artists' records, new albums, charts) (user 2026-12-01) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.11-2c54dd7.apk) |
| 0.8.10 | 209 | 12-02 00:57 | `38a4651` | U1-fb: Settings > Content lists every home row with a switch (recap, recently played, today's picks, new music, playlists, heard, liked, saved albums, artists, artists' records, new albums, charts) (user 2026-12-01) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.10-38a4651.apk) |
| 0.8.9 | 208 | 12-02 00:57 | `a9238a5` | U1-fb: unfolding from the cover screen's player keeps the player full window | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.9-a9238a5.apk) |
| 0.8.8 | 207 | 12-02 00:56 | `4efaef3` | U1-fb: accent colour gets Custom (RGB sliders with a swatch and hex code) and Album (follows the playing cover's colour, readable on the theme; grey covers keep the default) (user 2026-12-01) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.8-4efaef3.apk) |
| 0.8.7 | 206 | 12-02 00:56 | `1f764c8` | U1-fb: cover on its side a little smaller; album/artist from the full window open beside the player in the split | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.7-1f764c8.apk) |
| 0.8.6 | 205 | 12-02 00:54 | `33c271c` | U1-fb: quick skips no longer mix one song's title with another's artist; lyrics settings button beside Sing; lyrics-to-queue button beside the cover; bigger transport icons | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.6-33c271c.apk) |
| 0.8.5 | 204 | 12-02 00:55 | `b49e688` | U1-fb: remove the paused cover shrink, the reflection sliders (strength, background blur, song change), bit-perfect USB output and the Hi-Res cover glow (user 2026-12-01: tuning aids and unwanted features); stored values are no longer read; tests follow (the slider-drag rebuild test goes with the slider) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.5-b49e688.apk) |
| 0.8.4 | 203 | 12-02 00:52 | `d003e06` | U1-fb: feedback batch: preview line band removed, song info refills after a rate limit and finds other-source songs, Sing keeps the line in place, flat badge, bigger transport, leaner more menu, sync tuning keeps the menu open | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.4-d003e06.apk) |
| 0.8.3 | 202 | 12-02 00:51 | `50e093b` | U1-fb: glass is always the frosted blur: no transparency or glass effect setting, the tab capsule and the switch thumb no longer swell like liquid glass (user 2026-12-01); the glass note's test goes with the note | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.3-50e093b.apk) |
| 0.8.2 | 201 | 12-02 00:49 | `084bf86` | U1-fb: reflectionIsSmooth looks at a 10dp top band (ratio rule); limits unchanged | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.2-084bf86.apk) |
| 0.8.1 | 200 | 12-02 00:48 | `82e4b93` | D: Siren D is dropped (user 2026-12-01 15:43): Siren keeps only the frosted glass, the Explore album wash and the lyrics test isolation; the One UI switch and the D-only tokens go back out (switch and token tests removed with them) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.1-82e4b93.apk) |

## 이전 이름 0.7 — Apple Music 비공식 연동

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.7.18 | 199 | 12-02 00:47 | `023dca4` | D3: bottom bar and header springs back to Siren's tuned values (the softer M3E springs read as lag on device) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.18-023dca4.apk) |
| 0.7.17 `design` | 198 | 12-02 00:47 | `64ad593` | D3: bottom bar and header springs back to Siren's tuned values (the softer M3E springs read as lag on device) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.17-design-64ad593.apk) |
| 0.7.16 `design` | 197 | 12-02 00:46 | `40bb33c` | D: lyrics line test: no device player left from an earlier test reports position 0 into the test's song (the 22 s player poll read it) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.16-design-40bb33c.apk) |
| 0.7.15 `design` | 196 | 12-02 00:40 | `3494528` | D: lyrics line test: no device player left from an earlier test reports position 0 into the test's song (the 22 s player poll read it) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.15-design-3494528.apk) |
| 0.7.14 | 195 | 12-02 00:34 | `6a03d86` | U1-fb: draw the pre-dithered mirror strips without a second dither | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.14-6a03d86.apk) |
| 0.7.13 `design` | 194 | 12-02 00:31 | `835b863` | D: the reload check also says where the song position went on the way (lyrics off, cache cleared, device player) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.13-design-835b863.apk) |
| 0.7.12 | 193 | 12-02 00:26 | `dbdef65` | U1-fb: blurred backdrop at 128px so the melted mirror's lower part stays smooth | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.12-dbdef65.apk) |
| 0.7.11 `design` | 192 | 12-02 00:22 | `c2570e1` | D: the reload check after a cleared lyrics cache says what the line was read from (position, offset, lines) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.11-design-c2570e1.apk) |
| 0.7.10 | 191 | 12-02 00:19 | `d4905c4` | U1-fb: reflection always on; remove the Automatic/Always/Never choice | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.10-d4905c4.apk) |
| 0.7.9 | 190 | 12-02 00:15 | `7918ddf` | U1-fb: aspect test measures the cover unpaused; diagnostics for reflectionIsSmooth | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.9-7918ddf.apk) |
| 0.7.8 | 189 | 12-02 00:10 | `d5fcf3a` | U1-fb: plateau = cover width on upright inner screens; phone column only from 560dp | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.8-d5fcf3a.apk) |
| 0.7.7 | 188 | 12-02 00:04 | `f3bee29` | U1-fb: plateau = cover width on upright inner screens; phone column only from 560dp | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.7-f3bee29.apk) |
| 0.7.6 | 187 | 12-02 00:02 | `e48a0d1` | L1: a fresh Genius / YouTube translation lookup counts as this run's ask (no second ask overwriting its diagnostic) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.6-e48a0d1.apk) |
| 0.7.5 `design` | 186 | 12-01 23:58 | `589c439` | M2: record the unofficial Apple Music route and its device checklist in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.5-design-589c439.apk) |
| 0.7.4 | 185 | 12-01 23:56 | `7def615` | L1: the retry test's article lists its credits like a song article | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.4-7def615.apk) |
| 0.7.3 | 184 | 12-01 23:52 | `9a247cf` | L1: official YouTube captions as lyrics and translation (after Namuwiki, before Genius) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.3-9a247cf.apk) |
| 0.7.2 | 183 | 12-01 23:51 | `ff02c03` | U1-fb: tall-gutter covers keep the card and controls in the cover's column (plateau width = album width on 4:3 / square inner screens held upright); tests for the side-on melt and the extreme shapes | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.2-ff02c03.apk) |
| 0.7.1 | 182 | 12-01 23:50 | `a514b31` | M2: record the unofficial Apple Music route and its device checklist in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.1-a514b31.apk) |

## 이전 이름 0.6 — 16개 기능 추가: 수면 타이머, 크로스페이드, 스크로블, 팟캐스트 등

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.6.19 `design` | 181 | 12-01 23:48 | `c3e57b4` | U1-fb: shared playlists take whole albums and play the same song from another source; home mixes sources and shows the last home at once | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.6.19-design-c3e57b4.apk) |
| 0.6.18 | 180 | 12-01 23:47 | `e701c24` | L1: Namuwiki's own lines put on the synced times whatever the line breaks; saved lyrics with engine lines ask again | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.6.18-e701c24.apk) |
| 0.6.17 | 179 | 12-01 23:38 | `7cf4638` | U1-fb: shared playlists take whole albums and play the same song from another source; home mixes sources and shows the last home at once | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.6.17-7cf4638.apk) |
| 0.6.16 | 178 | 12-01 23:36 | `3dcc9ac` | U1-fb: LaMa model pinned (revision, SHA-256); tests: glide set mid-way, sharpness over the stretched period, card and strip as one block | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.6.16-3dcc9ac.apk) |
| 0.6.15 `design` | 177 | 12-01 23:34 | `9b4f978` | U1-fb: the local-files source icon is the Siren mark, not Prism's | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.6.15-design-9b4f978.apk) |
| 0.6.14 | 176 | 12-01 23:29 | `4088308` | U1-fb: the local-files source icon is the Siren mark, not Prism's | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.6.14-4088308.apk) |
| 0.6.12 | 174 | 12-01 23:24 | `dae91c3` | U1-fb: APK with the 64-bit ARM native code only (ONNX Runtime made it 150MB) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.6.12-dae91c3.apk) |
| 0.6.8 `design` | 170 | 12-01 22:59 | `1d816a9` | F1: media button receiver so music widgets (KWGT) list Siren as a player | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.6.8-design-1d816a9.apk) |
| 0.6.7 | 169 | 12-01 22:58 | `c37627a` | F1: media button receiver so music widgets (KWGT) list Siren as a player | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.6.7-c37627a.apk) |
| 0.6.6 | 168 | 12-01 22:56 | `5f474d5` | U1-fb: cover fill C: the mirrors melt into the one blurred backdrop; sharp first 4% of the mirror; tests for the removed button discs and the right column | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.6.6-5f474d5.apk) |
| 0.6.5 `design` | 167 | 12-01 22:52 | `e103215` | U1-fb: search says when Spotify asks to wait and searches again after it; other refusals show their code | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.6.5-design-e103215.apk) |
| 0.6.4 | 166 | 12-01 22:50 | `aee9130` | U1-fb: search says when Spotify asks to wait and searches again after it; other refusals show their code | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.6.4-aee9130.apk) |
| 0.6.3 | 165 | 12-01 22:48 | `88cb21d` | U1-fb: search says when Spotify asks to wait and searches again after it; other refusals show their code | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.6.3-88cb21d.apk) |
| 0.6.2 | 164 | 12-01 22:44 | `00b787e` | U1-fb: test: on its side the cover's melt is checked where it ends past the cover, not at the half | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.6.2-00b787e.apk) |
| 0.6.1 | 163 | 12-01 22:42 | `5818655` | F1: save settings to a file and restore them (sign-ins and keys left out) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.6.1-5818655.apk) |

## 이전 이름 0.5 — 사운드 설정 정리, 웹 가사(나무위키) 출처

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.5.15 | 162 | 12-01 22:39 | `b1e7c7a` | U1-fb: no discs behind the transport buttons; PROGRESS for the removed settings | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.5.15-b1e7c7a.apk) |
| 0.5.14 `design` | 161 | 12-01 22:38 | `cd637e4` | U1-fb: no discs behind the transport buttons; PROGRESS for the removed settings | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.5.14-design-cd637e4.apk) |
| 0.5.13 | 160 | 12-01 22:36 | `8a2f043` | U1-fb: no discs behind the transport buttons; PROGRESS for the removed settings | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.5.13-8a2f043.apk) |
| 0.5.12 | 159 | 12-01 22:33 | `e268433` | U1-fb: the glass card (plateau) is always on; its setting is removed | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.5.12-e268433.apk) |
| 0.5.11 | 158 | 12-01 22:33 | `fcebb80` | U1-fb: side mirrors from a 96px blurred copy (no stair steps); the lyrics veil's strength is worked out over its own tint in sRGB | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.5.11-fcebb80.apk) |
| 0.5.10 | 157 | 12-01 22:32 | `9fa0f7a` | L1-H: keep the two NamuMatch helpers module-internal (Kotlin visibility) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.5.10-9fa0f7a.apk) |
| 0.5.7 | 154 | 12-01 22:26 | `8ed02d6` | U1-fb: wide mirrors overlap the cover's edges (no 1px lines), side strips aligned with the flips, soft copy blurred (no stair steps); the lyrics page re-arms its timer after a touch the flip gate took | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.5.7-8ed02d6.apk) |
| 0.5.6 | 153 | 12-01 22:19 | `e079dc2` | L1: Namuwiki lines joined when one synced line holds two or three of them; diagnostic shows the found title first | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.5.6-e079dc2.apk) |
| 0.5.5 | 152 | 12-01 22:15 | `180726a` | U1-fb: wide preview draws one mirror (stage mirrors give way to the v4 ones), its wash averaged | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.5.5-180726a.apk) |
| 0.5.4 | 151 | 12-01 22:09 | `41ee386` | U1-fb: mirrors blur much further (bottom 1.5, top 1.2 of the background blur); disk mirrors keyed by look | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.5.4-41ee386.apk) |
| 0.5.3 `design` | 150 | 12-01 22:08 | `4d83b60` | D: record the Explore album wash in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.5.3-design-4d83b60.apk) |
| 0.5.2 | 149 | 12-01 22:03 | `b7cfdc3` | U1-fb: mirrors blur much further (bottom 1.5, top 1.2 of the background blur); disk mirrors keyed by look | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.5.2-b7cfdc3.apk) |
| 0.5.1 | 148 | 12-01 21:59 | `a55b0a0` | U1-audio: remove the NPU "Bit-Perfect Assist"; badge tap opens the sound settings (EQ, bit-perfect USB, glow, sound page) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.5.1-a55b0a0.apk) |

## 이전 이름 0.4 — 디자인 정렬(D) 시작, 가사 피드백, 플레이어 다듬기

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.4.58 | 147 | 12-01 21:55 | `47df207` | U1-fb: mirrors: shorter sharp start, wide mirrors from a 12px wash; track guard by song id (lyrics reload on open) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.58-47df207.apk) |
| 0.4.57 | 146 | 12-01 21:55 | `f013f71` | L1: fix nullable log appends in LyricsTitle | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.57-f013f71.apk) |
| 0.4.55 | 144 | 12-01 21:47 | `b555879` | U1-fb: mirrors read as colour and light: fast blur from a short sharp edge, stretched rows, quicker fade (phone and wide); shared lyric line track guard; fold-rotated test expects the split player | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.55-b555879.apk) |
| 0.4.54 | 143 | 12-01 21:36 | `d841209` | U1-fb: device feedback batch: v4 side mirrors full height and soft, blurred outside; tinted lyrics veil; card margins; cover-screen strip lower; preview line shadow fades; softer lyric scroll | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.54-d841209.apk) |
| 0.4.53 `design` | 142 | 12-01 21:36 | `94ac6a3` | Merge fix: keep both tests in ScreenChangeTest (conflict markers left by the previous merge) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.53-design-94ac6a3.apk) |
| 0.4.52 | 141 | 12-01 21:32 | `c5e0ed9` | Merge fix: keep both tests in ScreenChangeTest (conflict markers left by the previous merge) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.52-c5e0ed9.apk) |
| 0.4.51 | 140 | 12-01 21:30 | `544a0fc` | Merge fix: keep both tests in ScreenChangeTest (conflict markers left by the previous merge) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.51-544a0fc.apk) |
| 0.4.50 `design` | 139 | 12-01 21:32 | `47695cf` | D3: switch track takes the squircle rule (Ui.shapeR) instead of a capsule | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.50-design-47695cf.apk) |
| 0.4.49 | 138 | 12-01 21:28 | `45fe7d0` | U1-fb: phone and cover screen on their side get the tablet's split player | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.49-45fe7d0.apk) |
| 0.4.48 `design` | 137 | 12-01 21:28 | `b97a8f3` | D: record the squircle decision in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.48-design-b97a8f3.apk) |
| 0.4.47 | 136 | 12-01 21:24 | `9e7da78` | L1: Genius as the web lyrics fallback after Namuwiki (Korean translations, plain lyrics, cached) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.47-9e7da78.apk) |
| 0.4.46 `design` | 135 | 12-01 21:24 | `de10e7d` | U1-fb: right column clears the seam melt; veil whole by the end of the cover's melt; test fixes for cd2317e | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.46-design-de10e7d.apk) |
| 0.4.45 | 134 | 12-01 21:15 | `0fc87de` | U1-fb: right column clears the seam melt; veil whole by the end of the cover's melt; test fixes for cd2317e | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.45-0fc87de.apk) |
| 0.4.44 | 133 | 12-01 21:03 | `cd2317e` | U1-fb: screenshot test of the bottom mirror with a checker cover | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.44-cd2317e.apk) |
| 0.4.43 | 132 | 12-01 21:02 | `7b1ab3c` | U1-fb: the veil behind lyrics/queue ramps in across the seam (no dark smear at the cover's edge) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.43-7b1ab3c.apk) |
| 0.4.42 | 131 | 12-01 20:59 | `b02e1cd` | L1: pronunciation lines only with the Sing button on the lyrics page (off by default) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.42-b02e1cd.apk) |
| 0.4.41 | 130 | 12-01 20:58 | `b6d0df5` | U1-fb: wide split cover always fills the column; landscape edge melt covers the band; tests follow the fixed rules | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.41-b6d0df5.apk) |
| 0.4.40 | 129 | 12-01 20:49 | `93caaa7` | U1-fb: wide strip docks under the card (same width, moves with the fold); panes reach the foot | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.40-93caaa7.apk) |
| 0.4.39 | 128 | 12-01 20:46 | `0b5ff16` | U1-fb: fixed reflection share rule (1:2 phone/split, 1:1 cover/landscape); plateau as wide as the cover; tighter card inset | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.39-0b5ff16.apk) |
| 0.4.38 | 127 | 12-01 20:39 | `aa9b7da` | U1-fb: mirror kept in battery saver; wide cover comes down from the status bar where there is room | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.38-aa9b7da.apk) |
| 0.4.37 | 126 | 12-01 20:36 | `5a06944` | U1-fb: back from the song info swiped up from lyrics/queue returns there; no-lyrics tap check at the end of its test | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.37-5a06944.apk) |
| 0.4.36 | 125 | 12-01 20:33 | `3dffe5e` | U1-fb: the phone strip clears the gesture handle (mandatory system gesture inset) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.36-3dffe5e.apk) |
| 0.4.35 | 124 | 12-01 20:28 | `c196bcd` | U1-fb: the landscape edge melt runs down the mirror too (no hard block); bottom mirror less blurred | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.35-c196bcd.apk) |
| 0.4.34 | 123 | 12-01 20:24 | `256758f` | U1-fb: PROGRESS for the Fold split feedback | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.34-256758f.apk) |
| 0.4.33 | 122 | 12-01 20:17 | `327a27e` | U1-fb: tablet on its side always fills the half; no volume row in the full window; baseline test fixes | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.33-327a27e.apk) |
| 0.4.32 `design` | 121 | 12-01 20:08 | `937bf29` | U1-fb: topStackOrder follows the automatic band | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.32-design-937bf29.apk) |
| 0.4.31 | 120 | 12-01 20:07 | `3140b32` | U1-fb: topStackOrder follows the automatic band | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.31-3140b32.apk) |
| 0.4.30 | 119 | 12-01 20:00 | `188a59a` | U1-fb: tests follow the automatic reflection band | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.30-188a59a.apk) |
| 0.4.29 | 118 | 12-01 19:56 | `fb89fc5` | U1-perf: remote control follows a command until the other device has moved; known next song shown at once | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.29-fb89fc5.apk) |
| 0.4.28 | 117 | 12-01 19:54 | `4cb53e0` | U1-fb: on a short window the split card stays under the cover | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.28-4cb53e0.apk) |
| 0.4.27 | 116 | 12-01 19:52 | `437a254` | U1-fb: reflection sizes follow the room around the cover; Settings keeps one strength slider | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.27-437a254.apk) |
| 0.4.26 | 115 | 12-01 19:48 | `4d455a6` | U1-fb: tablet card/strip/pane edges aligned, top mirror only the status bar on wide screens, card folds over the cover while lyrics are open | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.26-4d455a6.apk) |
| 0.4.25 | 114 | 12-01 19:28 | `0b389db` | U1-fb: landscape preview keeps the card on the right beside the big cover; song info needs a clear swipe and no longer draws over the player | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.25-0b389db.apk) |
| 0.4.24 | 113 | 12-01 19:14 | `4fd9135` | U1-fb: v4 card contents at 0.92 (buttons, title and artist) in the one-column full window | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.24-4fd9135.apk) |
| 0.4.23 | 112 | 12-01 19:06 | `e072701` | U1-fb: one-column full window follows the approved v4 mock-up (bigger square cover, phone mirrors, two-colour sides, shorter narrower card) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.23-e072701.apk) |
| 0.4.22 | 111 | 12-01 19:00 | `ad3520a` | U1-fb: a landscape cover narrower than its half melts into the blurred cover at its right edge | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.22-ad3520a.apk) |
| 0.4.21 | 110 | 12-01 18:53 | `48c04cc` | U1-fb: landscape split keeps the whole cover (never cropped) and lays the song info pane out in the right column | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.21-48c04cc.apk) |
| 0.4.20 | 109 | 12-01 18:45 | `eb9fcf7` | U1-fb: landscape full window keeps the Cider-like split (big cover, card over its foot), song info opens as the right pane, lyrics no longer settle after expanding, wide background is the blurred cover only | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.20-eb9fcf7.apk) |
| 0.4.19 | 108 | 12-01 18:25 | `e8205ac` | U1-perf: mirrors for the songs either side are made ahead; skipped covers are not built; PNGs written off the blur thread | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.19-e8205ac.apk) |
| 0.4.18 | 107 | 12-01 18:24 | `12aa137` | U1-fb: the unfolded / tablet full window splits again: cover and player on the left, lyrics or the queue on the right | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.18-12aa137.apk) |
| 0.4.17 | 106 | 12-01 18:18 | `1566d51` | L1: lyrics … menu shows where the lyrics and translation came from and what Namuwiki answered (HTTP status, bot check, article match) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.17-1566d51.apk) |
| 0.4.16 `design` | 105 | 12-01 18:15 | `98420bb` | U1-fb: the volume bar setting is read as it is now, like the controls position | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.16-design-98420bb.apk) |
| 0.4.15 | 104 | 12-01 17:46 | `ff4a25d` | U1-fb: the volume bar setting is read as it is now, like the controls position | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.15-ff4a25d.apk) |
| 0.4.14 | 103 | 12-01 17:42 | `9d1f090` | L1-fb: a search hit by the same artist with another title is no longer taken as the song | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.14-9d1f090.apk) |
| 0.4.13 | 102 | 12-01 17:38 | `0730746` | U1-fb: playerChoiceCards clears the volume bar setting between languages too | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.13-0730746.apk) |
| 0.4.12 | 101 | 12-01 17:38 | `869226a` | L1-fb: lyrics of another version are shown timed, the first sung line moved to where this recording starts | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.12-869226a.apk) |
| 0.4.11 | 100 | 12-01 17:31 | `c0eb3d3` | U1-fb: the controls position choice sets the volume bar setting with it (Bottom brings the bar back down) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.11-c0eb3d3.apk) |
| 0.4.10 | 99 | 12-01 17:25 | `2a677aa` | U1-fb: a rate-limit wait on the profile no longer fails the Spotify login; home asks unreadable places once | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.10-2a677aa.apk) |
| 0.4.9 | 98 | 12-01 17:24 | `8bc23d4` | U1-fb: the thumbnail over the card, lyrics in after it; the volume bar is one setting, off by default; the full window strip on one row | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.9-8bc23d4.apk) |
| 0.4.8 | 97 | 12-01 17:18 | `43379c2` | L1: Namuwiki's pronunciation line is kept and wins over the app's; every cached song not from Namuwiki asks it once per run | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.8-43379c2.apk) |
| 0.4.7 | 96 | 12-01 17:16 | `db01180` | U1-fb: home rebuilds at once for a new width so the recent tiles glide two by two | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.7-db01180.apk) |
| 0.4.6 | 95 | 12-01 17:16 | `0930463` | L1: a cached machine translation asks Namuwiki again; the site's Korean translation replaces it | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.6-0930463.apk) |
| 0.4.5 | 94 | 12-01 17:11 | `29e9586` | Fix the merge of u1-ui: keep both sides' strings and notes (conflict markers were committed by mistake in 0425e8d) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.5-29e9586.apk) |
| 0.4.3 | 92 | 12-01 16:59 | `7b5a8db` | U1-fb: full window title at the card's left in one column too; the cover takes the lyric room when there are no lyrics | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.3-7b5a8db.apk) |
| 0.4.2 | 91 | 12-01 16:57 | `629a297` | U1-perf: the high frame-rate ask is a vote on the views, not a window setting that relays the window out | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.2-629a297.apk) |
| 0.4.1 `design` | 90 | 12-01 16:57 | `de1e6f3` | D: record the design alignment branch in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.1-design-de1e6f3.apk) |

## 이전 이름 0.3 — 끊김(버벅임) 개선과 플레이어 피드백 반영

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.3.42 | 89 | 12-01 16:53 | `f318d30` | CI: keep the phone player shots | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.42-f318d30.apk) |
| 0.3.41 | 88 | 12-01 16:46 | `01de3f0` | U1-perf: ask for the display's highest refresh rate while frames run back to back | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.41-01de3f0.apk) |
| 0.3.40 | 87 | 12-01 16:47 | `a412488` | U1-fb: fix the capsule flag clashing with an existing field | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.40-a412488.apk) |
| 0.3.38 | 85 | 12-01 16:45 | `4041e69` | U1-fb: the full window's strip shows the playlist title with the output small under it | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.38-4041e69.apk) |
| 0.3.37 | 84 | 12-01 16:44 | `c79d866` | U1-fb: the lyrics preview shows the line's translation; no lyrics button in the full window | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.37-c79d866.apk) |
| 0.3.36 | 83 | 12-01 16:42 | `38b2619` | U1-fb: recent tiles 0.8 times as tall, more room for the name | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.36-38b2619.apk) |
| 0.3.35 | 82 | 12-01 16:41 | `1200466` | U1-fb: what starts playing goes to the front of the home recent grid at once | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.35-1200466.apk) |
| 0.3.34 | 81 | 12-01 16:38 | `5808747` | U1-fb: home recently heard, most played and jump-back-in songs in one paged row | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.34-5808747.apk) |
| 0.3.33 | 80 | 12-01 16:37 | `b1e04c4` | U1-fb: full window opens lyrics in place and scrolls the song info up under the player | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.33-b1e04c4.apk) |
| 0.3.32 | 79 | 12-01 16:35 | `bf69f02` | U1-fb: home title shown, recap as a pill in its row, most played merged and the listening rows under my playlists | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.32-bf69f02.apk) |
| 0.3.31 | 78 | 12-01 16:31 | `d3511ef` | U1-perf: player controls and stage draw without a full-size offscreen layer when nothing fades | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.31-d3511ef.apk) |
| 0.3.30 | 77 | 12-01 16:29 | `6d26c9e` | U1-fb: a tap on the strip shows what plays now; only a swipe up opens the song info | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.30-6d26c9e.apk) |
| 0.3.29 | 76 | 12-01 16:27 | `e225727` | U1-fb: top page titles sit at the left of the header pill's row; the page starts under that row | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.29-e225727.apk) |
| 0.3.28 | 75 | 12-01 16:28 | `c7a6194` | U1-fb: the strip names the output; tests follow the plateau card and the strip | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.28-c7a6194.apk) |
| 0.3.27 | 74 | 12-01 16:23 | `cf859e6` | U1-fb: recent tiles half a cover tall, 2x4 on the cover screen and 4x2 on the main screen | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.27-cf859e6.apk) |
| 0.3.26 | 73 | 12-01 16:23 | `62fecb4` | U1-fb: home recently played as a grid of the places played from (playlists, albums, artists, liked songs) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.26-62fecb4.apk) |
| 0.3.25 | 72 | 12-01 16:20 | `58cf0d0` | U1-fb: home rows in the recommended order | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.25-58cf0d0.apk) |
| 0.3.24 | 71 | 12-01 16:19 | `29ec229` | U1-fb: one plateau card in the full window, the strip under it holds the output and the queue; popovers keep their dark tint | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.24-29ec229.apk) |
| 0.3.23 | 70 | 12-01 16:15 | `d70d3a7` | U1-fb: home rebuilt after Spotify's home: no greeting, titles on the covers, numbered rows to trim | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.23-d70d3a7.apk) |
| 0.3.22 | 69 | 12-01 16:09 | `b458f15` | U1-fb: made-for-you page dots under the title; explore covers four across a wide page | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.22-b458f15.apk) |
| 0.3.21 | 68 | 12-01 16:03 | `229d5c6` | U1-fb: every Hi-Res tier wears the turning rainbow halo and badge rim | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.21-229d5c6.apk) |
| 0.3.20 | 67 | 12-01 15:59 | `702ab9b` | U1-perf: home recent rails fill gradually, first batch sized to the screen, frame report tags the screen | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.20-702ab9b.apk) |
| 0.3.19 | 66 | 12-01 15:54 | `ea78b9d` | U1-fb: made-for-you pages turn past the second when a swipe starts on a song row | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.19-ea78b9d.apk) |
| 0.3.18 | 65 | 12-01 15:52 | `ebf8bb1` | U1-fb: bottom-row test follows the wider phone bar | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.18-ebf8bb1.apk) |
| 0.3.17 | 64 | 12-01 15:45 | `795c8bc` | U1-perf: explore shelves and home rails make the first cards at once and the rest a few per frame | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.17-795c8bc.apk) |
| 0.3.16 | 63 | 12-01 15:45 | `85fa73f` | U1-fb: tests follow the song info pane and the 10dp bar margin | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.16-85fa73f.apk) |
| 0.3.15 | 62 | 12-01 15:44 | `ec5bcfa` | U1-fb: search suggestions are one row of chips so the songs found show under them | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.15-ec5bcfa.apk) |
| 0.3.14 | 61 | 12-01 15:39 | `205555f` | U1-fb: phone tab bar and music bar taller and wider (10dp side margins) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.14-205555f.apk) |
| 0.3.13 | 60 | 12-01 15:36 | `226bc6d` | U1-fb: home adds recently played songs and six-month most played as small tile rails | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.13-226bc6d.apk) |
| 0.3.12 | 59 | 12-01 15:34 | `f02c2cc` | Explore: bigger shelf tiles (136dp) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.12-f02c2cc.apk) |
| 0.3.11 | 58 | 12-01 15:26 | `caadaed` | U1-perf: record the fourth frame report in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.11-caadaed.apk) |
| 0.3.10 | 57 | 12-01 15:23 | `3f79785` | U1-fb: song info test draws a frame before it looks for the tab | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.10-3f79785.apk) |
| 0.3.9 | 56 | 12-01 15:13 | `630bd5a` | U1-perf: record the second and third frame reports in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.9-630bd5a.apk) |
| 0.3.8 | 55 | 12-01 14:58 | `5f6e30a` | L1: record the Namuwiki default and the lyrics caching in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.8-5f6e30a.apk) |
| 0.3.7 | 54 | 12-01 14:57 | `878402a` | U1-perf: record the mirror disk cache in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.7-878402a.apk) |
| 0.3.6 | 53 | 12-01 14:54 | `809cd8c` | U1-perf: record the first frame report and the mirror fix in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.6-809cd8c.apk) |
| 0.3.5 | 52 | 12-01 14:53 | `258e4f1` | U1-fb: phone on its side holds the song and controls in the glass card, title left with like / more on its row | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.5-258e4f1.apk) |
| 0.3.4 | 51 | 12-01 14:52 | `80ea41b` | U1-fb: full-window song info sheet and its tab are measured and laid out (they were 0x0 on the device) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.4-80ea41b.apk) |
| 0.3.3 | 50 | 12-01 14:49 | `6cae081` | L1: record the translation and pronunciation fixes in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.3-6cae081.apk) |
| 0.3.2 | 49 | 12-01 14:46 | `bb7c8e2` | U1-fb: wide lyric line unfolds into the lyrics pane and folds back; tablet stage-3 card tighter so the cover is bigger and the card wider | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.2-bb7c8e2.apk) |
| 0.3.1 | 48 | 12-01 14:44 | `57ca426` | U1-perf: record the jank investigation and the screen-recording findings in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.1-57ca426.apk) |

## 이전 이름 0.2 — 브랜치 통합: 아이콘(I1), 가사(L1), 탐색 화면, M3 기능을 한 빌드로

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.2.11 | 47 | 12-01 14:41 | `1a84f98` | Explore: rails follow the split width without a rebuild; device-music picks stay the same across rebuilds | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.2.11-1a84f98.apk) |
| 0.2.10 | 46 | 12-01 14:41 | `8dd3237` | L1: the site's translation first, the engine only fills lines without one; pronunciation under the translation | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.2.10-8dd3237.apk) |
| 0.2.9 | 45 | 12-01 14:33 | `a12bd0c` | U1-fb: title-to-progress gap 82dp so the artist clears the bar; bottom-row test checks the row is centred without a sidebar | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.2.9-a12bd0c.apk) |
| 0.2.8 | 44 | 12-01 14:26 | `e01f8e0` | L1: take ML Kit out of the build for now (the user chose online translation first) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.2.8-e01f8e0.apk) |
| 0.2.7 | 43 | 12-01 14:23 | `7e5e02b` | L1: record the device feedback fixes in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.2.7-7e5e02b.apk) |
| 0.2.6 | 42 | 12-01 14:22 | `774a2df` | U1-fb: remove the tablet sidebar; big title stays left beside the panel; tablet stage-3 cover whole above the card when the column cannot hold it | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.2.6-774a2df.apk) |
| 0.2.5 | 41 | 12-01 14:17 | `eb53730` | U1-fb: split squeeze rebuilds loading pages after the motion, two-column lyrics and card centred together, room for the lyric lines under the full-window cover | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.2.5-eb53730.apk) |
| 0.2.4 | 40 | 12-01 13:59 | `d3a72b4` | I1-A: record the notification icon change in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.2.4-d3a72b4.apk) |
| 0.2.3 `i1` | 39 | 12-01 13:57 | `bb11790` | I1-A: record the notification icon change in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.2.3-i1-bb11790.apk) |
| 0.2.1 | 37 | 12-01 13:51 | `c02218d` | Integrate: the L1 Kugou test fixture names its song and singer, as U1's unrelated-hit filter expects | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.2.1-c02218d.apk) |

## 이전 이름 0.1 — 첫 빌드: 폴드·태블릿 플레이어 레이아웃(U1) 1차

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.1.36 | 36 | 12-01 13:44 | `c04971a` | U1-fb: Explore page as rows of small covers: 29 shelves (your listening, followed artists, new albums, genres, decades), 96dp cards, rows load as they near the screen; a rebuild for a new width redraws the filled rows at once | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.36-c04971a.apk) |
| 0.1.35 | 35 | 12-01 13:41 | `662beba` | U1-fb: Explore page as rows of small covers: 29 shelves (your listening, followed artists, new albums, genres, decades), 96dp cards, rows load as they near the screen; a rebuild for a new width redraws the filled rows at once | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.35-662beba.apk) |
| 0.1.34 | 34 | 12-01 13:28 | `87d9e5e` | U1-fb: remaining strip tests follow the text-opens-queue design; even grid columns keep the row leader | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.34-87d9e5e.apk) |
| 0.1.33 | 33 | 12-01 13:19 | `da5d5a9` | U1-fb: tests follow the requested strip (no ☰ or +, text opens the queue, cover opens song info), left-aligned two-column title, even grid columns | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.33-da5d5a9.apk) |
| 0.1.32 | 32 | 12-01 13:07 | `02fef47` | U1-fb: lyrics unfold from the preview line, settings in the profile menu, account picture | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.32-02fef47.apk) |
| 0.1.31 | 31 | 12-01 13:08 | `2a4679a` | CI: debug APK and tests for this branch (copy of the CI branch workflow) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.31-2a4679a.apk) |
| 0.1.30 | 30 | 12-01 12:54 | `5bc9675` | U1-fb: swipe up from the bare stage raises the song info; tests follow the tablet layout decisions | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.30-5bc9675.apk) |
| 0.1.29 | 29 | 12-01 12:42 | `939c990` | U1-fb: song info sheet on a swipe up in the full-window player; notes | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.29-939c990.apk) |
| 0.1.28 | 28 | 12-01 12:39 | `aa437e0` | CI: publish selected screenshots to u1-shots | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.28-aa437e0.apk) |
| 0.1.27 | 27 | 12-01 12:25 | `c08cd15` | U1-fb: Hi-Res badge keeps the bits / rate under NPU assist; Hi-Res songs get the spectrum light back over the blurred cover | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.27-c08cd15.apk) |
| 0.1.26 | 26 | 12-01 12:17 | `7ebae6d` | U1-fb: info card in stage 2 too, darker glass with a sheen and shadowed type; the mirror's sharp start blurs along the same curve | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.26-7ebae6d.apk) |
| 0.1.25 | 25 | 12-01 12:06 | `88f391b` | U1-fb: Settings > Full-screen mirror: short reflection, none, or the cover filling the left column | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.25-88f391b.apk) |
| 0.1.24 | 24 | 12-01 12:04 | `529e6bf` | U1-fb: tablet split is menu 3 : pages 7, then pages 3 : player 7; the menu and the pages move a column over as the player opens | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.24-529e6bf.apk) |
| 0.1.23 | 23 | 12-01 11:34 | `ddbcd7f` | U1-fb: lyric line clears the glass card; phone-row bar laid out as the 50:50 split; music bar shows the progress line and time left | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.23-ddbcd7f.apk) |
| 0.1.22 | 22 | 12-01 11:22 | `51c461e` | U1-fb: info card rim and shadow; the immersive reflection counts as the player's reflection | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.22-51c461e.apk) |
| 0.1.21 | 21 | 12-01 11:20 | `d2ae6b8` | U1-fb: blurred cover behind lyrics / queue; lyrics start at the current line when they come on screen | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.21-d2ae6b8.apk) |
| 0.1.20 | 20 | 12-01 11:19 | `873fb34` | U1-fb: lyric line band follows the drawn cover; blurred cover background on the full window and side panel | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.20-873fb34.apk) |
| 0.1.19 | 19 | 12-01 11:17 | `13ad317` | U1-fb: Cider-style reflection (cover from the top edge, long mirror blurring and darkening), swipe-in page uses the same layers, lighter glass card | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.19-13ad317.apk) |
| 0.1.18 | 18 | 12-01 11:03 | `263e3ba` | U1-fb: book / tabletop player at the fold, and fold / unfold morph the player | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.18-263e3ba.apk) |
| 0.1.17 | 17 | 12-01 10:58 | `93061c8` | CI: keep one debug signing key across builds | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.17-93061c8.apk) |
| 0.1.16 | 16 | 12-01 10:50 | `60cae2d` | U1-fb: immersive full-screen player per the mirror directive (reflection, blurred background, settings, tests) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.16-60cae2d.apk) |
| 0.1.13 | 13 | 12-01 10:36 | `8944bde` | U1-fb: tests follow the stage-3 card layout and the 1000dp grid rows | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.13-8944bde.apk) |
| 0.1.12 `i1` | 12 | 12-01 10:32 | `a5a5980` | I1: CI build and tests for the icon branch (side branch only) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.12-i1-a5a5980.apk) |
| 0.1.11 | 11 | 12-01 10:22 | `b3913c2` | U1-fb: tablet UI follows Android's Expanded width class (840dp) instead of a 960dp long side (user 2026-12-01) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.11-b3913c2.apk) |
| 0.1.10 | 10 | 12-01 10:19 | `e6da4c2` | U1-fb: home's track columns follow the page's width, not the screen's (split screen, user 2026-12-01) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.10-e6da4c2.apk) |
| 0.1.9 | 9 | 12-01 10:12 | `625ab0d` | U1-fb: tests follow the feedback decisions (Fold keeps phone UI, badge, lyric size) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.9-625ab0d.apk) |
| 0.1.8 | 8 | 12-01 10:00 | `0034eee` | U1-fb: a wide window with the phone's bar (the unfolded Fold) has the music bar beside the tabs in one row (user pick 2026-12-01) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.8-0034eee.apk) |
| 0.1.7 | 7 | 12-01 09:58 | `b18a148` | U1-fb: the song coming in on a swipe is a whole page with its own wash and mirrors; ⏮ / ⏭ slide the cover the same way; the next song is asked for ahead; no shrink-and-fade on the edge-to-edge cover (user feedback 2026-12-01, round 3) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.7-b18a148.apk) |
| 0.1.6 | 6 | 12-01 09:45 | `3ea10ea` | U1: CI writes a test summary to u1-shots (side branch only) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.6-3ea10ea.apk) |
| 0.1.0-local.2 `local` | 0 | 12-01 09:12 | `ec327b3` | U1-fb: the side panel slides in from / out to the right edge with the pages (user feedback 2026-12-01, like Spotify) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.0-local.2-ec327b3.apk) |
| 0.1.0-local.1 `local` | 0 | 12-01 08:47 | `855f095` | U1-J: the device checklist is still pending (no U1 build on the devices yet) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.0-local.1-855f095.apk) |

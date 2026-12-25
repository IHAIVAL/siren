# 테스트용 영상 (우리가 만든 것)

`ffmpeg`로 만든 아주 작은 H.264 영상입니다. Apple이나 Spotify의 파일이 아닙니다. 장면마다 왼쪽 반의 밝기가 장면 번호(40 + 6 × 번호)이고
오른쪽은 위가 빨강, 아래가 파랑(BT.709)이라, 받은 장면의 순서와 색, 돌아간 방향을 확인할 수 있습니다.

| 파일 | 모양 |
|---|---|
| `square_parts.mp4` | 360×360, 30장/초, 30장, 작은 조각들로 나뉜 MP4(Apple의 움직이는 커버와 같은 짜임) |
| `tall_with_sound.mp4` | 270×480(9:16), 24장/초, 24장, 소리 줄기가 있음 |
| `on_its_side.mp4` | 320×180을 옆으로 눕혀 찍은 것(보이는 크기 180×320), 10장 |
| `square_own.mp4` | 480×480, 30장/초, 96장(3.2초), 소리 줄기가 있음. 왼쪽 밝기는 32장마다 처음부터. 앱의 자가 점검(`SelfCheck.clips`)이 "내 움직이는 커버"로 넣어 봄 |
| `words.mp4` | 640×360, 15장/초, 21초. 흐르는 무늬 위에 우리가 지은 한글 다섯 줄이 1, 5, 9, 13, 17초부터 3.5초씩(Noto Sans CJK). 자가 점검(`SelfCheck.reading`)이 가사 영상 읽기에 넣어 봄 |
| `wide_pieces.mp4` | 320×180(16:9), 24장/초, 1440장(60초). YouTube 영상과 같은 짜임(앞에 조각 목록 `sidx`, 5초마다 한 조각, 화면만). 왼쪽 밝기는 32장마다 처음부터. 메모리에서 읽는 길(`film.rs`)을 봄 |
| `tall_own.mp4` | 720×1280(9:16, 캔버스와 같은 크기), 24장/초, 96장(4초), 소리 없음. 왼쪽 밝기는 32장마다 처음부터. 같은 점검이 캔버스 자리에 띄워 봄 |

```
G="geq=lum='if(lt(X,W/2),40+6*N,if(lt(Y,H/2),63,32))':cb='if(lt(X,W/2),128,if(lt(Y,H/2),102,240))':cr='if(lt(X,W/2),128,if(lt(Y,H/2),240,118))'"
X="-c:v libx264 -profile:v high -pix_fmt yuv420p -crf 20 -bf 2 -g 15 -colorspace bt709 -color_primaries bt709 -color_trc bt709 -color_range tv"
ffmpeg -f lavfi -i "color=black:size=360x360:rate=30,format=yuv420p,$G" -frames:v 30 $X -an -movflags +frag_keyframe+empty_moov+default_base_moof -bitexact square_parts.mp4
ffmpeg -f lavfi -i "color=black:size=270x480:rate=24,format=yuv420p,$G" -f lavfi -i "sine=440:sample_rate=44100" -frames:v 24 -shortest $X -c:a aac -b:a 32k -movflags +faststart -bitexact tall_with_sound.mp4
ffmpeg -f lavfi -i "color=black:size=480x480:rate=30,format=yuv420p,${G/N,/mod(N,32),}" -f lavfi -i "sine=440:sample_rate=44100" -frames:v 96 -shortest ${X/-g 15/-g 30} -c:a aac -b:a 32k -movflags +faststart -bitexact square_own.mp4
ffmpeg -f lavfi -i "color=black:size=720x1280:rate=24,format=yuv420p,${G/N,/mod(N,32),}" -frames:v 96 ${X/-g 15/-g 24} -an -movflags +faststart -bitexact tall_own.mp4
ffmpeg -f lavfi -i "color=black:size=320x180:rate=30,format=yuv420p,$G" -frames:v 10 $X -an -bitexact r.mp4 && ffmpeg -display_rotation 90 -i r.mp4 -c copy -bitexact on_its_side.mp4
ffmpeg -f lavfi -i "color=black:size=320x180:rate=24,format=yuv420p,${G/N,/mod(N,32),}" -frames:v 1440 ${X/-crf 20 -bf 2 -g 15/-crf 26 -bf 2 -g 120 -keyint_min 120 -sc_threshold 0} -an -movflags +frag_keyframe+empty_moov+default_base_moof+dash+global_sidx+skip_trailer+negative_cts_offsets -bitexact wide_pieces.mp4
```

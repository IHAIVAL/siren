#!/bin/sh
# The files of tests/formats.rs, made with ffmpeg: the same made-up sound (`song` there) in every format read here.
set -e
cd "$(dirname "$0")"
ref() { # name, rate, frames
  ffmpeg -v error -y -f lavfi -i "aevalsrc='0.5*sin(2*PI*(200+400*t)*t)|0.4*sin(2*PI*(900-150*t)*t)+0.1*sin(2*PI*50*t)':s=$2:d=4" -af "atrim=end_sample=$3" -c:a pcm_f32le "$1"
}
make() { ffmpeg -v error -y "$@"; }
t=$(mktemp -d)
ref "$t/44.wav" 44100 132337
ref "$t/48.wav" 48000 144037
ref "$t/96.wav" 96000 40037
make -i "$t/44.wav" -c:a libmp3lame -b:a 128k cbr.mp3
make -i "$t/44.wav" -c:a libmp3lame -q:a 2 vbr.mp3
make -i "$t/44.wav" -c:a aac -b:a 128k aac.m4a
make -i "$t/44.wav" -c:a aac -b:a 128k aac.aac
# (as YouTube streams it: fragments, and their index before them)
make -i "$t/44.wav" -c:a aac -b:a 128k -movflags +dash+global_sidx+delay_moov -frag_duration 500000 -f mp4 fragments.m4a
make -i "$t/44.wav" -c:a alac -sample_fmt s16p alac.m4a
make -i "$t/44.wav" -c:a flac -sample_fmt s16 flac16.flac
make -i "$t/96.wav" -c:a flac -sample_fmt s32 -bits_per_raw_sample 24 flac24.flac
make -i "$t/44.wav" -ac 1 -c:a flac mono.flac
make -i "$t/96.wav" -ac 6 -c:a flac six.flac
make -i "$t/48.wav" -c:a libopus -b:a 96k opus.opus
make -i "$t/48.wav" -c:a libopus -b:a 96k opus.webm
make -i "$t/44.wav" -c:a libvorbis -q:a 5 vorbis.ogg
make -i "$t/96.wav" -c:a pcm_s24le pcm24.wav
make -i "$t/44.wav" -ar 22050 -c:a aac -b:a 48k half.m4a
rm -r "$t"

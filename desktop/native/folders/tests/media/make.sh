#!/bin/sh
# The files of tests/tags.rs, made with ffmpeg: half a second of sound with words and a picture in every kind of file.
set -e
cd "$(dirname "$0")"
t=$(mktemp -d)
ffmpeg -v error -y -f lavfi -i "sine=440:r=44100:d=0.5" "$t/a.wav"
ffmpeg -v error -y -f lavfi -i "color=red:s=8x8:d=1" -frames:v 1 "$t/cover.png"
make() { # name, then what is its own
  out=$1; shift
  ffmpeg -v error -y -i "$t/a.wav" "$@" -metadata title="봄날" -metadata artist="방탄소년단" -metadata album="You Never Walk Alone" \
    -metadata album_artist="BTS" -metadata track="2/18" -metadata disc="1/2" "$out"
}
with() { out=$1; shift; make "$out" -i "$t/cover.png" -map 0:a -map 1:v -c:v copy -disposition:v attached_pic "$@"; }
with id3v24.mp3 -c:a libmp3lame -b:a 64k -id3v2_version 4
with id3v23.mp3 -c:a libmp3lame -b:a 64k -id3v2_version 3 -write_id3v1 1
with song.m4a -c:a aac -b:a 64k
with song.flac -c:a flac
make song.ogg -c:a libvorbis
make song.opus -ar 48000 -c:a libopus
make plain.wav -map_metadata -1 -c:a pcm_s16le
rm -r "$t"

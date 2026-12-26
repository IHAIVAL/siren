D=/data/local/tmp
adb push /tmp/film.jar $D/film.jar; adb push /tmp/tall.mp4 $D/
adb shell CLASSPATH=$D/film.jar app_process / MainKt 2>&1
for h in drawn48 drawn44 drawn22 silent lines linessilent song minute; do adb pull $D/p_$h.mp4 /tmp/out/ > /dev/null || continue
  echo "PROBE $h $(ffprobe -v error -show_entries stream=codec_name,profile,width,height,nb_frames,duration,start_time,sample_rate,channels,bit_rate -of compact=p=0 /tmp/out/p_$h.mp4 | tr '\n' ' ') $(stat -c %s /tmp/out/p_$h.mp4)"
done
python3 .github/film-probe/look.py
true

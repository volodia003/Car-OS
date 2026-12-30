#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
work=$(mktemp -d)
trap 'rm -f "$work/render" "$work/atlas.rgb"; rmdir "$work"' EXIT
c++ -std=c++17 -O3 render.cpp -o "$work/render"
ffmpeg -v error -i atlas.png -f rawvideo -pix_fmt rgb24 "$work/atlas.rgb"
"$work/render" - "$work/atlas.rgb" | ffmpeg -loglevel error -y -f rawvideo -pix_fmt rgb24 -s 800x480 -r 30 -i - \
  -an -c:v libx264 -profile:v baseline -level 3.1 -crf 16 -pix_fmt yuv420p -movflags +faststart \
  ../../player/res/raw/startup.mp4

# API 19 has no MediaPlayer playback-speed control. Encode silent variants offline.
for light in on off; do
  src=../../player/res/raw/startup.mp4
  if [[ "$light" == off ]]; then
    src=../../player/res/raw/startup_off.mp4
    RAY_DARK=1 "$work/render" - "$work/atlas.rgb" | ffmpeg -loglevel error -y -f rawvideo -pix_fmt rgb24 -s 800x480 -r 30 -i - -an -c:v libx264 -profile:v baseline -level 3.1 -crf 16 -pix_fmt yuv420p -movflags +faststart "$src"
  fi
  for speed in fast slow; do
    factor=0.666667
    if [[ "$speed" == slow ]]; then factor=1.333333; fi
    ffmpeg -loglevel error -y -i "$src" -vf "setpts=$factor*PTS,fps=30" -an -c:v libx264 -profile:v baseline -level 3.1 -crf 17 -pix_fmt yuv420p -movflags +faststart "../../player/res/raw/startup_${light}_${speed}.mp4"
  done
  ffmpeg -loglevel error -y -ss 1 -i "$src" -frames:v 1 -q:v 1 "../../player/res/drawable/still_${light}.jpg"
done

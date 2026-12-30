#!/bin/bash
set -eu
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
ADDR="${1:?Specify the connected head unit ADB serial or IP:PORT}"

echo "=== Connecting to K2001 ($ADDR) ==="
if [[ "$ADDR" == *:* ]]; then adb connect "$ADDR"; fi
adb -s "$ADDR" get-state

echo "=== Installing Volodia OS ($(ls -lh "$ROOT/player/out/RayPlayer.apk" | awk '{print $5}')) ==="
adb -s "$ADDR" install -r "$ROOT/player/out/RayPlayer.apk"

if [[ -f "$ROOT/media-pack/index.json" ]]; then
echo "=== Pushing offline media-pack (/sdcard/RayMedia/) ==="
adb -s "$ADDR" shell "mkdir -p /sdcard/RayMedia/covers /sdcard/RayMedia/bg /sdcard/RayMedia/lyrics"
adb -s "$ADDR" push "$ROOT/media-pack/." /sdcard/RayMedia/
fi

echo "=== Launching Volodia OS ==="
adb -s "$ADDR" shell "am force-stop app.ray.player && am start -n app.ray.player/.MainLayout"
sleep 2

echo "=== Memory check ==="
adb -s "$ADDR" shell "dumpsys meminfo app.ray.player | grep -E 'TOTAL|Native Heap|Dalvik Heap'"
echo "=== DONE! ==="

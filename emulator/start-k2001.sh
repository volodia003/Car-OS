#!/bin/bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SDK="$HOME/Library/Android/sdk"
export PATH="$SDK/platform-tools:$PATH"
AVD=K2001_HeadUnit
SERIAL=emulator-5554
device() { adb -s "$SERIAL" "$@"; }

bash "$ROOT/player/build.sh"
if ! adb devices | grep -q "^$SERIAL[[:space:]]"; then
  "$SDK/emulator/emulator" -avd "$AVD" -port 5554 -memory 770 -cores 4 -no-boot-anim -gpu auto &
fi
for ((i=0; i<150; i++)); do
  if [[ "$(device shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == 1 ]]; then break; fi
  sleep 1
done
[[ "$i" -lt 150 ]] || { echo "AVD boot timeout"; exit 1; }
[[ "$(device emu avd name | sed -n '1p' | tr -d '\r')" == "$AVD" ]] || { echo "Port 5554 is occupied by a different AVD"; exit 1; }
device shell 'wm size 800x480; wm density 160'
device install -r "$ROOT/player/out/RayPlayer.apk"
device shell am start -n app.ray.player/.MainLayout
echo "K2001 ↔ Spotify / Music. Ctrl+C отключает управление Mac."
exec python3 "$ROOT/emulator/mac-bridge.py"

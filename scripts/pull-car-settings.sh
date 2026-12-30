#!/bin/bash
set -eu

# Скачивает оставшиеся системные APK для глубокого реверса руля, DSP-эквалайзера,
# радио и лаунчера (только чтение, на магнитоле ничего не меняет).
DEVICE="${1:?Specify the ADB device serial}"
OUT_DIR="$(cd "$(dirname "$0")/.." && pwd)/diagnostics/apks"
mkdir -p "$OUT_DIR"

adb connect "$DEVICE"

echo "Finding exact APK paths on device..."
for pkg in \
  com.android.car.setting \
  com.nwd.factory.setting \
  com.nwd.radio \
  com.nwd.can.setting \
  com.android.launcher \
  com.nwd.android.carkittouchstudy
do
  path=$(adb -s "$DEVICE" shell "pm path $pkg" | tr -d '\r' | sed 's/^package://')
  if [ -n "$path" ]; then
    echo "Pulling $pkg ($path) ..."
    adb -s "$DEVICE" pull "$path" "$OUT_DIR/"
  else
    echo "SKIP: $pkg not found"
  fi
done

echo "Saving settings.db audio/dsp/mcu snapshot..."
adb -s "$DEVICE" shell "sqlite3 /data/data/com.android.providers.settings/databases/settings.db \"SELECT name, value FROM system WHERE name LIKE '%vol%' OR name LIKE '%dsp%' OR name LIKE '%mcu%' OR name LIKE '%eq%' OR name LIKE '%steer%' OR name LIKE '%key%' OR name LIKE '%can%';\"" > "$OUT_DIR/settings-mcu-dump.txt" || true

echo "Done:"
ls -lh "$OUT_DIR"

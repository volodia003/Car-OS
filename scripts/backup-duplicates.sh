#!/bin/bash
set -eu

# Бэкап APK дублирующихся user-приложений и /cache/update.zip на Mac.
# Внимание: по Wi-Fi скорость на K2001 ~125 КБ/с (112 МБ APK ~15 мин, 566 МБ update.zip ~75 мин).
# При наличии SD-карты/флешки быстрее скопировать на /mnt/udisk или /mnt/sdcard.

DEVICE="${1:?Specify the ADB device serial}"
OUT_DIR="$(cd "$(dirname "$0")/.." && pwd)/diagnostics/backup"
mkdir -p "$OUT_DIR"

adb connect "$DEVICE"

APKS=(
  "/data/app/com.alexso.internetradio-1.apk"
  "/data/app/com.radio.fmradio-1.apk"
  "/data/app/com.radio.helloworld-1.apk"
  "/data/app/com.tasmanic.radio.fm-1.apk"
  "/data/app/com.mi.android.globalFileexplorer-1.apk"
  "/data/app/com.infolink.limeiptv-1.apk"
  "/data/app/com.sygic.aura-2.apk"
  "/data/app/com.vkontakte.android-1.apk"
)

for apk in "${APKS[@]}"; do
  echo "Pulling $apk ..."
  adb -s "$DEVICE" pull "$apk" "$OUT_DIR/"
done

if [ "${INCLUDE_UPDATE_ZIP:-0}" = "1" ]; then
  echo "Pulling /cache/update.zip (566 MB, may take ~75 min over Wi-Fi) ..."
  adb -s "$DEVICE" pull /cache/update.zip "$OUT_DIR/"
fi

echo "Backup done:"
ls -lh "$OUT_DIR"

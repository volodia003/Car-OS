#!/bin/bash
set -eu

DEVICE="${1:?Specify the ADB device serial}"
OUT_DIR="$(cd "$(dirname "$0")/.." && pwd)/diagnostics/apks"
mkdir -p "$OUT_DIR"

adb connect "$DEVICE"

APKS=(
  "/system/app/GocSdk.apk"
  "/system/app/com.nwd.bt.music.apk"
  "/system/app/com.nwd.android.phone.apk"
  "/system/app/BC03BTService_AT+_HdLink.apk"
  "/system/app/8925_Carkit_KernelService.apk"
)

for apk in "${APKS[@]}"; do
  echo "Pulling $apk ..."
  adb -s "$DEVICE" pull "$apk" "$OUT_DIR/"
done

echo "Done:"
ls -lh "$OUT_DIR"

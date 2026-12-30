#!/bin/bash
set -eu
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
sdk="$HOME/Library/Android/sdk"
export PATH="$JAVA_HOME/bin:$sdk/build-tools/37.0.0:$PATH"
jar="$sdk/platforms/android-36/android.jar"

ROOT="$(cd "$(dirname "$0")" && pwd)"
OUT="$ROOT/out"
rm -rf "$OUT"
mkdir -p "$OUT/classes" "$OUT/gen"

# Generate resource IDs
aapt package -f -m -J "$OUT/gen" -M "$ROOT/AndroidManifest.xml" -S "$ROOT/res" -I "$jar"

JAVA_FILES=()
while IFS= read -r f; do JAVA_FILES+=("$f"); done < <(find "$ROOT/src" -name '*.java' | sort)
javac -encoding UTF-8 --release 8 -cp "$jar" -d "$OUT/classes" \
  "$OUT/gen/app/ray/player/R.java" \
  "${JAVA_FILES[@]}"

CLASS_FILES=()
while IFS= read -r f; do CLASS_FILES+=("$f"); done < <(find "$OUT/classes" -name '*.class' | sort)
d8 --min-api 19 --lib "$jar" --output "$OUT" "${CLASS_FILES[@]}"
aapt package -f -M "$ROOT/AndroidManifest.xml" -S "$ROOT/res" -I "$jar" -F "$OUT/base.apk"
(cd "$OUT" && zip -q base.apk classes.dex)
zipalign -f 4 "$OUT/base.apk" "$OUT/aligned.apk"
apksigner sign \
  --ks "$HOME/.android/debug.keystore" \
  --ks-pass pass:android \
  --key-pass pass:android \
  --out "$OUT/RayPlayer.apk" \
  "$OUT/aligned.apk"
apksigner verify "$OUT/RayPlayer.apk"
ls -lh "$OUT/RayPlayer.apk"
aapt dump badging "$OUT/RayPlayer.apk" | head -n 6

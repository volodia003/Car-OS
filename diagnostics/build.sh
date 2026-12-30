#!/bin/bash
set -eu
umask 077
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
sdk="$HOME/Library/Android/sdk"
export PATH="$JAVA_HOME/bin:$sdk/build-tools/37.0.0:$PATH"
jar="$sdk/platforms/android-36/android.jar"
ip=${RAY_IP:-$(ipconfig getifaddr en0)}
mkdir -p out
cd out
token=$(openssl rand -hex 16)
echo "$ip $token" >session
echo "package app.ray.diagnostics; class Endpoint {static final String HOST=\"$ip\"; static final String URL=\"http://$ip:8080/$token\";}" >Endpoint.java
mkdir -p classes
javac -encoding UTF-8 --release 8 -cp "$jar" -d classes ../MainActivity.java ../Snapshot.java Endpoint.java
d8 --min-api 19 --lib "$jar" --output . classes/app/ray/diagnostics/*.class
aapt package -f -M ../AndroidManifest.xml -I "$jar" -F base.apk
zip -q base.apk classes.dex
zipalign -f 4 base.apk aligned.apk
apksigner sign --ks "$HOME/.android/debug.keystore" --ks-pass pass:android --key-pass pass:android --out Ray.apk aligned.apk
apksigner verify --verbose Ray.apk
aapt dump badging Ray.apk | head -6

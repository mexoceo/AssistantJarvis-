#!/usr/bin/env bash
# Builds Mexo-JARVIS.apk with plain Java (no AndroidX, no Gradle downloads).
# Needs: JDK 17+, Android SDK platform 36 + build-tools 36.0.0.
set -euo pipefail
cd "$(dirname "$0")"

SDK="${ANDROID_SDK_ROOT:-$HOME/workspace/android-toolchain/sdk}"
BT="$SDK/build-tools/36.0.0"
ANDROID_JAR="$SDK/platforms/android-36/android.jar"
OUT="build"
mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex"

echo "== aapt2 compile + link =="
"$BT/aapt2" compile --dir res -o "$OUT/res.zip"
"$BT/aapt2" link -o "$OUT/unsigned.apk" -I "$ANDROID_JAR" \
  --manifest AndroidManifest.xml \
  --java "$OUT/gen" \
  --min-sdk-version 26 --target-sdk-version 36 \
  --version-code 23 --version-name 8.10 \
  "$OUT/res.zip"

echo "== javac =="
find src "$OUT/gen" -name "*.java" > "$OUT/sources.txt"
javac -encoding UTF-8 -source 11 -target 11 -classpath "$ANDROID_JAR" \
  -d "$OUT/classes" @"$OUT/sources.txt"

echo "== d8 =="
"$BT/d8" --lib "$ANDROID_JAR" --min-api 26 --output "$OUT/dex" \
  $(find "$OUT/classes" -name "*.class")

echo "== package =="
cp "$OUT/unsigned.apk" "$OUT/with-dex.apk"
(cd "$OUT/dex" && zip -q ../with-dex.apk classes.dex)
"$BT/zipalign" -f 4 "$OUT/with-dex.apk" "$OUT/aligned.apk"

if [ ! -f jarvis.keystore ]; then
  echo "== generating signing key (keep this file safe for updates) =="
  keytool -genkeypair -keystore jarvis.keystore -alias jarvis \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass jarvis123 -keypass jarvis123 \
    -dname "CN=Mexo JARVIS, O=Mexo, C=IN"
fi

echo "== sign =="
"$BT/apksigner" sign --ks jarvis.keystore --ks-key-alias jarvis \
  --ks-pass pass:jarvis123 --key-pass pass:jarvis123 \
  --out ../Mexo-JARVIS.apk "$OUT/aligned.apk"
"$BT/apksigner" verify --verbose ../Mexo-JARVIS.apk
ls -la ../Mexo-JARVIS.apk
echo "BUILD OK"

#!/usr/bin/env bash
# Compila MultiServ.apk sin Gradle: aapt2 + kotlinc + R8/D8 + zipalign + apksigner.
# Requisitos: JDK 17+, Android SDK (platforms;android-35 y build-tools 35+) y kotlinc 2.x.
set -euo pipefail
cd "$(dirname "$0")"

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/android-sdk}}"
BT="$SDK/build-tools/${BUILD_TOOLS:-$(ls "$SDK/build-tools" 2>/dev/null | sort -V | tail -1)}"
PLATFORM="$SDK/platforms/android-${COMPILE_SDK:-35}/android.jar"
KOTLINC="${KOTLINC:-$(command -v kotlinc || echo "$HOME/kotlinc/bin/kotlinc")}"
KOTLIN_HOME="$(cd "$(dirname "$KOTLINC")/.." && pwd)"
STDLIB="$KOTLIN_HOME/lib/kotlin-stdlib.jar"
VERSION_CODE="${VERSION_CODE:-1}"
VERSION_NAME="${VERSION_NAME:-1.0}"

for f in "$BT/aapt2" "$PLATFORM" "$KOTLINC" "$STDLIB"; do
  [ -e "$f" ] || { echo "Falta: $f" >&2; exit 1; }
done

SRC=app/src/main
OUT=app/build
rm -rf "$OUT"
mkdir -p "$OUT"/{res,gen,classes,dex} app/build/outputs/apk/debug

echo "> aapt2 compile"
"$BT/aapt2" compile --dir "$SRC/res" -o "$OUT/res/compiled.zip"

echo "> aapt2 link"
"$BT/aapt2" link -I "$PLATFORM" \
  --manifest "$SRC/AndroidManifest.xml" \
  --min-sdk-version 26 --target-sdk-version 35 \
  --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" \
  --java "$OUT/gen" --proguard "$OUT/aapt_rules.pro" \
  --auto-add-overlay \
  -o "$OUT/base.apk" "$OUT/res/compiled.zip"

echo "> javac R"
javac -nowarn -source 17 -target 17 -cp "$PLATFORM" -d "$OUT/classes" \
  $(find "$OUT/gen" -name '*.java') 2>&1 | grep -v 'bootstrap class path' || true

echo "> kotlinc"
"$KOTLINC" -jvm-target 17 -no-reflect -no-stdlib \
  -cp "$PLATFORM:$STDLIB:$OUT/classes" \
  -d "$OUT/classes" $(find "$SRC/kotlin" -name '*.kt') 2>&1 | grep -v '^warning:' || true
[ -f "$OUT/classes/pe/multiserv/app/MainActivity.class" ] || { echo "Error de compilación Kotlin" >&2; exit 1; }

echo "> r8 (dex + reducción)"
(cd "$OUT/classes" && jar cf ../classes.jar .)
java -cp "$BT/lib/d8.jar" com.android.tools.r8.R8 --release \
  --min-api 26 --lib "$PLATFORM" \
  --pg-conf "$OUT/aapt_rules.pro" --pg-conf proguard-rules.pro \
  --output "$OUT/dex" "$OUT/classes.jar" "$STDLIB"

echo "> empaquetar"
cp "$OUT/base.apk" "$OUT/unaligned.apk"
(cd "$OUT/dex" && zip -q -j ../unaligned.apk classes*.dex)
"$BT/zipalign" -p -f 4 "$OUT/unaligned.apk" "$OUT/aligned.apk"

KS=keystore/debug.keystore
if [ ! -f "$KS" ]; then
  mkdir -p keystore
  keytool -genkeypair -v -keystore "$KS" -storepass android -keypass android \
    -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=MultiServ Debug,O=MultiServ,C=PE" >/dev/null 2>&1
fi
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:android --key-pass pass:android \
  --ks-key-alias androiddebugkey \
  --out app/build/outputs/apk/debug/app-debug.apk "$OUT/aligned.apk"
cp app/build/outputs/apk/debug/app-debug.apk MultiServ.apk
"$BT/apksigner" verify app/build/outputs/apk/debug/app-debug.apk
echo "Listo: MultiServ.apk ($(du -h MultiServ.apk | cut -f1))"

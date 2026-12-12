#!/usr/bin/env bash
# Manual Android build (no AGP) — kotlinc from gradle cache + d8 + aapt2 + apksigner.
# Usage: ./build_manual.sh [versionName] [versionCode]
set -e

VER="${1:-1.2}"
VCODE="${2:-2}"

GC=~/.gradle/caches/modules-2/files-2.1
KC="$GC/org.jetbrains.kotlin/kotlin-compiler-embeddable/1.9.24/78dab849090e6c5e2eadb6e59a11cdc28fb67a08/kotlin-compiler-embeddable-1.9.24.jar"
STDLIB="$GC/org.jetbrains.kotlin/kotlin-stdlib/1.9.24/9928532f12c66ad816a625b3f9984f8368ca6d2b/kotlin-stdlib-1.9.24.jar"
ANNOT="$GC/org.jetbrains/annotations/13.0/919f0dfe192fb4e063e7dacadee7f8bb9a2672a9/annotations-13.0.jar"
TROVE="$GC/org.jetbrains.intellij.deps/trove4j/1.0.20200330/3afb14d5f9ceb459d724e907a21145e8ff394f02/trove4j-1.0.20200330.jar"
JSON="$GC/org.json/json/20240303/ebb88e8fb5122b7506d5cf1d69f1ccdb790d22a/json-20240303.jar"
AJAR=~/android-sdk/platforms/android-34/android.jar
BT=~/android-sdk/build-tools/34.0.0
SRC="$(cd "$(dirname "$0")" && pwd)"
OUT=/tmp/manualbuild

echo "[1/5] compile kotlin"
rm -rf "$OUT"; mkdir -p "$OUT/classes"
java -cp "$KC:$STDLIB:$ANNOT:$TROVE" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler \
  -no-stdlib -no-reflect -cp "$AJAR:$STDLIB:$JSON" -jvm-target 17 -d "$OUT/classes" \
  "$SRC/engine/src/main/kotlin/com/ins/inslolo/MeloloSign.kt" \
  "$SRC/engine/src/main/kotlin/com/ins/inslolo/MeloloClient.kt" \
  "$SRC/app/src/main/kotlin/com/ins/inslolo/MainActivity.kt"
echo "  classes: $(find "$OUT/classes" -name '*.class' | wc -l)"

echo "[2/5] dex"
cd "$OUT/classes" && jar cf "$OUT/app.jar" . && cd - >/dev/null
mkdir -p "$OUT/dex"
"$BT/d8" --release --min-api 26 --lib "$AJAR" --output "$OUT/dex" "$OUT/app.jar" "$STDLIB" "$JSON"
echo "  dex: $(ls "$OUT/dex")"

echo "[3/5] aapt2 link"
sed 's#<manifest xmlns:android="http://schemas.android.com/apk/res/android">#<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.ins.inslolo">#' \
  "$SRC/app/src/main/AndroidManifest.xml" > "$OUT/AndroidManifest.xml"
"$BT/aapt2" link -o "$OUT/base.apk" -I "$AJAR" --manifest "$OUT/AndroidManifest.xml" \
  --min-sdk-version 26 --target-sdk-version 34 --version-code "$VCODE" --version-name "$VER"

echo "[4/5] pack + align"
cp "$OUT/dex/classes.dex" "$OUT/classes.dex"
(cd "$OUT" && zip -q base.apk classes.dex)
"$BT/zipalign" -f 4 "$OUT/base.apk" "$OUT/aligned.apk"

echo "[5/5] sign"
if [ ! -f "$SRC/release/debug.keystore" ]; then
  keytool -genkeypair -v -keystore "$SRC/release/debug.keystore" -storepass android \
    -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US" 2>/dev/null
fi
"$BT/apksigner" sign --ks "$SRC/release/debug.keystore" --ks-pass pass:android \
  --key-pass pass:android --ks-key-alias androiddebugkey \
  --out "$OUT/inslolo-$VER.apk" "$OUT/aligned.apk"
"$BT/apksigner" verify "$OUT/inslolo-$VER.apk" >/dev/null && echo "  verify OK"

ls -la "$OUT/inslolo-$VER.apk"
echo "DONE -> $OUT/inslolo-$VER.apk"

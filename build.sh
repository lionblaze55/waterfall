#!/usr/bin/env bash
# Waterfall Launcher - builds the APK with a fully free toolchain, no Gradle and no Google SDK.
#
# Debian/Ubuntu:
#   sudo apt install default-jdk-headless aapt apksigner zipalign dalvik-exchange \
#        libandroid-23-java android-sdk-platform-23 zip
#   ./build.sh
#
# Override ANDROID_JAR to compile against another platform jar. If d8 is on PATH it is used
# instead of dx.
#
# DEBUG=1 ./build.sh makes a debuggable build, named Waterfall-<version>-debug.apk so it can't be
# mistaken for a release. Debuggable builds let `adb shell run-as app.waterfall.launcher` read
# the app's own files (settings, saved icons). Never publish one.
set -euo pipefail
cd "$(dirname "$0")"

VERSION_NAME="1.8.0"
VERSION_CODE="16"
MIN_SDK=26
TARGET_SDK=33

ANDROID_JAR="${ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}"
SRC=app/src/main
OUT=build
KS=signing/waterfall.jks
KS_PASS="${WATERFALL_KS_PASS:-waterfall}"
APK="Waterfall-$VERSION_NAME"
DEBUG_FLAG=""
if [ "${DEBUG:-0}" = 1 ]; then
    DEBUG_FLAG="--debug-mode"   # sets android:debuggable="true" in the packaged manifest
    APK="$APK-debug"
fi

[ -f "$ANDROID_JAR" ] || { echo "android.jar not found at $ANDROID_JAR" >&2; exit 1; }

rm -rf "$OUT"
mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex" signing

echo "== resources"
aapt2 compile --dir "$SRC/res" -o "$OUT/res.zip"
# Assets: the built-in Arcticons data is stored uncompressed (-0 bin) so it can be memory-mapped.
aapt2 link -o "$OUT/base.apk" -I "$ANDROID_JAR" \
    --manifest "$SRC/AndroidManifest.xml" --java "$OUT/gen" \
    -A "$SRC/assets" -0 bin \
    --min-sdk-version "$MIN_SDK" --target-sdk-version "$TARGET_SDK" \
    --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" \
    $DEBUG_FLAG "$OUT/res.zip"

echo "== compile"
find "$SRC/java" "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
javac -source 8 -target 8 -encoding UTF-8 -Xlint:-options \
    -bootclasspath "$ANDROID_JAR" -d "$OUT/classes" @"$OUT/sources.txt"

echo "== dex"
if command -v d8 >/dev/null 2>&1; then
    d8 --min-api "$MIN_SDK" --lib "$ANDROID_JAR" --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')
else
    dalvik-exchange --dex --min-sdk-version="$MIN_SDK" --output="$OUT/dex/classes.dex" "$OUT/classes"
fi

echo "== package"
(cd "$OUT/dex" && zip -q -j ../base.apk classes.dex)
zipalign -f 4 "$OUT/base.apk" "$OUT/aligned.apk"

if [ ! -f "$KS" ]; then
    echo "== creating a signing key at $KS (keep it: updates must be signed with the same key)"
    keytool -genkeypair -keystore "$KS" -storepass "$KS_PASS" -keypass "$KS_PASS" -alias waterfall \
        -keyalg RSA -keysize 3072 -validity 10950 -dname "CN=Waterfall Launcher" >/dev/null 2>&1
fi
apksigner sign --ks "$KS" --ks-pass "pass:$KS_PASS" --ks-key-alias waterfall \
    --min-sdk-version "$MIN_SDK" --out "$OUT/$APK.apk" "$OUT/aligned.apk"
apksigner verify "$OUT/$APK.apk"
echo "== done: $OUT/$APK.apk"

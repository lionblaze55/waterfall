#!/usr/bin/env bash
# Waterfall Launcher
# SPDX-License-Identifier: GPL-3.0-or-later
#
# Builds the APK with Java and the Android SDK, nothing else.
#
#   ./build.sh           build/Waterfall-<version>.apk, signed with signing/waterfall.jks
#   ./build.sh debug     build/Waterfall-<version>-debug.apk, a test version
#   ./build.sh install   the test version, installed on the connected phone
#
# The test version is called "Waterfall debug". It installs beside the real Waterfall and has its
# own settings. The version number and the supported Android versions are in AndroidManifest.xml.
#
# Needs Java 17 or newer, zip, and these parts of the Android SDK (docs/wiki/Building-from-source.md):
PLATFORM=36           # sdkmanager "platforms;android-36"
BUILD_TOOLS=36.0.0    # sdkmanager "build-tools;36.0.0"

set -euo pipefail
cd "$(dirname "$0")"

mode="${1:-release}"
case "$mode" in release | debug | install) ;; *) echo "usage: ./build.sh [debug|install]" >&2; exit 1 ;; esac

sdk="${ANDROID_HOME:-$HOME/Android/Sdk}"
tools="$sdk/build-tools/$BUILD_TOOLS"
android_jar="$sdk/platforms/android-$PLATFORM/android.jar"
for needed in "$tools/aapt2" "$android_jar"; do
    if [ ! -f "$needed" ]; then
        echo "Not found: $needed" >&2
        echo "Set ANDROID_HOME to your Android SDK, then run:" >&2
        echo "  sdkmanager \"platforms;android-$PLATFORM\" \"build-tools;$BUILD_TOOLS\"" >&2
        exit 1
    fi
done

manifest=app/src/main/AndroidManifest.xml
version=$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' "$manifest")
min_sdk=$(sed -n 's/.*android:minSdkVersion="\([^"]*\)".*/\1/p' "$manifest")

# Everything in between goes in work, which is emptied first. Finished APKs stay in build.
work=build/work
rm -rf "$work"
mkdir -p "$work/gen" "$work/classes" "$work/dex"

echo "== resources"
"$tools/aapt2" compile --dir app/src/main/res -o "$work/res.zip"
debug_options=()
if [ "$mode" != release ]; then
    version="$version-debug"
    "$tools/aapt2" compile --dir app/src/debug/res -o "$work/res-debug.zip"
    debug_options=(--debug-mode --rename-manifest-package app.waterfall.launcher.debug
        --version-name "$version" --replace-version -R "$work/res-debug.zip")
fi
# -0 bin: icons.bin must not be compressed, because it is read straight from the APK. See ArcticonsPack.
"$tools/aapt2" link -o "$work/app.apk" -I "$android_jar" --manifest "$manifest" --java "$work/gen" \
    -A app/src/main/assets -0 bin ${debug_options[@]+"${debug_options[@]}"} "$work/res.zip"

echo "== compile"
find app/src/main/java "$work/gen" -name '*.java' > "$work/sources.txt"
javac --release 17 -encoding UTF-8 -cp "$android_jar" -d "$work/classes" "@$work/sources.txt"

echo "== convert to Android's format"
find "$work/classes" -name '*.class' > "$work/classes.txt"
"$tools/d8" "--$([ "$mode" = release ] && echo release || echo debug)" --min-api "$min_sdk" \
    --lib "$android_jar" --output "$work/dex" "@$work/classes.txt"
zip -q -j "$work/app.apk" "$work/dex/classes.dex"
"$tools/zipalign" -f 4 "$work/app.apk" "$work/aligned.apk"

echo "== sign"
apk="build/Waterfall-$version.apk"
if [ "$mode" != release ]; then
    # The usual Android debug key, shared by every test build on this computer.
    key="$HOME/.android/debug.keystore" alias=androiddebugkey password=android
    if [ ! -f "$key" ]; then
        mkdir -p "$(dirname "$key")"
        keytool -genkeypair -keystore "$key" -storepass "$password" -alias "$alias" \
            -keyalg RSA -keysize 2048 -validity 10950 -dname "CN=Android Debug,O=Android,C=US"
    fi
else
    key=signing/waterfall.jks alias=waterfall password="${WATERFALL_KS_PASS:-waterfall}"
fi
if [ -f "$key" ]; then
    "$tools/apksigner" sign --ks "$key" --ks-pass "pass:$password" --ks-key-alias "$alias" --v4-signing-enabled false \
        --out "$apk" "$work/aligned.apk"
else
    apk="build/Waterfall-$version-unsigned.apk"
    cp "$work/aligned.apk" "$apk"
    echo "No $key here, so this APK is unsigned and won't install. For testing, use ./build.sh debug"
fi
echo "== done: $apk"

if [ "$mode" = install ]; then
    "$sdk/platform-tools/adb" install -r "$apk"
fi

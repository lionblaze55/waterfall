#!/usr/bin/env bash
# Runs the logic tests on a desktop JVM. Needs ../build.sh to have run, plus libandroid-json-java.
set -euo pipefail
cd "$(dirname "$0")"
ANDROID_JAR="${ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}"
JSON_JAR="${JSON_JAR:-/usr/share/java/com.android.json.jar}"
rm -rf out && mkdir out
javac -Xlint:-options -cp "../build/classes:$ANDROID_JAR" -d out app/waterfall/launcher/*.java
# The real JSON implementation goes first so it wins over the stubs in android.jar.
CP="out:../build/classes:$JSON_JAR:$ANDROID_JAR"
java -cp "$CP" app.waterfall.launcher.PrefsTest
java -cp "$CP" app.waterfall.launcher.SearchTest
java -cp "$CP" app.waterfall.launcher.LineArtTest
java -cp "$CP" app.waterfall.launcher.LayoutTest
java -cp "$CP" app.waterfall.launcher.ArcticonsTest
java -cp "$CP" app.waterfall.launcher.WeatherTest
java -cp "$CP" app.waterfall.launcher.UpdatesTest

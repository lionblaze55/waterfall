#!/usr/bin/env bash
# Times search, the matcher, quick answers and line tracing on a desktop JVM (see Bench.java).
# Needs ../build.sh to have run. Not part of tools/check.sh: timings vary from machine to machine.
set -euo pipefail
cd "$(dirname "$0")"
ANDROID_JAR="${ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}"
JSON_JAR="${JSON_JAR:-/usr/share/java/com.android.json.jar}"
rm -rf out && mkdir out
javac -Xlint:-options -cp "../build/classes:$ANDROID_JAR" -d out app/waterfall/launcher/*.java
java -cp "out:../build/classes:$JSON_JAR:$ANDROID_JAR" app.waterfall.launcher.Bench

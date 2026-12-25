#!/usr/bin/env bash
# Waterfall Launcher
# SPDX-License-Identifier: GPL-3.0-or-later
#
# Runs the logic tests in app/src/test on this computer. Run ./build.sh debug first: this tests the
# code it compiled.
#
#   tools/test.sh             all of them
#   tools/test.sh PrefsTest   just one class (or several)
#
# Needs JUnit and Android's JSON code: sudo apt install junit4 libandroid-json-java
set -euo pipefail
cd "$(dirname "$0")/.."

jars="${TEST_JARS:-/usr/share/java}"
platform=$(sed -n 's/^PLATFORM=\([0-9]*\).*/\1/p' build.sh)
# Android's JSON comes before android.jar, whose classes are empty shells that only throw errors.
libs="build/work/classes:$jars/junit4.jar:$jars/hamcrest-core.jar:$jars/com.android.json.jar"
libs="$libs:${ANDROID_HOME:-$HOME/Android/Sdk}/platforms/android-$platform/android.jar"

rm -rf build/work/tests
mkdir -p build/work/tests
javac --release 17 -encoding UTF-8 -Xlint:-options -cp "$libs" -d build/work/tests \
    $(find app/src/test/java -name '*.java')

if [ $# = 0 ]; then
    set -- $(cd app/src/test/java/app/waterfall/launcher && ls *Test.java | sed 's/\.java$//')
fi
java -cp "build/work/tests:$libs" org.junit.runner.JUnitCore "${@/#/app.waterfall.launcher.}"

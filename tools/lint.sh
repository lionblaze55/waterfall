#!/usr/bin/env bash
# Waterfall Launcher
# SPDX-License-Identifier: GPL-3.0-or-later
#
# Runs Android lint, Google's own check for mistakes in Android code: features used on versions of
# Android that don't have them, missing permissions, leaks. Fails if it finds an error. A warning is
# worth reading. app/lint.xml lists the checks Waterfall turns off, and why.
#
# Run ./build.sh debug first. Needs the SDK's command-line tools: sdkmanager "cmdline-tools;latest"
set -euo pipefail
cd "$(dirname "$0")/.."

sdk="${ANDROID_HOME:-$HOME/Android/Sdk}"
platform=$(sed -n 's/^PLATFORM=\([0-9]*\).*/\1/p' build.sh)

# Lint wants a description of the project that names every source file.
project=build/work/lint-project.xml
{
    echo "<project>"
    echo "  <root dir=\"$PWD\" />"
    echo "  <sdk dir=\"$sdk\" />"
    echo "  <module name=\"app\" android=\"true\" library=\"false\" compile-sdk-version=\"$platform\">"
    echo "    <manifest file=\"app/src/main/AndroidManifest.xml\" />"
    echo "    <resource file=\"app/src/main/res\" />"
    find app/src/main/java build/work/gen -name '*.java' | sort | sed 's|.*|    <src file="&" />|'
    echo "  </module>"
    echo "</project>"
} > "$project"

"$sdk/cmdline-tools/latest/bin/lint" --quiet --exitcode --config app/lint.xml \
    --sdk-home "$sdk" --project "$project"

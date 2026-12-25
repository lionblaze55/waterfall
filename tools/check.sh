#!/usr/bin/env bash
# Waterfall Launcher
# SPDX-License-Identifier: GPL-3.0-or-later
#
# Everything to run before committing, in one go: build the app, run the tests and Android's own
# checks, and make sure the docs and website still match the code. Stops at the first problem.
#
#   tools/check.sh            normal check
#   tools/check.sh --release  also checks that version numbers and changelogs line up
#
# Needs what README.md lists under "Building it yourself", plus python3 and python3-markdown. The
# screen tests aren't included because they need a phone or emulator: ./gradlew connectedDebugAndroidTest
set -euo pipefail
cd "$(dirname "$0")/.."

step() { printf '\n\033[1m== %s\033[0m\n' "$1"; }

step "build, tests and Android lint"
./gradlew assembleDebug assembleRelease testDebugUnitTest lintDebug

step "docs"
python3 tools/check_docs.py "$@"

step "website"
python3 site/build.py --check

step "all checks passed"

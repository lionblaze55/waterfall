#!/usr/bin/env bash
# Waterfall Launcher
# SPDX-License-Identifier: GPL-3.0-or-later
#
# Everything to run before committing, in one go: build the app, run the tests and Android lint, and
# make sure the docs and website still match the code. Stops at the first problem.
#
#   tools/check.sh            normal check
#   tools/check.sh --release  also checks that version numbers and changelogs line up
#
# docs/wiki/Building-from-source.md lists what it needs. tools/screens.py isn't included because it
# needs a phone or emulator.
set -euo pipefail
cd "$(dirname "$0")/.."

step() { printf '\n\033[1m== %s\033[0m\n' "$1"; }

step "build"
./build.sh debug

step "tests"
tools/test.sh

step "Android lint"
tools/lint.sh

step "docs"
python3 tools/check_docs.py "$@"

step "website"
python3 site/build.py --check

step "all checks passed"

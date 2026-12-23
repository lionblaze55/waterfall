#!/usr/bin/env bash
# Waterfall Launcher
# SPDX-License-Identifier: GPL-3.0-or-later
#
# Everything to run before committing, in one go: build the APK, run the tests, run the lint
# checks, and check the website was rebuilt from its sources. Stops at the first step that fails.
#
#   tools/check.sh            normal check
#   tools/check.sh --release  also checks that version numbers and changelogs line up
#
# Needs the same packages as build.sh, plus libandroid-json-java for the tests, python3, and
# python3-markdown for the website.
set -euo pipefail
cd "$(dirname "$0")/.."

step() { printf '\n\033[1m== %s\033[0m\n' "$1"; }

step "build"
./build.sh

step "tests"
tests/run.sh

step "lint"
python3 tools/lint.py "$@"

step "website"
python3 site/build.py --check

step "all checks passed"

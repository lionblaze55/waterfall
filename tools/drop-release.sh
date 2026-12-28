#!/usr/bin/env bash
# Waterfall Launcher
# SPDX-License-Identifier: GPL-3.0-or-later
#
# Publishes the current version as a GitHub release, from a build signed on this machine.
#
#   tools/drop-release.sh
#
# 1. Runs every check (tools/check.sh --release) and builds the APK with the release key (build.sh).
# 2. Force-pushes the APK to the apk-drop branch, with its version and the main commit it was
#    built from.
# 3. The "Publish APK" workflow on that branch (tools/publish-apk.yml, copied there by this
#    script) creates the release v<version> with notes from CHANGELOG.md.
#
# Run it after the version bump is pushed to main. A version that already has a release is
# skipped, so running it twice is harmless. The signing key never leaves this machine.
set -euo pipefail
cd "$(dirname "$0")/.."

version=$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' app/src/main/AndroidManifest.xml)
commit=$(git rev-parse HEAD)
if [ -n "$(git status --porcelain)" ]; then
    echo "Commit or stash your changes first, so the release matches a commit on main." >&2
    exit 1
fi
if [ ! -f signing/waterfall.jks ]; then
    echo "The release key, signing/waterfall.jks, isn't here. See docs/wiki/Releasing.md." >&2
    exit 1
fi
if [ "$(git ls-remote origin refs/heads/main | cut -f1)" != "$commit" ]; then
    echo "Push to main first (git push), so the release points at a commit GitHub has." >&2
    exit 1
fi

tools/check.sh --release
./build.sh

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mkdir -p "$work/release" "$work/.github/workflows"
cp "build/Waterfall-$version.apk" "$work/release/"
echo "$version" > "$work/release/version.txt"
echo "$commit" > "$work/release/commit.txt"
cp tools/publish-apk.yml "$work/.github/workflows/publish-apk.yml"

remote=$(git remote get-url origin)
name=$(git config user.name)
email=$(git config user.email)
(
    cd "$work"
    git init -q -b apk-drop
    git add -A
    git -c user.name="$name" -c user.email="$email" commit -q -m "Waterfall $version (built from $commit)"
    git push -q -f "$remote" apk-drop:apk-drop
)
echo "Pushed Waterfall $version to apk-drop; the Publish APK workflow will release it."

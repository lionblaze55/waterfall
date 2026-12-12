#!/usr/bin/env python3
# Waterfall Launcher
# SPDX-License-Identifier: GPL-3.0-or-later
"""Starts a new version: bumps the version everywhere it is written down.

    python3 tools/bump_version.py 1.8.0

This:
  - sets VERSION_NAME and increases VERSION_CODE by one in build.sh
  - does the same in app/build.gradle
  - adds an empty "## 1.8.0 (16)" section at the top of CHANGELOG.md
  - creates fastlane/metadata/android/en-US/changelogs/16.txt for F-Droid

Then fill in the two changelogs and run `tools/check.sh --release`, which fails until both have
real text. RELEASING.md has the full list of release steps.
"""
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PLACEHOLDER = 'Describe the changes in this release.'


def edit(path, pattern, repl):
    p = os.path.join(ROOT, path)
    s = open(p, encoding='utf-8').read()
    new, n = re.subn(pattern, repl, s, count=1, flags=re.M)
    if n != 1:
        sys.exit(f'{path}: could not find {pattern!r}')
    open(p, 'w', encoding='utf-8').write(new)


def main():
    if len(sys.argv) != 2 or not re.fullmatch(r'\d+\.\d+\.\d+', sys.argv[1]):
        sys.exit('usage: tools/bump_version.py X.Y.Z')
    name = sys.argv[1]
    build = open(os.path.join(ROOT, 'build.sh'), encoding='utf-8').read()
    old_name = re.search(r'^VERSION_NAME="([^"]+)"', build, re.M).group(1)
    old_code = int(re.search(r'^VERSION_CODE="(\d+)"', build, re.M).group(1))
    if [int(x) for x in name.split('.')] <= [int(x) for x in old_name.split('.')]:
        sys.exit(f'{name} is not newer than the current version {old_name}')
    code = old_code + 1

    edit('build.sh', r'^VERSION_NAME="[^"]+"', f'VERSION_NAME="{name}"')
    edit('build.sh', r'^VERSION_CODE="\d+"', f'VERSION_CODE="{code}"')
    edit('app/build.gradle', r'versionCode \d+', f'versionCode {code}')
    edit('app/build.gradle', r'versionName "[^"]+"', f'versionName "{name}"')
    # The new section goes above the first existing "## " heading.
    edit('CHANGELOG.md', r'^## ', f'## {name} ({code})\n\n- {PLACEHOLDER}\n\n## ')

    fl = os.path.join(ROOT, 'fastlane', 'metadata', 'android', 'en-US', 'changelogs', f'{code}.txt')
    with open(fl, 'w', encoding='utf-8') as f:
        f.write(f'• {PLACEHOLDER}\n')

    print(f'{old_name} ({old_code}) -> {name} ({code})')
    print('Now write the release notes in CHANGELOG.md and')
    print(f'  {os.path.relpath(fl, ROOT)}  (500 characters at most)')
    print('then run: tools/check.sh --release')


if __name__ == '__main__':
    main()

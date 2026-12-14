#!/usr/bin/env python3
"""Prints the GitHub release notes for a version, made from its CHANGELOG.md section.

    python3 tools/release_notes.py 1.8.1 build/Waterfall-1.8.1.apk

The notes are: the section's title as a tagline, its bullet points (each joined onto one line,
because GitHub keeps line breaks), how to install, and the APK's SHA-256. The release workflow
(.github/workflows/release.yml) uses this; you can also run it to preview the notes.
"""
import hashlib
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def section(changelog, name):
    """Returns the title after the colon and the bullet lines of the "## name (code)" section."""
    match = re.search(r'^## ' + re.escape(name) + r' \(\d+\)(?:: *([^\n]*))?\n(.*?)(?=^## |\Z)',
                      changelog, re.M | re.S)
    if not match:
        sys.exit(f'CHANGELOG.md has no "## {name} (...)" section')
    title = (match.group(1) or '').strip()
    bullets = []
    for line in match.group(2).strip().splitlines():
        if line.startswith('- '):
            bullets.append(line)
        elif line.strip() and bullets:
            bullets[-1] += ' ' + line.strip()  # a wrapped line belongs to the bullet above
    return title, bullets


def main():
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    name, apk = sys.argv[1], sys.argv[2]
    with open(os.path.join(ROOT, 'CHANGELOG.md'), encoding='utf-8') as f:
        title, bullets = section(f.read(), name)
    with open(apk, 'rb') as f:
        sha = hashlib.sha256(f.read()).hexdigest()

    if title:
        print(title[0].upper() + title[1:] + '.')
        print()
    print('\n'.join(bullets))
    print()
    print(f'Install **{os.path.basename(apk)}** below. It updates earlier versions in place and keeps '
          'your setup.')
    print()
    print(f'SHA-256: `{sha}`')


if __name__ == '__main__':
    main()

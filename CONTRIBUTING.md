# Contributing to Waterfall

Thank you for helping. Bug reports, translations, fixes and new features are all welcome.

## Reporting a bug

Please include:

- phone model and Android version;
- Waterfall version (at the bottom of Waterfall's settings);
- what you did, what you expected and what happened;
- a screenshot if it's a visual problem.

## Before writing code

For anything bigger than a small fix, open an issue first and describe what you want to change.
That avoids work on something that doesn't fit the project.

Waterfall aims to stay **small, fast and private**. Changes are much more likely to be accepted
when they:

- add no libraries or build-time downloads (the project builds from Debian packages alone);
- add no internet permission, analytics or tracking of any kind;
- work in animation-free mode and on slow phones;
- keep settings to a minimum: a good default beats an option.

## Getting started

1. Build and run the tests as described in [README.md](README.md#build).
2. Read [ARCHITECTURE.md](ARCHITECTURE.md). It explains how the pieces fit and where to start
   for common changes.

## Code style

- Java 8, four-space indent, lines up to about 120 characters. Match the code around you.
- Views are built in code, not XML.
- APIs newer than 23 go through reflection with an `SDK_INT` check and a `try`/`catch`, and a
  comment naming the real API.
- Every new class gets a doc comment saying what it is for; non-obvious methods too. Numbers that
  change behaviour get a short comment saying why.
- Slow work (disk, other apps' resources, queries) runs on `WaterfallApp.io`, never on the main
  thread.
- New files start with the licence header used by the other files:
  `SPDX-License-Identifier: GPL-3.0-or-later`.

## Testing

Run `tests/run.sh` before sending a change. If you change logic that can be tested on the desktop
JVM (preferences, search, backups, the icon tracer), add or update a test. For UI changes, say in
your pull request which phones and Android versions you tried it on, including animation-free
mode.

## Code from other projects

Only GPL-3.0-compatible code can be included. If you adapt code from another project, say so at
the top of the file (project, file, commit) and add it to [NOTICE.md](NOTICE.md). Waterfall shares
no code or artwork with Niagara Launcher and must not: please don't copy its assets or decompiled
code.

## Translations

The UI text currently lives in the Java sources. Moving it into `res/values/strings.xml` is the
first step towards translations, and a welcome contribution.

## The wiki

User documentation lives in `docs/wiki/` and is written for GitHub's wiki (`[[Page name]]`
links). To publish it, copy the files into the wiki's own git repository. Please update the wiki
page that a change affects in the same pull request.

## Licence

By contributing you agree that your contribution is licensed under the GNU GPL version 3 or
later, like the rest of Waterfall's own code.

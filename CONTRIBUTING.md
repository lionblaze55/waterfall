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

- add no libraries to the app (the tests may use them);
- add no analytics or tracking of any kind, and use the internet for nothing but the update check;
- work in animation-free mode and on slow phones;
- keep settings to a minimum: a good default beats an option.

## Getting started

The [Developer guide](https://lionblaze55.github.io/waterfall/wiki/Developer-guide.html) takes you from installing the tools to making a
first change, and has the rules the code and its comments follow. New files start with the licence
header the other files have: `SPDX-License-Identifier: GPL-3.0-or-later`.

## Testing

Run `tools/check.sh` before sending a change; GitHub runs it on every pull request too, along with
the screen tests. If you change logic that doesn't need a running Android (preferences, search,
backups, weather, the icon tracer), add or update a test in `app/src/test`. For UI changes, say in
your pull request which phones and Android versions you tried it on, including animation-free mode.
[Testing and debugging](https://lionblaze55.github.io/waterfall/wiki/Testing-and-debugging.html) has more.

## Code from other projects

Only GPL-3.0-compatible code can be included. If you adapt code from another project, say so at
the top of the file (project, file, commit) and add it to [NOTICE.md](NOTICE.md). Waterfall shares
no code or artwork with Niagara Launcher and must not: please don't copy its assets or decompiled
code.

## Translations

The UI text is still in the Java code. Moving it into `strings.xml` is the first step towards
translations, and a welcome contribution.
[Common changes](https://lionblaze55.github.io/waterfall/wiki/Common-changes.html#move-text-so-it-can-be-translated) shows how.

## The wiki

User and developer documentation lives in `docs/wiki/` and is shown on the website
(`[[Page name]]` makes a link). Please update the wiki page that a change affects in the same pull
request. `tools/check.sh` catches links to missing pages and names that no longer exist in the code.

## The website

The website in `docs/` is generated. The front page's words are in `site/src/index.html` and the looks
in `style.css`; the wiki and changelog pages come from `docs/wiki/` and `CHANGELOG.md`. Edit those, then run `python3 site/build.py`. [site/README.md](site/README.md) says
where everything is. `tools/check.sh` fails if the page wasn't rebuilt after a change. GitHub Pages
serves the `docs/` folder of `main`.

## Licence

By contributing you agree that your contribution is licensed under the GNU GPL version 3 or
later, like the rest of Waterfall's own code.

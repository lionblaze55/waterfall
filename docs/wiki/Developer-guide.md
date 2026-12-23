# Developer guide

Start here if you want to change Waterfall's code. It's a small project on purpose: plain Java, no
libraries, about 11,000 lines in one package. You can read your way around it in an afternoon.

## Get set up

On Debian or Ubuntu:

```sh
sudo apt install default-jdk-headless aapt apksigner zipalign dalvik-exchange \
     libandroid-23-java libandroid-json-java zip python3 python3-markdown
git clone https://github.com/lionblaze55/waterfall.git
cd waterfall
tools/check.sh
```

`tools/check.sh` builds the APK, runs the tests, runs the lint checks and checks the website is up
to date. If it ends with "all checks passed", you're ready. The APK is in `build/`.

To try it on a phone with USB debugging on:

```sh
adb install -r build/Waterfall-*.apk
```

Your first build creates a signing key in `signing/`. If the phone already has the official
Waterfall installed, Android won't install yours over it (different key): uninstall it first, or
use a second phone.

## Read these first

1. [ARCHITECTURE.md](https://github.com/lionblaze55/waterfall/blob/main/ARCHITECTURE.md): how the
   pieces fit together, in about ten minutes.
2. [[Code tour]]: what happens, class by class, when you press home, search, pick an app, get a
   notification or change a setting.
3. The doc comment at the top of whichever class you're changing. Every class has one, and the
   tricky methods explain themselves step by step.

## The rules of the house

- **No libraries, almost no network.** Only the Android framework, `org.json` and the Java
  standard library. The only network use is `Updates` asking GitHub for the latest
  release and `UpdateInstaller` downloading it.
- **Java 8, compiled against API 23.** Newer Android APIs are reached through reflection, guarded by
  an `SDK_INT` check and a `try`/`catch`, with a comment naming the real API.
- **Views in code.** No layout XML. Screens are built in methods like `HomeActivity.buildUi`.
- **Slow work off the main thread.** Disk, other apps' resources and queries run on
  `WaterfallApp.io`; results come back with `WaterfallApp.main.post(...)`.
- **Works in animation-free mode.** Check `look.lite` before animating, and test with it on.
- **Clear before clever.** Make code faster only to fix something people would notice on a slow
  phone, or that `tests/bench.sh` measures, and in a form the next person can follow. A comment
  says what it avoids. If it needs locks or flags shared between threads, find a simpler way or
  leave it out.
- **Explain the non-obvious.** Every class gets a doc comment. Numbers that change behaviour get a
  comment saying why they are what they are.

`tools/lint.py` enforces the mechanical parts of this: see [[Testing and debugging]].

## Where things are

| Path | What's there |
| --- | --- |
| `app/src/main/java/app/waterfall/launcher/` | All the code, one package |
| `app/src/main/res/` | The app icon, the themes, a few strings and the screen-lock service config |
| `app/src/main/assets/arcticons/` | The built-in icon set, in a compact binary format |
| `tests/` | Logic tests that run on a desktop JVM |
| `tools/` | Build helpers: `check.sh`, `lint.py`, `bump_version.py`, the Arcticons converter |
| `docs/*.html`, `docs/wiki/*.html`, `docs/fonts/` | The website and its fonts, served by GitHub Pages. Generated: don't edit by hand |
| `site/` | The website's sources: words in `src/index.html`, looks in `src/style.css`. `build.py` puts them together and turns the wiki and changelog into pages; `site/README.md` says where to change what |
| `docs/wiki/` | This wiki |
| `fastlane/` | Store listing text for F-Droid |

## Find your way to a change

| I want to… | Read |
| --- | --- |
| understand one subsystem | [[How the home screen works]], [[How search works]], [[How icons work]], [[How data is stored]] |
| make a common change | [[Common changes]]: settings, gesture actions, quick answers, search engines, glyphs, tests |
| look up a term | [[Glossary]] |
| put out a release | [RELEASING.md](https://github.com/lionblaze55/waterfall/blob/main/RELEASING.md) |
| send a change | [CONTRIBUTING.md](https://github.com/lionblaze55/waterfall/blob/main/CONTRIBUTING.md) |

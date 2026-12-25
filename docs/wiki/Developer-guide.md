# Developer guide

Start here if you want to change Waterfall's code. It's a small project on purpose: plain Java, no
libraries, about 12,500 lines in one package. You can read your way around it in an afternoon.

## Get set up

Open the project in Android Studio and press Run: [[Building from source]] has the steps, and the
command-line version. The debug build installs beside the Waterfall you normally use, with its own
settings, so you can try anything.

Before sending a change, run `tools/check.sh`. If it ends with "all checks passed", you're ready.

## Read these first

1. [ARCHITECTURE.md](https://github.com/lionblaze55/waterfall/blob/main/ARCHITECTURE.md): how the
   pieces fit together, in about ten minutes.
2. [[Code tour]]: what happens, class by class, when you press home, search, pick an app, get a
   notification or change a setting.
3. The comment at the top of whichever class you're changing. Every class has one, and the
   tricky methods explain themselves step by step.

## The rules of the house

- **No libraries, almost no network.** Only the Android framework, `org.json` and the Java
  standard library. The only network use is `Updates` asking GitHub for the latest
  release and `UpdateInstaller` downloading it.
- **New Android features sit behind a version check.** Waterfall runs on Android 8 and up, so
  anything newer goes inside `if (Build.VERSION.SDK_INT >= …)`. Android lint catches a missing one.
- **Views in code.** No layout XML. Screens are built in methods like `HomeActivity.buildUi`.
- **Slow work off the main thread.** Disk, other apps' resources and queries run on
  `WaterfallApp.io`; results come back with `WaterfallApp.main.post(...)`.
- **Works in animation-free mode.** Check `look.lite` before animating, and test with it on.
- **Clear before clever.** Make code faster only to fix something people would notice on a slow
  phone, and in a form the next person can follow. A comment
  says what it avoids. If it needs locks or flags shared between threads, find a simpler way or
  leave it out.
- **Explain the non-obvious.** Every class gets a doc comment. Numbers that change behaviour get a
  comment saying why they are what they are.

## Where things are

| Path | What's there |
| --- | --- |
| `app/src/main/java/app/waterfall/launcher/` | All the code, one package |
| `app/src/main/res/` | The app icon, the themes, a few strings and the screen-lock service config |
| `app/src/main/assets/arcticons/` | The built-in icon set, in a compact binary format |
| `app/src/test/` | Tests for the logic, run on your computer |
| `app/src/androidTest/` | Tests that open the screens, run on an emulator or phone |
| `app/build.gradle.kts` | The version number, which Android versions are supported, signing, the test libraries |
| `tools/` | Scripts: `check.sh`, `check_docs.py`, `bump_version.py`, releasing, the Arcticons converter |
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

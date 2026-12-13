# Testing and debugging

## One command

```sh
tools/check.sh            # build, tests, lint, website up to date
tools/check.sh --release  # also checks versions and release notes
```

GitHub runs the same command on every push and pull request (`.github/workflows/check.yml`) and
keeps the test APK for seven days.

## Tests

`tests/run.sh` compiles the classes in `tests/app/waterfall/launcher/` against the built app and runs
them on a desktop JVM. It needs `./build.sh` to have run first. Each test prints one line per check
(`ok` or `FAIL`) and exits non-zero on failure.

| Test | Covers |
| --- | --- |
| `PrefsTest` | Favorites and folders: adding, moving, folders, saving and reloading |
| `SearchTest` | Fuzzy matching and ranking, the calculator, timers, phone numbers |
| `LineArtTest` | Tracing generated line icons |
| `LayoutTest` | Block order on the home screen, including repairing damaged layouts |
| `ArcticonsTest` | Reading `icons.bin` and the appfilter |

These cover the logic that is easiest to break without noticing. Everything that needs a running
Android (views, gestures, notifications, widgets) is checked by hand on a phone; `RELEASING.md` has
the list.

## Speed

`tests/bench.sh` times search on every keystroke over 600 app names, the matcher's worst cases,
quick answers and line tracing. It isn't part of the check, because timings vary between machines;
run it before and after changing search or icon code. A slow phone is roughly 5 to 20 times slower
than a desktop, so a keystroke should stay well under a millisecond there (about 0.06 ms today).

## Lint

`tools/lint.py` checks the things a compiler doesn't:

- **Errors:** missing licence headers; classes without a doc comment; unused imports; tabs and
  trailing spaces; broken `[[wiki links]]` and relative Markdown links; comments that mention a
  `Class.member` or `{@link}` that no longer exists. With `--release`, versions that don't match
  and release notes that are missing, too long or still the placeholder.
- **Warnings:** long methods without a single comment, lines over 120 characters, `TODO`/`FIXME`.
- **Website and scripts:** tabs, trailing spaces and long lines in `site/`, `tools/`, `tests/*.sh`
  and `build.sh` are checked the same way, so they stay as easy to edit as the app code.

Warnings don't fail the check, but are worth a look when touching that code.

## Debug builds

```sh
DEBUG=1 ./build.sh
```

makes `Waterfall-<version>-debug.apk`, marked debuggable. It's signed with the same key, so it
installs over a normal build and keeps your setup. With it you can read Waterfall's private files:

```sh
adb shell run-as app.waterfall.launcher ls files cache shared_prefs
adb shell run-as app.waterfall.launcher cat shared_prefs/waterfall.xml
```

`waterfall.xml` holds every setting and the favorites (see [[How data is stored]]). Don't publish
debug builds.

## Crashes

Waterfall writes no logs of its own. Android logs every crash with its stack trace:

```sh
adb logcat -b crash
adb logcat AndroidRuntime:E '*:S'
```

When a crash happens on someone else's phone, ask them to export a backup (it has their settings but
not their app list) and say what they were doing.

## Useful adb commands

| Command | Does |
| --- | --- |
| `adb install -r Waterfall-*.apk` | Install over the existing version |
| `adb shell am start -a android.intent.action.MAIN -c android.intent.category.HOME` | Go to the home screen |
| `adb shell am force-stop app.waterfall.launcher` | Restart Waterfall from scratch |
| `adb shell cmd package set-home-activity app.waterfall.launcher/.HomeActivity` | Make it the home app |
| `adb shell dumpsys gfxinfo app.waterfall.launcher` | Frame times, for checking smoothness |
| `adb shell dumpsys meminfo app.waterfall.launcher` | Memory use |
| `adb shell pm clear app.waterfall.launcher` | Wipe all data (back up first) |

## Things that are easy to get wrong

- **Main thread:** loading apps, drawing icons, reading icon packs and writing backups all run on
  `WaterfallApp.io`. Views must only be touched on the main thread (`app.main.post`).
- **Saving on the way out:** `SharedPreferences.apply()` looks free, but Android waits in the
  activity's `onStop` until the file is written and synced. Anything saved as an app is launched
  (like `Usage`) is written with `commit()` on `WaterfallApp.saves`, which runs saves in order.
- **Low-end phones:** animation-free mode turns itself on for phones that report low RAM, allow
  apps 128 MB or less, or have animations switched off. Check new animations and caches in that
  mode too, and keep work out of `onDraw` and `getView`, which run for every frame and every row.
- **Recycled rows:** the app list reuses rows while scrolling. Anything finished later (an icon) must
  check that the row still shows the same app; see `IconCache.bind`.
- **Android versions:** the app runs on Android 8 (API 26) and newer, but compiles against the
  API 23 platform, the only one Debian packages. Anything newer than API 23 is reached through
  reflection or a hard-coded constant, and anything newer than API 26 must also be guarded with a
  `Build.VERSION.SDK_INT` check.
- **`icons.bin` must stay uncompressed** in the APK (`aapt2 -0 bin` in `build.sh`), or the built-in
  icons fail to load.

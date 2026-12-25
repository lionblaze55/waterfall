# Testing and debugging

## One command

```sh
tools/check.sh            # build, tests, Android lint, docs and website up to date
tools/check.sh --release  # also checks versions and release notes
```

GitHub runs the same command on every push and pull request (`.github/workflows/check.yml`), plus
`tools/screens.py` on an emulator, and keeps the test APK for seven days.

## Tests

**Logic tests**, in `app/src/test`, run on your computer in a few seconds:

```sh
./build.sh debug            # the tests use the code this compiles
tools/test.sh               # all of them
tools/test.sh PrefsTest     # just one
```

| Test | Covers |
| --- | --- |
| `PrefsTest` | Favorites and folders, and saving settings to a file and back |
| `AutoBackupTest` | Which changes are worth a new backup |
| `LayoutTest` | Block order on the home screen, and what a reset keeps |
| `SearchTest`, `UsageTest` | Matching and ranking apps |
| `CalculatorTest` | Sums, timers and phone numbers |
| `WeatherTest` | Reading each weather app's messages; units, labels and icons |
| `UpdatesTest` | Comparing versions and reading GitHub's answer |
| `LineArtTest`, `ArcticonsTest`, `IconCacheTest` | Traced icons, the built-in icon file, the cache size |

**Screen checks**, in `tools/screens.py`, install the test version on a connected phone or emulator,
open the home screen, search, the app list and settings, and press things:

```sh
tools/screens.py              # all of them, a few minutes
tools/screens.py settings     # just one
```

They catch crashes and screens that don't open. How things look and feel, notifications, media and
widgets are still checked by hand on a phone; `RELEASING.md` has the list.

## Lint

Android lint looks for mistakes in the code: a feature used on a version of Android that doesn't
have it, a missing permission, a leak. `tools/lint.sh` runs it. An error fails the check and says what
to do. `app/lint.xml` lists the few checks Waterfall turns off, each with its reason.

`tools/check_docs.py` does the same for the documentation: links to pages that don't exist, comments
and wiki pages that name a `Class.member` that has been renamed, classes missing from the README's
table, and, with `--release`, version numbers and release notes that don't line up.

## Debug builds

`./build.sh install` builds a debug version and installs it on the connected phone. It is a separate app
(`app.waterfall.launcher.debug`, called "Waterfall debug"), so it doesn't share the settings of the
Waterfall you use. You can read its private files:

```sh
adb shell run-as app.waterfall.launcher.debug ls files cache shared_prefs
adb shell run-as app.waterfall.launcher.debug cat shared_prefs/waterfall.xml
```

To step through the code, open Android Studio, choose **File → Profile or Debug APK**, and pick
`build/Waterfall-<version>-debug.apk`.

`waterfall.xml` holds every setting and the favorites (see [[How data is stored]]). Don't publish
debug builds: they are slower, and anyone with a cable can read their files.

## Crashes

Waterfall writes no logs of its own. Android logs every crash with its stack trace:

```sh
adb logcat -b crash
adb logcat AndroidRuntime:E '*:S'
```

When a crash happens on someone else's phone, ask them to export a backup (it has their settings but
not their app list) and say what they were doing.

## Useful adb commands

These name the real app; for the debug build, use `app.waterfall.launcher.debug`.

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
- **Android versions:** the app runs on Android 8 (API 26) and newer. Anything newer than that goes
  inside `if (Build.VERSION.SDK_INT >= …)`; lint fails the build if you forget.
- **`icons.bin` must stay uncompressed** in the APK (`-0 bin` in `build.sh`), or the
  built-in icons fail to load.

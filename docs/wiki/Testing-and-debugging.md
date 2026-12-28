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
widgets are still checked by hand on a phone; [[Releasing]] has the list.

A slow emulator can fail a check for no good reason. Run the one that failed again by itself before you
look for a bug. If `adb logcat -d | grep "ANR in"` shows Waterfall next to Android's own apps, the
emulator was too slow and Android closed it. Never run the script twice at the same time.

## Lint

Android lint looks for mistakes in the code: a feature used on a version of Android that doesn't
have it, a missing permission, a leak. `tools/lint.sh` runs it. An error fails the check and says what
to do. `app/lint.xml` lists the few checks Waterfall turns off, each with its reason.

`tools/check_docs.py` does the same for the documentation. It finds links to pages that don't exist,
files, classes and methods that a comment or page mentions but that are gone, classes missing from the
table in [[Architecture]], setting keys missing from [[How data is stored]], and, with `--release`,
version numbers and release notes that don't line up.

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

## Where to look

Start from what you can see. [[Code tour]] then follows what happens step by step.

| What's wrong | Look at |
| --- | --- |
| A setting has no effect, or only after a restart | Is it saved with `Prefs.put`? Is the same key and default used where it's read? `HomeActivity.onResume` decides whether to rebuild |
| An app is missing or listed twice | `AppRepo.load`; `Prefs.hidden` |
| An icon is wrong, old or missing | `IconCache.load`, then `render` or `renderLines`. Changing the icon style and back clears the saved ones |
| Search finds the wrong thing first | `DrawerAdapter.rank`, `FuzzyScore`, `Usage.boost` |
| A quick answer appears when it shouldn't | `SearchExtras.top` and the matching method in `Calculator` |
| A swipe or tap does nothing, or the wrong thing | `GestureRoot`, then `HomeActivity.canSwipe`. On a favorite: `FavRow.onTouchEvent` |
| Sliding from the letters picks the wrong app | `ThumbPicker` |
| No notification previews or dots | `NotifService.reloadNow` decides which ones count |
| Music controls missing or stuck | `MediaWatcher.pick` |
| Weather missing or old | `Weather.parse`; send a test message, as in [[How weather and updates work]] |
| Text is hidden behind a bar or the keyboard | `HomeActivity.applyInsets` |
| A widget won't add, or comes back empty | `HomeActivity.onActivityResult`, `HomeBlocks` |
| Backups don't run | `AutoBackup.schedule` and `AutoBackup.run`; the error is stored in `backup_error` and shown in settings |
| The update popup doesn't come | `Updates.checkIfDue` |
| Scrolling stutters | Something slow on the main thread: look for work in `DrawerAdapter.getView` or an `onDraw` |
| It only happens on one brand of phone | Phone makers change Android. Ask for a crash log, and look for a `catch` that hides the problem |

When reading isn't enough, add `android.util.Log.d("Waterfall", "got here: " + value)`, run
`./build.sh install`, and watch with `adb logcat -s Waterfall`. Take the lines out again before
committing.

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

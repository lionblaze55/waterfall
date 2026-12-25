# Waterfall architecture

This is a map of the code for people who want to change it. It explains how the pieces fit
together; the details are in the doc comments on each class. For building and testing, see
[README.md](README.md). For contributing, see [CONTRIBUTING.md](CONTRIBUTING.md).

## Ground rules

- **Plain Java, no libraries.** The app uses only the Android framework (which includes `org.json`)
  and the Java standard library. Please keep it that way: there is nothing to update, nothing that
  can be abandoned, and the whole app can be read. Only the tests use libraries.
- **Compiled against the newest Android, runs on Android 8 (API 26) and up.** Call new APIs directly,
  inside an `if (Build.VERSION.SDK_INT >= …)`. Android lint fails the build if the check is missing.
  Two calls still look a method up by name because Android hides it from apps:
  `HomeActions.expandStatusBar` and `Look.colorHints`.
- **Views are built in code.** There are no layout XML files. That makes the screens easy to
  follow in one place and keeps start-up fast.
- **One package**, `app.waterfall.launcher`. Classes are package-private unless Android needs
  them to be public (activities, services, the `Application`).
- **Two threads matter.** UI work runs on the main thread. Slow work (reading other apps'
  resources, disk, calendar queries, icon drawing) runs on `WaterfallApp.io`, a pool of one or
  two background-priority threads. Results come back through `WaterfallApp.main.post(...)`.
- **Numbers.** `dp` values in view-building code are design measurements (padding, corner
  radius, text size) and are not commented one by one. Numbers that change *behaviour*
  (gesture distances, cache sizes, time windows, ranking weights) carry a comment that says
  why they are what they are.
- **Licence headers.** Every file starts with an `SPDX-License-Identifier`. Files adapted from
  KISS or Fokus also say what they were adapted from (see [NOTICE.md](NOTICE.md)).

## The big picture

```
                         WaterfallApp (process-wide state)
   ┌───────────┬──────────┬───────────┬──────────┬──────────────┬─────────┐
   Prefs      AppRepo    IconCache    NotifStore  MediaWatcher   Usage
   settings,  installed  icons in     newest      playing media  launch
   favorites, apps in    memory,      notifs per  session        counts
   widgets    every      disk, packs  app
              profile
       ▲          │           │           ▲            │
       │          ▼           ▼           │            ▼
 SettingsActivity   HomeActivity (the home screen)   NotifService
 WidgetPickerActivity   ├─ AppList      (search box and app list)
                        ├─ HomeBlocks   (header blocks and widgets)
                        ├─ HomeMenus    (pop-up cards)
                        ├─ HomeActions  (what gestures do)
                        ├─ FavDrag      (reorder favorites)
                        ├─ ThumbPicker  (pick an app from the alphabet)
                        └─ FirstRun     (welcome and default-launcher prompt)
```

### Start-up

`WaterfallApp.onCreate` builds the shared state in this order:

1. `Prefs`: reads settings, favorites, folders, hidden and renamed apps, widgets.
2. `IconCache`, `NotifStore`, `MediaWatcher`, `Usage`.
3. On a background thread: schedule automatic backups and warm up the settings-page search.
4. A receiver for wallpaper changes (text colour may need to flip).
5. `AppRepo.reload()`, and a receiver that reloads it when apps are installed or removed or a
   profile is added, removed, locked or unlocked.

`HomeActivity.onCreate` then calls `buildUi()`, which creates the whole view tree from the
current `Look`.

### Rebuild or refresh

Settings are applied by rebuilding, not by patching views:

- Every `Prefs.put(...)` bumps `Prefs.version`.
- `HomeActivity.onResume` compares that version (and a freshly resolved `Look`) with what the
  screen was built from. If anything differs, it calls `buildUi()`. If not, it only refreshes the
  clock, notifications and media.

So a new setting needs no extra wiring on the home screen: save it with `prefs.put`, read it in
`buildUi()` or `Look.from()`, and it is picked up the next time the home screen shows.

### Who tells whom

| Source | Listener | What happens |
| --- | --- | --- |
| `AppRepo` (apps installed or removed) | `HomeActivity.onAppsChanged` | `refreshAll()`: favorites and app list rebuilt |
| `NotifService` → `NotifStore` | `HomeActivity` | `syncNotifs()`: previews and dots updated |
| `MediaWatcher` | `HomeActivity` | media block shown, hidden or updated |
| `AlphabetView.Host` | `HomeActivity` | letter jumps; `ThumbPicker` for picking |
| `GestureRoot.Host`, `EdgePull` | `HomeActivity` | swipes run `HomeActions.runAction(...)` |
| `FavRow.Host` | `HomeActivity` | tap, swipe-to-menu, drag to reorder |
| Shared-preferences listener | `WaterfallApp.backupWatcher` | schedules a backup when something worth saving changed |

`HomeActivity` registers for apps in `onCreate`, and for notifications and media only between
`onStart` and `onStop`, so a hidden home screen does no work.

## The home screen

`HomeActivity` owns the window, the two modes (home and app list), the view tree, insets,
launching apps and the pop-up card slot. Seven helper classes each own one part and reach back
through a `home` field:

| Class | Owns |
| --- | --- |
| `AppList` | The app list layer: search box, list, keyboard, and what taps in it do |
| `HomeBlocks` | The blocks at the top: clock, date, glance row, media and app widgets; their order; moving them; adding widgets |
| `HomeMenus` | Pop-up cards: app menu, folders, long-press menu, rename, clock-app picker |
| `HomeActions` | The actions gestures can run: search, app list, notifications, quick settings, lock, settings |
| `FavDrag` | Dragging a favorite to reorder it |
| `ThumbPicker` | Highlighting an app under the thumb after scrubbing the alphabet; edge scrolling |
| `FirstRun` | First-launch favorites, welcome card, default-launcher and notification-access prompts |

The view tree, from the back:

```
GestureRoot (catches swipes and double-taps on empty space)
├─ home column: ScrollView → HeaderWidget blocks, WidgetFrames, FavRows
├─ AppList: search box + ListView (DrawerAdapter; list or grid rows)
├─ AlphabetView (edge strip; never covered by the other layers)
└─ Sheet (at most one pop-up card, with its scrim)
```

## Apps, search and ranking

- `AppRepo` lists launchable activities for every profile (`LauncherApps`), applies renames and
  hidden flags, and keeps a folded lower-case label on each `AppEntry` for matching.
- `Profiles` handles work profiles and the Android 15 Private Space (adapted from Fokus).
- `DrawerAdapter.setQuery` ranks apps: `FuzzyScore` (from KISS), a bonus for matching from the
  first letter, and `Usage.boost`, which grows with the log of the launch count and fades over
  about a month.
- `SearchExtras` adds quick answers above the apps: `Calculator` results, timers, phone numbers,
  web addresses, settings pages and the web search row with its dot shortcuts (from Fokus).

## Icons

`IconCache.load(app)` goes through these steps, stopping at the first that has the icon:

1. **Memory**: an `LruCache` of 32 MB, or 6 MB in animation-free mode.
2. **Disk**: `IconDiskCache`, finished PNGs in one folder per icon setup. The setup key
   includes Waterfall's version, icon size, style, pack, tint, the generate-missing switch and
   animation-free mode, so changing any of them can never show stale icons. Old folders are
   deleted. Daily calendar icons are never saved.
3. **Draw it** on a background thread, then save it to disk:
   - Built-in Arcticons: `ArcticonsPack` draws the vector shapes from
     `assets/arcticons/icons.bin`. The file is memory-mapped, not read into the heap, and only
     mappings for installed apps are kept. If the app has no Arcticon and generation is on,
     `LineArt` traces the app's own icon into lines in the same style.
   - Installed icon pack: `IconPack` reads its `appfilter.xml`.
   - Otherwise the app's own icon, optionally greyscale or themed (Android 13+).

Callers use `IconCache.bind(view, app)`, which ignores results that arrive after a list row has
been reused for another app.

### The Arcticons data

`tools/arcticons/build_assets.py` converts the upstream SVGs into `icons.bin` (format "ARC2":
one record per icon, points stored as zigzag varint deltas in 1/16 of the 48-unit icon box) and
`appfilter.txt.gz` (component → icon name). The build stores `icons.bin` uncompressed in the APK
(`noCompress` in `app/build.gradle.kts`) so it can be memory-mapped. The script's header documents
the format byte by byte; `ArcticonsTest` decodes every icon to check it.

## Notifications and media

- `NotifService` is the notification listener. It debounces bursts of changes for 120 ms, then
  hands `NotifStore` a fresh map of app → newest notifications (skipping ongoing notifications
  and group summaries that have children).
- `MediaWatcher` watches the active media sessions (this needs the same notification access). It
  shows the playing session, or the last one if it is merely paused. `MediaActions` finds the
  app's own like and save buttons among its custom actions.

## Settings, backups and storage

- `Prefs` wraps one `SharedPreferences` file. Favorites, renames and widgets are stored as JSON
  strings. Readers tolerate wrong types and malformed data, so an old or hand-edited backup can
  never crash the launcher.
- `Prefs.exportJson` / `importJson` read and write a backup: every key with its type, sorted so
  that identical settings give identical files. Widgets and the backup folder are left out of
  restores because they only make sense on the device that made them.
- `AutoBackup` writes backups to a folder the user picked through the Storage Access Framework
  (so no storage permission is needed). It is scheduled through `JobScheduler` (`BackupJob`),
  skips writing when nothing changed, and prunes to the chosen number of copies.
- `Look` resolves settings plus wallpaper into concrete colours, fonts and sizes. It is cheap and
  is compared on every resume.

## Tests

- `app/src/test`: JUnit tests for the logic (`Prefs`, search, quick answers, weather, updates, the
  line tracer, the Arcticons data). They run on your computer in seconds. Android itself isn't there,
  so `MemoryPrefs` stands in for the saved settings.
- `app/src/androidTest`: `ScreensTest` opens the home screen, search, the app list and settings on
  an emulator or phone, to catch crashes and dead screens.

`tools/check.sh` runs the first kind, Android lint, and `tools/check_docs.py`, which makes sure that
names like `HomeActions.runAction` in comments and in the wiki still exist. GitHub runs all of it on
every push, the screen tests included. See
[Testing and debugging](docs/wiki/Testing-and-debugging.md).

## Where to start for common changes

| I want to… | Look at |
| --- | --- |
| add a setting | `Prefs` (key), a line in `SettingsActivity`'s section (row), then read it where it applies |
| add a gesture action | `HomeActions.ACTION_IDS` / `ACTION_LABELS` and `runAction` |
| add a quick answer to search | `SearchExtras.top` |
| add a web search engine | `SearchExtras.ENGINES` |
| change the header | `HeaderWidget`, and `HomeBlocks` for ordering |
| change an app's long-press menu | `HomeMenus.showAppSheet` |
| change list rows | `DrawerAdapter` (app list), `FavRow` (favorites) |
| change how icons are drawn | `IconCache.render`, `ArcticonsPack`, `LineArt` |

Step-by-step recipes for these are in [Common changes](docs/wiki/Common-changes.md).

# Architecture

A map of the code: how the pieces fit together, and what every file does. The details are in the
comments at the top of each class. [[Developer guide]] has the rules the code follows, and
[[Design decisions]] says why it's built this way.

All the code is plain Java in one package, `app.waterfall.launcher`. Classes are package-private
unless Android needs them to be public (activities, services, receivers and the `Application`).

**Two threads matter.** Everything on the screen runs on the main thread. Slow work (other apps'
resources, disk, calendar queries, icon drawing) runs on `WaterfallApp.io`, one or two low-priority
background threads, and hands its result back with `WaterfallApp.main.post(...)`. Launch counts are
saved on `WaterfallApp.saves`, one at a time and in order. Update checks and downloads get a thread of
their own, because a bad connection could block the others.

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
| `WeatherReceiver`, by saving a new reading | `HomeActivity`'s `weatherWatcher` | the weather beside the clock refreshed |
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

1. **Memory**: an `LruCache` of up to 32 MB, depending on the phone, or 6 MB in animation-free mode.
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
(`-0 bin` in `build.sh`) so it can be memory-mapped. The script's header documents
the format byte by byte; `ArcticonsTest` decodes every icon to check it.

## Notifications and media

- `NotifService` is the notification listener. It debounces bursts of changes for 120 ms, then
  hands `NotifStore` a fresh map of app → newest notifications (skipping ongoing notifications
  and group summaries that have children).
- `MediaWatcher` watches the active media sessions (this needs the same notification access). It
  shows the playing session, or the last one if it is merely paused. `MediaActions` finds the
  app's own like and save buttons among its custom actions.

## Weather and updates

- `WeatherReceiver` gets weather from the person's weather app, and `Weather` reads, checks and
  formats it. Waterfall never fetches weather itself.
- `Updates` asks GitHub for the latest release at most once a day, and `UpdateInstaller` downloads it
  and hands it to Android's installer. This is the only use of the internet.

[[How weather and updates work]] has the details.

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
- `tools/screens.py`: opens the home screen, search, the app list and settings on an emulator or
  phone, to catch crashes and dead screens.

`tools/check.sh` runs the first kind, Android lint, and `tools/check_docs.py`, which makes sure that
names like `HomeActions.runAction` in comments and in the wiki still exist. GitHub runs all of it on
every push, the screen tests included. See
[[Testing and debugging]].

## Every file

They are all in `app/src/main/java/app/waterfall/launcher/`.

| File | What it does |
| --- | --- |
| `WaterfallApp` | Shared state: settings, apps, icons, notifications, media, background threads |
| `HomeActivity` | The home screen: the window, the favorites, switching to the app list, opening apps |
| `AppList` | The app list layer: the search box, the list and the keyboard |
| `HomeBlocks` | The blocks and widgets at the top: their order, moving them, adding widgets |
| `HomeMenus` | Pop-up cards: an app's menu, folders, the long-press menu, rename, picking a clock app |
| `HomeActions` | What gestures do (search, notifications, lock…) |
| `ThumbPicker` | Picking an app with your thumb after sliding along the alphabet |
| `FirstRun` | The welcome card, first favorites and the "make Waterfall your launcher" prompts |
| `AlphabetView` | The alphabet along the edge and its wave |
| `FavRow`, `FavDrag`, `FolderIcon`, `IconView` | One row of the favorites list, and dragging rows to reorder them |
| `DrawerAdapter` | The rows of the app list and the search results, in list or grid |
| `WidgetPickerActivity`, `WidgetFrame` | The widget picker with live previews, and a placed widget |
| `FuzzyScore`, `Calculator`, `SearchExtras`, `Usage` | Search matching, quick answers, search engines, usage ranking |
| `Profiles`, `LockService`, `GestureRoot`, `EdgePull` | Work profile and Private Space, screen lock, gestures |
| `ArcticonsPack`, `LineArt` | Drawing the built-in Arcticons, and tracing icons for apps it doesn't cover |
| `AutoBackup`, `BackupJob` | Automatic backups to your chosen folder |
| `Sheet` | Pop-up cards (menus, pickers) |
| `HeaderWidget`, `MediaView`, `MediaActions` | The clock, date, alarm and event row, and music controls |
| `Weather`, `WeatherReceiver` | Weather beside the clock, received from your weather app |
| `Updates`, `UpdateInstaller` | Checking GitHub for a new version, the update popup, and installing the update |
| `AppRepo`, `AppEntry`, `IconCache`, `IconDiskCache`, `IconPack`, `Shortcuts` | Installed apps, their icons and shortcuts |
| `NotifService`, `NotifStore`, `MediaWatcher` | Notifications and what's playing |
| `Prefs`, `Look`, `Ui`, `Glyph` | Saved settings, the current look, view helpers, built-in vector icons |
| `SettingsActivity`, `SettingsList` | What is on the settings screen, one method per section, and how its rows look and work |

[[Common changes]] says which of these to touch for the usual changes.

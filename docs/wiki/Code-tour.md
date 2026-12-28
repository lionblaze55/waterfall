# Code tour

What happens in the code when someone uses Waterfall, one everyday action at a time. Class and
method names are real; search for them in `app/src/main/java/app/waterfall/launcher/`.

## The phone starts Waterfall

1. Android creates **`WaterfallApp`** (the `Application`). `onCreate` builds the shared state in
   order: `Prefs` (settings), `IconCache`, `NotifStore`, `MediaWatcher`, `Usage`.
2. On the background thread (`io`) it schedules automatic backups (`AutoBackup.schedule`) and asks
   Android which settings pages exist (`SearchExtras.warmUp`), so the first search doesn't wait.
3. It listens for wallpaper changes (which may flip the text colour) and profile changes (work
   profile paused, Private Space locked), then starts loading the app list: `AppRepo.reload`.

## The home screen appears

1. **`HomeActivity.onCreate`** sets up the window and calls **`buildUi`**, which builds the whole
   screen from scratch:
   - `Look.from` turns settings and the wallpaper into colours, sizes and fonts;
   - the icon cache is told the icon setup (`IconCache.configure`);
   - a `GestureRoot` becomes the root view, then three layers go on top of each other:
     `buildHomeColumn` (blocks and favorites), an `AppList` (search box and app list),
     `buildAlphabet` (the letter strip);
   - finally `HomeBlocks.rebuildBlocks`, `rebuildHome`, `AppList.refresh` and `refreshHeader` fill
     them in.
2. **`onStart`** starts listening: widgets, notifications, media, and a receiver for the clock tick,
   battery and next-alarm changes.
3. **`onResume`** compares `Prefs.version` and a fresh `Look` with what the screen was built from.
   If anything changed while you were away (a setting, the wallpaper, the day for calendar icons),
   it calls `buildUi` again; otherwise it just refreshes the header, notifications and media. Then
   `FirstRun.maybeFirstRun` shows the welcome card the first time.

## The app list arrives

1. `AppRepo.load` runs on the background thread: it reads every launchable activity in every
   profile through `LauncherApps`, applies renames, and sorts A to Z with a `Collator`.
2. Back on the main thread it publishes the list, and listeners are told:
   `HomeActivity.onAppsChanged` calls `refreshAll`, which rebuilds the favorites and the app list.

## Icons appear

1. Each row calls `IconCache.bind(view, app)`. It tags the view with the icon it wants, then shows
   the icon from memory if it's there.
2. If not, `IconCache.load` checks the disk cache (`IconDiskCache`) on the background thread, and
   draws the icon if that misses: `renderLines` for the built-in Arcticons (`ArcticonsPack`, or
   `LineArt` to trace one), `render` for everything else (icon packs through `IconPack`, themed or
   original icons). The result is saved to disk and memory.
3. The callback checks the view's tag still matches, because list rows get recycled while
   scrolling, and sets the bitmap.

See [[How icons work]].

## Swipe up and type

1. `GestureRoot.track` sees a mostly vertical move longer than 56 dp, asks
   `HomeActivity.canSwipe`, then calls `onSwipe(up)`.
2. `onSwipe` runs the gesture's action through `HomeActions.runAction`. For "search" that is
   `setMode(MODE_SEARCH)`: the app list fades in and the keyboard comes up.
3. Each keystroke reaches `AppList.onQueryChanged`, which calls `DrawerAdapter.setQuery`.
   `DrawerAdapter.rebuild` builds the results: dot shortcuts (`SearchExtras.dot`) or quick answers
   (`SearchExtras.top`), then apps ranked by `rank` (`FuzzyScore` plus `Usage.boost`), settings
   pages (`SearchExtras.settings`) and a web search (`SearchExtras.web`).
4. With "Open single search result" on, `singleHit` opens the app once it's the only match (after
   at least two letters). The keyboard's Go key opens `firstAction`.

See [[How search works]].

## Slide along the alphabet and pick an app

1. `AlphabetView.onTouchEvent` claims a touch that starts in its edge zone and calls
   `HomeActivity.onScrubStart`, which switches to the app list (`MODE_DRAWER`).
2. As the finger moves, the strip works out the letter under it, animates the wave, and calls
   `onScrubLetter`, which jumps the list to that letter's header.
3. Every move also goes to `onScrubMove` → `ThumbPicker.move`. Once the thumb is 92 dp in from the
   edge, picking starts: `updatePick` highlights the app row nearest the thumb, and `edgeScroll`
   keeps the list scrolling while the thumb is near its top or bottom.
4. Lifting the finger calls `onScrubEnd` → `ThumbPicker.end`, which opens the highlighted app.

## An app opens

`HomeActivity.launch` records the launch for ranking (`Usage.record`) and asks `LauncherApps` to
start the app in its own profile, with a reveal animation from its icon (none in animation-free
mode). A paused work app asks Android to resume work apps instead.

## A notification arrives

1. Android calls `NotifService.onNotificationPosted`. Changes are batched: `scheduleReload` waits
   120 ms after the last one.
2. `reloadNow` reads every active notification, skips ongoing ones and group summaries, groups them
   per app and profile, sorts newest first, and hands the lot to `NotifStore.set`.
3. `HomeActivity.onNotifsChanged` calls `syncNotifs`, which updates each favorite's preview line and
   dot.

## Music starts playing

`MediaWatcher` has callbacks on every active media session. When one changes, `pick` chooses the
session to show (playing first), reads its title, artist and buttons (with `MediaActions.find` for
like and save), and tells listeners only if something visible changed. `HomeActivity.onMediaChanged`
→ `syncMedia` → `MediaView.bind`.

## Long-press or swipe a favorite

`FavRow.onTouchEvent` runs a small state machine (tap, swipe, menu, drag). A long-press or a swipe
far enough calls `HomeActivity.onRowMenu` → `HomeMenus.showAppSheet`, which builds a `Sheet` with
the app's notifications, shortcuts (`Shortcuts.query`) and actions. Moving after the long-press
turns it into a drag (`onRowDragStart`, `onRowDragMove`, `onRowDragEnd`), which saves the new order.
For a folder, tap and long-press both open `HomeMenus.showFolderSheet`.

## A setting changes

1. A settings row calls `Prefs.put`, which saves the value and increases `Prefs.version`.
2. `WaterfallApp.backupWatcher` hears the change; if it's worth backing up, `AutoBackup.changed`
   schedules a backup a couple of minutes later.
3. Back on the home screen, `onResume` sees the new version and rebuilds the screen.

## A widget is added

`HomeMenus.showHomeMenu` → `HomeBlocks.showWidgetPicker` opens `WidgetPickerActivity`. The chosen
widget comes back to `HomeActivity.onActivityResult`, then `HomeBlocks.beginAddWidget` binds it
(asking Android's permission if needed), `configureOrAddWidget` runs the widget's own setup screen if
it has one, and `addWidget` saves it. `rebuildBlocks` lays it out.

## Weather arrives

A weather app sends its broadcast, and Android starts `WeatherReceiver` even if Waterfall isn't running.
`Weather.parse` reads the message on the background thread, and the reading is saved. If the home screen
is showing, its `weatherWatcher` sees the change and `refreshHeader` shows it.

## A new version is out

`HomeActivity.onResume` calls `Updates.checkIfDue`. Once a day it asks GitHub (`Updates.check`), and if
the release is newer (`Updates.newer`) `Updates.show` opens the popup. **Update** goes to
`UpdateInstaller.start`, which downloads the APK and hands it to Android.

See [[How weather and updates work]].

## A backup runs

JobScheduler starts `BackupJob`, which calls `AutoBackup.run` on the background thread. It exports
the settings (`Prefs.exportJson`), skips writing if nothing changed since the last backup, writes a
dated file to the chosen folder, and deletes the oldest ones beyond the number to keep.

See [[How data is stored]].

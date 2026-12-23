# Waterfall

Waterfall is a simple, one-handed launcher for Android. Your favorite apps sit in one list within
easy reach of your thumb, and everything else is a quick slide along the alphabet at the edge of the
screen.

It's free and open source (GPL-3.0). There are no ads, no analytics, no accounts and nothing to buy.
The only thing it goes online for is checking GitHub for updates.

**[Website](https://lionblaze55.github.io/waterfall/)** · **[Download the latest APK](https://github.com/lionblaze55/waterfall/releases/latest)** · **[Support on Ko-fi](https://ko-fi.com/lionblaze55)**

Waterfall borrows the layout Niagara Launcher made popular, but it's its own project. It isn't
connected to Niagara's developers and doesn't use any of their code or artwork.

## What it does

**The home screen**

- A list of your favorite apps, with the newest notification shown under each one and a dot on
  apps with something unread.
- Above the list: a clock, the date and battery level, your next alarm, your next calendar event
  (if you want it) and music controls while something is playing. Tap the clock or alarm to open
  your clock app, the date to open your calendar, or the battery for battery settings.
- Add widgets and move anything up or down, including the clock and the other built-in blocks.
  "Reset home layout" puts everything back if you change your mind.
- Folders, and drag to reorder (long-press, then drag).
- Swipe a favorite sideways, or long-press any app, to see its notifications, its shortcuts and
  options like rename, hide, add to a folder, app info and uninstall.

**Finding apps**

- Slide your thumb along the letters at the edge and they bulge out around it while the list jumps
  to that letter. Keep sliding inward to highlight an app, and let go to open it. This works in
  both list and grid view.
- Swipe up to search. Letters only need to be in the right order, so "clc" finds Calculator, and
  the apps you use most come first.
- Search also does sums (`12*3`, `80+15%`), starts timers (`5m`, `1h 30m`), opens your dialer for
  phone numbers, opens web addresses and jumps to Android settings pages like Wi-Fi or Bluetooth.
- Start a search with a dot to pick where it goes: `.w` for Wikipedia, `.d` for DuckDuckGo, `.m`
  for Maps, `.y` for YouTube, `.f` for F-Droid and more. A plain `.` uses your default engine.
- Scrolling the results tucks the keyboard away (you can turn this off).

**Icons**

- The whole [Arcticons](https://github.com/Arcticons-Team/Arcticons) line-icon set comes built in:
  over 15,000 icons covering more than 50,000 apps, drawn in your text colour. No separate icon pack
  needed.
- Apps that Arcticons doesn't cover get a line icon traced from their own icon, in the same style.
  Prefer their real icon? Switch that off and they show in grey instead.
- You can also use any installed icon pack in the usual `appfilter.xml` format, the apps' own icons,
  greyscale, themed icons on Android 13+, or no icons at all.

**Making it yours**

- Light or dark text that follows your wallpaper, a wallpaper dim, an accent colour (matches
  Material You on Android 12+), a choice of fonts, text and icon sizes, and a left-handed layout.
- Gestures for swipe up, swipe down, double-tap and two-finger swipes. Each one can open search,
  all apps, notifications or quick settings, lock the screen, or open Waterfall's settings.
- Hide apps from the list, and choose whether you can still find them by typing.
- Work profile apps show up alongside your own, and on Android 15 your Private Space gets its own
  section with a lock and unlock button.

**Older phones**

- Animation-free mode switches off every animation, ripple, text shadow and the alphabet wave, and
  uses less memory. It's on by default on low-memory phones and when Android's own animations are
  turned off.
- Icons are saved after they're drawn, so they don't need redrawing after a restart. Search doesn't
  do slow system lookups while you type, and background work runs at low priority so scrolling stays
  smooth.

**Backups**

- Automatic backups to a folder you choose: on your phone, an SD card, or a folder you sync with
  something like Nextcloud. Back up when something changes, daily or weekly, and keep as many copies
  as you like.
- Restore from that folder in a couple of taps, or export and import a backup file by hand.
- "Reset settings" puts every option back to its default but keeps your favorites, folders, hidden
  and renamed apps, widgets and backups.

## Install

You need Android 8.0 or newer.

1. Install the APK and open **Waterfall** from your app list. That opens its settings.
2. Tap **Home screen** to make Waterfall your launcher.
3. If you want notification previews and music controls, tap **Notification access**. If you want
   double-tap to lock, turn on the **Waterfall screen lock** accessibility service.

On Android 13 and newer, those last two switches are greyed out for apps installed from a file.
To unlock them, go to *Settings → Apps → Waterfall → ⋮ → Allow restricted settings*.

## Permissions

| Permission | What it's for |
| --- | --- |
| `QUERY_ALL_PACKAGES` | Seeing your installed apps, which a launcher needs to do. |
| `EXPAND_STATUS_BAR` | Swiping down to open notifications. |
| `REQUEST_DELETE_PACKAGES` | The "Uninstall" option, which hands off to Android's own uninstaller. |
| `RECEIVE_BOOT_COMPLETED` | Keeping automatic backups scheduled after a restart. |
| `INTERNET` | Checking GitHub for a new version, at most once a day, and downloading it if you tap Update. You can turn the check off. |
| `REQUEST_INSTALL_PACKAGES` | Installing that update. Android asks you to confirm every time. |
| `SET_ALARM` | Starting a timer in your clock app when you search for something like `5m`. |
| `ACCESS_HIDDEN_PROFILES` | Showing, locking and unlocking your Private Space on Android 15. |
| `READ_CALENDAR` | Optional. Only asked for if you turn on "Next calendar event". |
| Notification access | Optional. Notification previews and music controls, read on your phone only. |
| Accessibility (screen lock) | Optional. Only used to lock the screen. It doesn't read anything on screen. |

Nothing Waterfall sees on your phone is ever sent anywhere. The internet is only used to get
updates from GitHub (see [PRIVACY.md](PRIVACY.md)). The weather beside the clock comes
from your own weather app, which shares it with Waterfall on the phone.

## Building it yourself

Waterfall has no dependencies besides Android itself, and it builds with free tools straight from
Debian or Ubuntu. You don't need Gradle or the Google SDK.

```sh
sudo apt install default-jdk-headless aapt apksigner zipalign dalvik-exchange \
     libandroid-23-java libandroid-json-java zip python3 python3-markdown
./build.sh          # -> build/Waterfall-<version>.apk
tools/check.sh      # build, tests and lint checks in one go
```

The first build makes a signing key in `signing/`. Keep it safe and out of version control:
Android only installs an update over an existing copy if both were signed with the same key. Set
`WATERFALL_KS_PASS` if you want your own keystore password.

Debian only packages the Android 6.0 (API 23) platform, so the code compiles against API 23 and
reaches the few newer features it uses (app shortcuts, themed icons, gesture exclusion, wallpaper
colours) carefully through reflection. The app itself targets API 33 and needs API 26.

There are `build.gradle` and `settings.gradle` files so the project opens in Android Studio, but
that route hasn't been tested. `build.sh` is the supported way to build.

### Updating the built-in Arcticons

The converted icons live in `app/src/main/assets/arcticons/`. To pull in the latest ones:

```sh
pip install svgelements
git clone --depth 1 https://github.com/Arcticons-Team/Arcticons.git
python3 tools/arcticons/build_assets.py Arcticons
```

### Tests

```sh
./build.sh && tests/run.sh
```

The tests run on a desktop JVM. They cover favorites, folders, backups and resets, the home layout
order, search (ranking, calculator, timers, phone numbers, usage), the line-icon tracer and the
Arcticons data. The UI doesn't have automated tests yet, so please try UI changes on a real phone.

`DEBUG=1 ./build.sh` makes a debuggable APK, and `tools/lint.py` checks licence headers, doc
comments, stale references in comments and the wiki, and broken links. The
[developer pages of the wiki](docs/wiki/Developer-guide.md) explain how the code works, and
[RELEASING.md](RELEASING.md) lists the steps for a release.

## How the code is laid out

Everything is plain Java in `app/src/main/java/app/waterfall/launcher/`.
[ARCHITECTURE.md](ARCHITECTURE.md) explains how the pieces fit together.

| File | What it does |
| --- | --- |
| `WaterfallApp` | Shared state: settings, apps, icons, notifications, media, background threads |
| `HomeActivity` | The home screen: the window, switching to the app list, the views, opening apps |
| `HomeBlocks` | The blocks and widgets at the top: their order, moving them, adding widgets |
| `HomeMenus` | Pop-up cards: an app's menu, folders, the long-press menu, rename, picking a clock app |
| `HomeActions` | What gestures do (search, notifications, lock…) |
| `ThumbPicker` | Picking an app with your thumb after sliding along the alphabet |
| `FirstRun` | The welcome card, first favorites and the "make Waterfall your launcher" prompts |
| `AlphabetView` | The alphabet along the edge and its wave |
| `FavRow`, `FolderIcon`, `IconView` | One row of the favorites list |
| `DrawerAdapter` | The app list and search results, in list or grid |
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
| `SettingsActivity` | The settings screen |

## More documentation

- [docs/index.html](docs/index.html): the website, served by GitHub Pages from the `docs/` folder.
  It's generated: edit the words in `site/src/index.html` or the looks in `site/src/style.css`,
  then run `python3 site/build.py` ([site/README.md](site/README.md)).
- [docs/wiki](docs/wiki/Home.md): the user guide (getting started, search, icons, backups, every
  setting, troubleshooting) and the developer guide, written for the GitHub wiki
- [ARCHITECTURE.md](ARCHITECTURE.md): how the code fits together
- [CONTRIBUTING.md](CONTRIBUTING.md): reporting bugs and sending changes
- [PRIVACY.md](PRIVACY.md): what Waterfall reads and why (all of it stays on your phone)
- [CHANGELOG.md](CHANGELOG.md)

## Contributing

Bug reports and pull requests are welcome. See [CONTRIBUTING.md](CONTRIBUTING.md) to get started.
The app's text is still written into the Java code, so moving it into `strings.xml` to make
translations possible would be a great first contribution.

## Credits

Waterfall includes code adapted from [KISS Launcher](https://github.com/Neamar/KISS) (GPLv3+) and
[Fokus Launcher](https://github.com/luantak/fokuslauncher) (GPLv3), and comes with the
[Arcticons](https://github.com/Arcticons-Team/Arcticons) icons by Arcticons-Team and contributors
(CC BY-SA 4.0). [NOTICE.md](NOTICE.md) lists exactly what came from where.

## License

Copyright (C) 2026 Waterfall contributors, and the KISS and Fokus authors for the parts adapted
from their projects.

This program is free software: you can redistribute it and/or modify it under the terms of the GNU
General Public License version 3 as published by the Free Software Foundation. Some files are
adapted from GPL-3.0-only code, so the program as a whole is GPL-3.0; Waterfall's own files are also
available under any later version. See [LICENSE](LICENSE) and [NOTICE.md](NOTICE.md).

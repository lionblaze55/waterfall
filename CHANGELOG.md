# Changelog

All notable changes to Waterfall. Version numbers follow `versionName` (`versionCode` in
brackets).

## 1.9.3 (21): documentation, nothing should look or work differently

- **Wiki:** it now has a user guide and a developer guide. The developer guide covers setting up the
  tools, a first change from start to finish, recipes for common changes, how each part works, where to
  look when something breaks, and how to look after the project over the years.
- **Code:** the longest methods are split into smaller ones, and more of the code is explained in
  comments.
- **Checks:** `tools/check.sh` now also fails when a file or setting is missing from the documentation,
  or when a page mentions something that is gone.
- **Website:** lists and code examples inside numbered steps show up properly.

## 1.9.2 (20): upkeep behind the scenes, nothing should look or work differently

This version is about keeping Waterfall easy to maintain.

- **Current Android tools:** `build.sh` now uses Google's current build tools and Android 16's SDK,
  instead of old Debian packages and Android 6's. The app still has no libraries.
- **Shorter code:** new Android features are called directly instead of by name, and the settings
  screen, the app list and dragging favorites have their own small files.
- **Checks:** the logic tests are ordinary JUnit tests, Android lint looks over the code, and GitHub
  opens the home screen, search, the app list and settings on an emulator with every change.
- **Test builds** (`./build.sh install`) install beside the real Waterfall, with their own settings.

## 1.9.1 (19): install updates in the app

- Tapping Update now downloads the new version inside Waterfall and opens Android's installer,
  instead of sending you to the browser. Android asks once to allow Waterfall to install apps, and
  asks you to confirm every update.
- This adds the permission to install apps. It is only used for Waterfall's own updates.
- The website now has the wiki, the changelog and a download page.

## 1.9.0 (18): update checks

- Waterfall can now tell you when a new version is out. Once a day it asks GitHub for the latest
  release and, if there is one, shows what changed with a button to download it.
- "Don't show again" on that popup turns it off, and automatic checks with it. You can turn it back
  on, or check by hand, in Settings → Updates.
- **Waterfall now has the internet permission.** The update check is the only thing it is used for.
  Nothing Waterfall sees on your phone is sent anywhere.
- For developers: releases are published from a signed build with `tools/drop-release.sh`.

## 1.8.1 (17): smoother on slow phones

- Opening an app no longer makes Waterfall pause for a moment while it saves launch counts.
- App icons no longer flicker when Waterfall starts or reloads them.
- Waterfall uses less memory on phones that have little, and gives memory back when the phone
  runs short, so it is less likely to be closed and slow to come back.
- Scrolling the app list does a little less work for each letter heading.
- For developers: `tests/bench.sh` for timing search and icons, a "clear code comes first" rule,
  and a hand-editable website source (`site/src/index.html` and `style.css`).

## 1.8.0 (16): weather

- **Weather beside the clock.** The temperature and a small icon for the conditions, in the
  style of Fokus Launcher, with a °F / °C setting (your region's unit until you pick one) and an
  optional air quality number. Tap it to open your weather app.
- **Still no internet permission.** Waterfall doesn't fetch the weather: your own weather app
  shares it, in the format Gadgetbridge uses. Weather Master, Breezy Weather and QuickWeather
  work; see the wiki's Settings page for how to turn sharing on. Only the temperature,
  condition and air quality are kept, never your location.
- Settings show when weather last arrived, to help with setup.
- **Restart Waterfall** in Settings → Reset, for when something seems stuck.
- The "Quick answers" setting no longer claims to cover phone numbers (they always show).
- For developers: a wiki developer guide, `tools/check.sh` (build, tests, lint, website), a
  GitHub check on every push, `tools/bump_version.py` and `RELEASING.md`. The website now
  serves its own fonts and is generated from `site/`.

## 1.7.0 (15): first public release

One visible change from 1.6.4: opening and closing search and the app list now moves up and
down (the home screen drifts up as the list rises from below) instead of sideways.

Everything else works as before. This release prepares the project for the public:

- The home screen code is split into focused classes (`HomeBlocks`, `HomeMenus`,
  `HomeActions`, `ThumbPicker`, `FirstRun`) instead of one very large file.
- Every class and every non-obvious method has a doc comment. Numbers that affect behaviour
  (gesture distances, cache sizes, time windows) say why they have the value they do.
- New `ARCHITECTURE.md`, `CONTRIBUTING.md`, `PRIVACY.md`, a user wiki in `docs/wiki/`, and
  F-Droid / fastlane store metadata.

## Before 1.7.0: development builds (1.0 to 1.6.4)

Private test builds that grew the feature set now in 1.7.0:

- The single-list home screen with favorites, folders, drag to reorder and notification
  previews; the alphabet strip with its wave and thumb picking (list and grid).
- Search adapted from KISS Launcher (fuzzy matching, usage ranking, calculator, timers, phone
  numbers, web addresses, settings pages) and dot shortcuts from Fokus Launcher.
- Header blocks: clock, date, battery, next alarm and calendar event, media controls with the
  app's own like and save buttons, and app widgets with a live-preview picker. All blocks can
  be moved; built-in blocks are switched on and off in settings.
- Built-in Arcticons with generated line icons for apps it doesn't cover; support for
  `appfilter.xml` icon packs, greyscale and themed icons.
- Animation-free mode and optimisations for low-end phones; icons-off mode; hidden apps.
- Automatic backups to a chosen folder, export and import, reset home layout and reset
  settings.
- Gestures (including two-finger swipes), screen lock, work profiles and Android 15 Private
  Space, from Fokus Launcher.
